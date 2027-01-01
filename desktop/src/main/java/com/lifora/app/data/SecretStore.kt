package com.lifora.app.data

import com.lifora.app.platform.APP_NAME
import com.lifora.app.platform.IS_MAC
import com.lifora.app.platform.TOGETHER_BUILD
import com.lifora.app.platform.IS_WINDOWS
import com.lifora.app.platform.PlatformContext
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.platform.win32.Crypt32Util
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/** Keeps Google's key where other people who use this computer cannot read it. */
interface SecretStore {
    fun read(): String?
    /** null forgets it. */
    fun write(secret: String?)

    companion object {
        fun ofSystem(ctx: PlatformContext): SecretStore {
            val file = File(ctx.filesDir, "google.key")
            return if (IS_WINDOWS) WindowsStore(file) else if (IS_MAC) KeychainStore(PrivateFile(file)) else KeyringStore(PrivateFile(file))
        }
    }
}

/** Windows locks the text to the person's own Windows account (Data Protection API). */
private class WindowsStore(private val file: File) : SecretStore {
    override fun read(): String? = runCatching { String(Crypt32Util.cryptUnprotectData(file.readBytes()), Charsets.UTF_8) }.getOrNull()
    override fun write(secret: String?) {
        if (secret == null) { file.delete(); return }
        file.parentFile.mkdirs()
        file.writeBytes(Crypt32Util.cryptProtectData(secret.toByteArray()))
    }
}

/** A file only the person's own account may open: used where Linux has no keyring. */
internal class PrivateFile(private val file: File) : SecretStore {
    override fun read(): String? = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    override fun write(secret: String?) {
        if (secret == null) { file.delete(); return }
        file.parentFile.mkdirs()
        val tmp = File(file.path + ".tmp").toPath()
        Files.deleteIfExists(tmp)
        Files.createFile(tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        Files.writeString(tmp, secret)
        Files.move(tmp, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/** The keyring of the Linux desktop (GNOME, KDE and others, through libsecret). Without one, or while it is locked, [other] keeps the key. */
internal class KeyringStore(private val other: SecretStore) : SecretStore {
    @Suppress("FunctionName")
    private interface LibSecret : Library {
        fun secret_schema_new(name: String, flags: Int, vararg attributes: Any?): Pointer?
        fun secret_password_store_sync(schema: Pointer, collection: String?, label: String, password: String, cancel: Pointer?, error: PointerByReference, vararg attributes: Any?): Boolean
        fun secret_password_lookup_sync(schema: Pointer, cancel: Pointer?, error: PointerByReference, vararg attributes: Any?): Pointer?
        fun secret_password_clear_sync(schema: Pointer, cancel: Pointer?, error: PointerByReference, vararg attributes: Any?): Boolean
        fun secret_password_free(password: Pointer)
    }
    private val lib: LibSecret? by lazy { runCatching { Native.load("libsecret-1.so.0", LibSecret::class.java) }.getOrNull() }
    private val schema: Pointer? by lazy { runCatching { lib?.secret_schema_new("com.lifora.app", 0, "use", 0, null) }.getOrNull() }
    private val which = arrayOf<Any?>("use", if (TOGETHER_BUILD) "google-test" else "google", null)

    override fun read(): String? = other.read() ?: runCatching {
        val s = schema ?: return null
        val e = PointerByReference()
        val p = lib!!.secret_password_lookup_sync(s, null, e, *which) ?: return null
        p.getString(0, "UTF-8").also { lib!!.secret_password_free(p) }
    }.getOrNull()

    override fun write(secret: String?) {
        val e = PointerByReference()
        val done = runCatching {
            val s = schema ?: return@runCatching false
            if (secret == null) { lib!!.secret_password_clear_sync(s, null, e, *which); true }
            else lib!!.secret_password_store_sync(s, null, "$APP_NAME: Google Drive", secret, null, e, *which) && e.value == null
        }.getOrDefault(false)
        // one place only, or an old key could be read later
        other.write(if (done) null else secret)
    }
}

/** The person's keychain on a Mac. When it cannot be used, [other] keeps the key. */
internal class KeychainStore(private val other: SecretStore, private val service: String = "$APP_NAME: Google Drive") : SecretStore {
    @Suppress("FunctionName")
    private interface Security : Library {
        fun SecKeychainFindGenericPassword(chain: Pointer?, sLen: Int, s: ByteArray, aLen: Int, a: ByteArray, pLen: IntByReference?, p: PointerByReference?, item: PointerByReference?): Int
        fun SecKeychainAddGenericPassword(chain: Pointer?, sLen: Int, s: ByteArray, aLen: Int, a: ByteArray, pLen: Int, p: ByteArray, item: PointerByReference?): Int
        fun SecKeychainItemDelete(item: Pointer): Int
        fun SecKeychainItemFreeContent(attributes: Pointer?, data: Pointer): Int
    }
    private val lib: Security? by lazy { runCatching { Native.load("Security", Security::class.java) }.getOrNull() }
    private val s get() = service.toByteArray()
    private val a = "google".toByteArray()

    override fun read(): String? = other.read() ?: runCatching {
        val n = IntByReference(); val p = PointerByReference()
        if (lib!!.SecKeychainFindGenericPassword(null, s.size, s, a.size, a, n, p, null) != 0) return null
        String(p.value.getByteArray(0, n.value), Charsets.UTF_8).also { lib!!.SecKeychainItemFreeContent(null, p.value) }
    }.getOrNull()

    override fun write(secret: String?) {
        val done = runCatching {
            val old = PointerByReference()
            if (lib!!.SecKeychainFindGenericPassword(null, s.size, s, a.size, a, null, null, old) == 0) lib!!.SecKeychainItemDelete(old.value)
            secret == null || secret.toByteArray().let { lib!!.SecKeychainAddGenericPassword(null, s.size, s, a.size, a, it.size, it, null) } == 0
        }.getOrDefault(false)
        // one place only, or an old key could be read later
        other.write(if (done) null else secret)
    }
}
