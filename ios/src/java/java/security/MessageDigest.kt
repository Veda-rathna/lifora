@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package java.security

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH

/** SHA-256, the only fingerprint used. */
class MessageDigest private constructor() {
    fun digest(b: ByteArray): ByteArray {
        val out = UByteArray(CC_SHA256_DIGEST_LENGTH)
        // the address of an empty array cannot be taken
        (if (b.isEmpty()) ByteArray(1) else b).usePinned { CC_SHA256(it.addressOf(0), b.size.toUInt(), out.refTo(0)) }
        return out.toByteArray()
    }
    companion object { fun getInstance(name: String): MessageDigest { require(name == "SHA-256"); return MessageDigest() } }
}
