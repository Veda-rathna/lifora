package com.lifora.app.domain

import com.lifora.app.model.Renewal
import com.lifora.app.model.RenewalRecord

/** Renewals: kinds with default lengths, renewing, and grouping for the list. Pure. Ported from src/lib/renewals.ts. */
object Renewals {
    /** icon: 'shield' | 'file' | 'wrench' | 'bike' | 'card' | 'building' | 'person' | 'plug' | 'box' | 'phone' | 'clock' */
    data class RenewalKindInfo(val label: String, val icon: String, val every: Int? = null, val unit: String? = null)

    val RENEWAL_KINDS: Map<String, RenewalKindInfo> = linkedMapOf(
        "insurance" to RenewalKindInfo("Vehicle insurance", "shield", 1, "year"),
        "health" to RenewalKindInfo("Health insurance", "shield", 1, "year"),
        "warranty" to RenewalKindInfo("Warranty", "plug"),
        "licence" to RenewalKindInfo("Driving licence", "card", 20, "year"),
        "rc" to RenewalKindInfo("RC (registration)", "bike", 15, "year"),
        "puc" to RenewalKindInfo("PUC certificate", "file", 6, "month"),
        "passport" to RenewalKindInfo("Passport", "person", 10, "year"),
        "amc" to RenewalKindInfo("AMC (service contract)", "wrench", 1, "year"),
        "fastag" to RenewalKindInfo("FASTag", "phone"),
        "rental" to RenewalKindInfo("Rental agreement", "building", 11, "month"),
        "document" to RenewalKindInfo("Document", "file"),
        "other" to RenewalKindInfo("Other", "box"),
    )

    val RENEWAL_KIND_LIST: List<String> = RENEWAL_KINDS.keys.toList()

    private val TITLE_WORD = mapOf("insurance" to "insurance", "health" to "health insurance", "warranty" to "warranty", "puc" to "PUC", "amc" to "AMC", "rc" to "RC")

    /** Suggested title for a kind, e.g. "Activa insurance". */
    fun suggestTitle(kind: String, assetName: String? = null): String {
        val base = RENEWAL_KINDS[kind]!!.label
        if (assetName.isNullOrEmpty()) return base
        return "$assetName ${TITLE_WORD[kind] ?: base.lowercase()}"
    }

    /** The next expiry after renewing: the old one plus the length, or null when the renewal has no length. */
    fun nextExpiry(expires: String, every: Int?, unit: String?): String? =
        if (every != null && every != 0 && !unit.isNullOrEmpty()) Dates.addInterval(expires, every, unit) else null
    fun nextExpiry(r: Renewal): String? = nextExpiry(r.expires, r.every, r.unit)

    /**
     * Renew: records the old expiry in history and moves to the new one. Pure. [expires] is the new expiry when given,
     * otherwise the old one plus the length. Throws when neither exists.
     */
    fun renew(r: Renewal, date: String, cost: Double? = null, expires: String? = null): Renewal {
        val exp = expires ?: nextExpiry(r) ?: throw IllegalStateException("Choose the new expiry date")
        return r.copy(
            expires = exp, snoozedUntil = null, notRenewing = null,
            cost = cost ?: r.cost,
            history = listOf(RenewalRecord(id = Ids.uid(), date = date, expires = r.expires, cost = cost)) + r.history,
        )
    }

    data class RenewalGroups(val expired: List<Renewal>, val soon: List<Renewal>, val later: List<Renewal>, val notRenewing: List<Renewal>)

    fun groupRenewals(list: List<Renewal>, ref: String): RenewalGroups {
        val expired = ArrayList<Renewal>(); val soon = ArrayList<Renewal>(); val later = ArrayList<Renewal>(); val notRenewing = ArrayList<Renewal>()
        for (r in list) {
            if (r.notRenewing == true) notRenewing.add(r)
            else if (Dates.diffDays(ref, r.expires) < 0) expired.add(r)
            else if (Engine.renewalStatus(r, ref).days <= 30) soon.add(r)
            else later.add(r)
        }
        val byExpiry = Comparator<Renewal> { a, b -> a.expires.compareTo(b.expires) }
        return RenewalGroups(expired.sortedWith(byExpiry), soon.sortedWith(byExpiry), later.sortedWith(byExpiry), notRenewing.sortedWith(byExpiry))
    }
}
