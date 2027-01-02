package com.lifora.app.data

import com.lifora.app.platform.DEVICE
import com.lifora.app.core.LiforaJson
import com.lifora.app.core.StateMerge
import com.lifora.app.domain.Together
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * The person's data in their Google Drive.
 *
 * Drive has no safe "replace this file only if nobody changed it", so Lifora never replaces one. Every save adds a new file that
 * names the copy it was made from ([Node.parents]), like a small history. The copy nobody built upon is the newest. When two phones save at
 * the same moment there are two of those; whichever phone sees that first merges them into one, and nothing is lost.
 * Copies that are far behind are deleted.
 *
 * [device] is a random name for this phone, so it can recognise a save of its own whose answer never arrived.
 *
 * [test]: this is the version for trying things out. Its copies have names of their own ([Drive.STATE]), so it never sees those of the normal Lifora, also in the same Google project.
 * As a second lock it marks them and refuses to go on beside one without that mark (docs/TOGETHER.md).
 */
class DriveCopy(private val drive: Drive, private val device: String, private val test: Boolean = Together.test) : Remote {
    /** One saved copy. [key] is its name in the history: random for a save, made from the parents for a merge (two phones that merge the same pair get the same key). */
    private data class Node(val file: String, val created: String, val key: String, val gen: Int, val parents: List<String>, val device: String, val origin: String?)

    /** What [StateStore] keeps as "rev": enough to find the copy again. */
    private data class Rev(val gen: Int, val key: String, val file: String) {
        override fun toString() = "$gen:$key:$file"
        companion object {
            fun of(s: String?): Rev? = s?.split(':', limit = 3)?.takeIf { it.size == 3 }?.let { (g, k, f) -> g.toIntOrNull()?.let { n -> Rev(n, k, f) } }
        }
    }
    private val Node.rev get() = Rev(gen, key, file).toString()

    override suspend fun read(known: String?): Copy {
        val k = Rev.of(known)
        val nodes = nodes()
        if (nodes.isEmpty()) return if (k != null && drive.exists(k.file)) Copy.Same else Copy.Empty
        val head = head(nodes)
        if (k != null && (head.key == k.key || behind(nodes, head, k))) return Copy.Same
        return Copy.Doc(load(head), head.rev, own = mine(head, k), origin = head.origin)
    }

    override suspend fun write(data: JsonObject, known: String?, origin: String?): String? {
        val k = Rev.of(known)
        val nodes = nodes()
        val head = if (nodes.isEmpty()) null else head(nodes)
        val parent = when {
            head == null -> k?.takeIf { drive.exists(it.file) }
            head.key == k?.key || mine(head, k) -> Rev(head.gen, head.key, head.file)
            k != null && behind(nodes, head, k) -> k
            else -> return null
        }
        val saved = add(data, UUID.randomUUID().toString().take(13), (parent?.gen ?: 0) + 1, listOfNotNull(parent?.key), head?.origin ?: origin)
        if (head != null) runCatching { prune(nodes, saved) }
        return saved.rev
    }

    override suspend fun forgetOld(known: String, keepFiles: Set<String>) {
        val k = Rev.of(known) ?: return
        for (n in nodes().sortedBy { it.gen }) if (n.key != k.key && n.gen <= k.gen) drive.delete(n.file)
        for (f in drive.list(Drive.FILE)) if (f.props[DriveFiles.ID] !in keepFiles) drive.delete(f.id)
    }

    /** The list Google just gave is older than what this phone already knows (it can lag for a moment). A copy that was really deleted does not count. */
    private suspend fun behind(nodes: List<Node>, head: Node, k: Rev) = head.gen <= k.gen && nodes.none { it.key == k.key } && drive.exists(k.file)

    /** This phone made [head] from the copy it knows, but the answer was lost. */
    private fun mine(head: Node, k: Rev?) = head.device == device && head.parents == listOfNotNull(k?.key)

    private suspend fun nodes(): List<Node> = drive.list(Drive.STATE).onEach { if (test && it.props[TEST] == null) throw ApiError(403, "This Google Drive holds the data of the normal Lifora. Lifora Test leaves it alone; it needs a Google project of its own.") }.mapNotNull { f ->
        Node(
            f.id, f.createdTime, f.props["k"] ?: return@mapNotNull null, f.props["g"]?.toIntOrNull() ?: return@mapNotNull null,
            f.props["p"].orEmpty().split(',').filter { it.isNotEmpty() }, f.props["d"].orEmpty(), f.props["o"]?.ifEmpty { null },
        )
    }

