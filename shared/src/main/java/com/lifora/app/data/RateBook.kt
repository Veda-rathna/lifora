package com.lifora.app.data

import com.lifora.app.core.LiforaJson
import com.lifora.app.domain.Dates
import com.lifora.app.domain.Foreigns
import com.lifora.app.domain.RateTable
import com.lifora.app.model.State
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * The rates of central banks from Frankfurter (https://frankfurter.dev: free, no key, no account). A question holds a day and nothing else: not which currencies the person
 * has, and no amount. The answer is the whole table of that day, so the last one also serves without the internet, for any currency ([file]).
 * Nobody is asked while all of the data is in one currency, until the person opens the list of currencies.
 */
class RateBook(private val file: File, private val base: String = HOME, private val client: OkHttpClient = GoogleCalls.HTTP) {
    @Serializable private class Line(val base: String, val quote: String, val rate: Double)

    private val _last = MutableStateFlow(runCatching { if (file.exists()) LiforaJson.decodeFromString(RateTable.serializer(), file.readText()) else null }.getOrNull())
    /** The newest table there is, also when it is some days old. */
    val last: StateFlow<RateTable?> = _last.asStateFlow()

    private val days = MutableStateFlow<Map<String, RateTable>>(emptyMap())
    private val asking = Mutex()
    private var failedAt = 0L

    /** The table of [day] when it is here already. */
    fun have(day: String): RateTable? = days.value[day] ?: last.value?.takeIf { it.day == day }

    /** The table of [day], asked for when it is not here; null without the internet. A day that is not over yet is today. [again]: also right after a question that failed. */
    suspend fun on(day: String, again: Boolean = false): RateTable? {
        val today = Dates.today()
        val d = minOf(day.take(10), today)
        return have(d) ?: asking.withLock {
            have(d) ?: run {
                if (!again && System.currentTimeMillis() - failedAt in 0 until PAUSE_MS) return@run null
                val per = ask(if (d == today) "" else "&date=$d")
                if (per == null) { failedAt = System.currentTimeMillis(); return@run null }
                failedAt = 0
                RateTable(d, per).also { t ->
                    if (d == today) {
                        _last.value = t
                        withContext(Dispatchers.IO) { runCatching { file.writeText(LiforaJson.encodeToString(RateTable.serializer(), t)) } }
                    } else days.value += d to t
                }
            }
        }
    }

    private suspend fun ask(day: String): Map<String, Double>? = if (!asks && base == HOME) null else withContext(Dispatchers.IO) {
        try {
            client.newCall(Request.Builder().url("$base/rates?base=USD$day").header("Accept", "application/json").build()).execute().use { r ->
                if (r.code != 200) return@use null
                val lines = LiforaJson.decodeFromString(ListSerializer(Line.serializer()), r.body?.string() ?: return@use null)
                (lines.filter { it.base == "USD" && it.rate > 0 && it.rate.isFinite() }.associate { it.quote to it.rate } + ("USD" to 1.0)).takeIf { it.size > 1 }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    /** Gives everything in [store] that waits for a rate the right one. */
    suspend fun look(store: StateStore, again: Boolean = false) {
        val st = store.state.value
        if (Foreigns.none(st) && st.rates.isEmpty()) return
        val today = Dates.today()
        on(today, again)
        for (d in Foreigns.days(st, today).take(MOST)) if (on(d) == null) break
        store.update { Foreigns.settle(it, today, last.value, ::have) }
    }

    companion object {
        const val HOME = "https://api.frankfurter.dev/v2"
        /** Turned off by the tests, so that none of them depends on the internet or on the rates of the day. */
        var asks = true
        private const val PAUSE_MS = 60_000L
        /** Days asked for at a time; the rest follows with the next change or sync. */
        private const val MOST = 40

        /** What decides whether rates are needed: when this changes, [look]. */
        fun wants(st: State): Any = listOf(st.settings.currency, Foreigns.inUse(st), Foreigns.days(st, Dates.today()))
    }
}