    /** The newest copy; copies that were saved side by side are merged first. */
    private suspend fun head(nodes: List<Node>): Node {
        var all = nodes
        while (true) {
            val used = all.flatMapTo(HashSet()) { it.parents }
            val heads = all.filter { it.key !in used }.distinctBy { it.key }.sortedWith(compareBy({ it.created }, { it.key }))
            if (heads.size == 1) return heads[0]
            // a history that goes in a circle cannot happen; if it did, the highest number is the newest
            if (heads.isEmpty()) return all.maxBy { it.gen }
            all = all + join(all, heads[0], heads[1])
        }
    }

    private suspend fun join(all: List<Node>, a: Node, b: Node): Node {
        val shared = ancestors(all, a).intersect(ancestors(all, b)).maxByOrNull { it.gen }
        val base = shared?.let { load(it) } ?: JsonObject(emptyMap())
        val data = StateMerge.copies(base, load(b), load(a)) // where both changed the same thing, the later save wins
        val parents = listOf(a.key, b.key).sorted()
        return add(data, "m" + hash(parents.joinToString(",")), maxOf(a.gen, b.gen) + 1, parents, a.origin ?: b.origin)
    }

    private fun ancestors(all: List<Node>, of: Node): Set<Node> {
        val byKey = all.associateBy { it.key }
        val out = LinkedHashSet<Node>()
        val todo = ArrayDeque(of.parents)
        while (todo.isNotEmpty()) byKey[todo.removeFirst()]?.let { if (out.add(it)) todo += it.parents }
        return out
    }

    /** Deletes copies that are far behind, oldest first and stopping at the first failure: a copy must never outlive the one made from it, or it would look new. */
    private suspend fun prune(nodes: List<Node>, newest: Node) {
        val used = nodes.flatMapTo(HashSet()) { it.parents } + newest.parents
        val now = nodes.mapNotNull { at(it.created) }.maxOrNull() ?: return
        for (n in nodes.sortedBy { it.gen }) {
            val old = at(n.created)?.isBefore(now.minusSeconds(KEEP_SECONDS)) == true || n.gen <= newest.gen - KEEP_MOST
            if (n.gen > newest.gen - KEEP || !old) return
            if (n.key in used) drive.delete(n.file)
        }
    }

    private fun at(s: String) = runCatching { Instant.parse(s) }.getOrNull()

    private suspend fun load(n: Node): JsonObject {
        val bytes = drive.download(n.file)
        return withContext(Dispatchers.IO) { runCatching { unpack(bytes) }.getOrNull() } ?: throw ApiError(500, "The copy in Google Drive could not be read. Your data on this $DEVICE is safe.")
    }

    private suspend fun add(data: JsonObject, key: String, gen: Int, parents: List<String>, origin: String?): Node {
        val props = buildMap {
            put(Drive.KIND, Drive.STATE); put("k", key); put("g", gen.toString()); put("p", parents.joinToString(",")); put("d", device)
            origin?.let { put("o", it) }
            if (test) put(TEST, "1")
        }
        val id = drive.create(Drive.STATE_NAME, "application/gzip", withContext(Dispatchers.IO) { pack(data) }, props)
        return Node(id, Instant.now().toString(), key, gen, parents, device, origin)
    }

    companion object {
        /** The label of a copy the test version made. */
        private const val TEST = "test"
        /** At least this many copies stay, for merging and as a safety net. */
        const val KEEP = 20
        /** Older ones go once they are ten minutes behind, or in any case beyond this many. */
        const val KEEP_MOST = 200
        private const val KEEP_SECONDS = 600L

        fun pack(o: JsonObject): ByteArray = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(LiforaJson.encodeToString(JsonObject.serializer(), o).toByteArray()) } }.toByteArray()
        fun unpack(b: ByteArray): JsonObject = LiforaJson.parseToJsonElement(GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes() }.toString(Charsets.UTF_8)).jsonObject

        /** A short fingerprint. */
        fun hash(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }
}
