package com.lifora.app.ui.settings

import com.lifora.app.domain.named
import com.lifora.app.domain.APP
import com.lifora.app.domain.Edition
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.ui.graphics.vector.ImageVector
import com.lifora.app.platform.DEVICE
import com.lifora.app.platform.IS_COMPUTER
import com.lifora.app.platform.Updater
import com.lifora.app.domain.Together
import com.lifora.app.ui.together.SOCIAL_LINK as SOCIAL

/** The groups on the first page of Settings, in their order. The guide and what one uses stand on top, their names say enough. */
internal enum class SGroup(private val text: String?) {
    START(null), DAY("Your day"), LOOK("Look"), LISTS("Your lists"), SAFE("Privacy and data"), HERE("This");

    val label get() = if (this == HERE) "This $DEVICE" else if (this == LOOK && Edition.money) "Look and money" else text
}

/**
 * The pages of Settings, one subject each, in their order. [key] is what a link may name as focus, [about] says what a page is for to somebody
 * who has never opened it, and [words] are other words a person may look for ([findSettings]).
 */
internal enum class SPage(val key: String, private val called: String, private val does: String, val icon: ImageVector, val group: SGroup, val words: String = "", private val computer: Boolean = false) {
    GUIDE("guide", "How to use Lifora", "Learn it step by step", Icons.AutoMirrored.Outlined.HelpOutline, SGroup.START, "help learn start guide tips tutorial features"),
    USE("use", "What you use", "Show or put away pages", Icons.Outlined.Checklist, SGroup.START, "hide pages menu tabs simple not used yet trading remove first steps set up"),
    NOTIFY("notifications", "Reminders", "What Lifora tells you, and when", Icons.Outlined.Notifications, SGroup.DAY, "notifications alerts sound summaries"),
    PLANNING("planning", "Planning", "Hours, breaks and days off", Icons.Outlined.Schedule, SGroup.DAY, "work hours auto-plan schedule weekend"),
    GOOGLE_CALENDAR("google-calendar", "Google Calendar", "See your plans there too", Icons.Outlined.Event, SGroup.DAY, "sync connect gmail claude duet"),
    SOCIAL_LINK(SOCIAL, "Social Link", "Share people and tasks", Icons.Outlined.Group, SGroup.DAY, "connect together birthdays friends contacts app"),
    LOOK("look", "Themes and colours", "Light or dark, theme, colour", Icons.Outlined.Palette, SGroup.LOOK, "look theme color appearance glass flat lines night"),
    CURRENCY("currency", "Currency", "For the rough costs on your bucket list", Icons.Outlined.Payments, SGroup.LOOK, "rupee dollar euro country exchange rate convert foreign"),
    AREAS("areas", "Life areas", "Like health, family and career", Icons.Outlined.Spa, SGroup.LISTS, "balance work parts of life"),
    CATEGORIES("categories", "Categories", "Like home, travel and health", Icons.Outlined.Sell, SGroup.LISTS, "labels groups"),
    TEMPLATES("templates", "Templates", "Tasks ready to use again", Icons.Outlined.ContentCopy, SGroup.LISTS, "copy checklist repeat"),
    LOCK("lock", "Lock and hidden", "Lock Lifora, see hidden items", Icons.Outlined.Lock, SGroup.SAFE, "privacy password security fingerprint face pin secret"),
    BACKUP("backup", "Backup and export", "Save a copy, Excel and PDF", Icons.Outlined.Backup, SGroup.SAFE, "file import save data remove sample example money"),
    ASSISTANTS("assistants", "AI assistants", "Use Lifora from Claude and others", Icons.Outlined.AutoAwesome, SGroup.HERE, "ai chatgpt gemini grok connect", computer = true),
    GENERAL("general", if (IS_COMPUTER) "Window and shortcuts" else "Widgets and voice", if (IS_COMPUTER) "Size, start and keyboard" else "Home screen, spoken language",
        if (IS_COMPUTER) Icons.Outlined.Computer else Icons.Outlined.PhoneAndroid, SGroup.HERE, "general"),
    ABOUT("about", "About and updates", "Version, what's new, privacy", Icons.Outlined.Info, SGroup.HERE, "general new version");

    val label get() = if (Edition.money && this == CURRENCY) "Money and currency" else called.named()
    val about get() = (if (!Edition.money) does else when (this) { LOCK -> "Lock Lifora on this $DEVICE"; ABOUT -> "Version and privacy"; CURRENCY -> "How amounts are written"; CATEGORIES -> "Like food, travel and bills"; else -> does }).named()

    companion object {
        /** What is not about money. */
        private val LIFE = setOf(PLANNING, GOOGLE_CALENDAR, SOCIAL_LINK, AREAS, TEMPLATES, ASSISTANTS)
        /** Those this device has. */
        val shown get() = entries.filter { (!Edition.money || it !in LIFE) && (IS_COMPUTER || !it.computer) && (it != GOOGLE_CALENDAR || Edition.googleCalendar) && (it != SOCIAL_LINK || Together.on) && (it != ASSISTANTS || !Together.test) /* it would put the test version in the place of the real one there */ }
        /** A notification names a backup as "backup:2026-12"; a found option is "backup:Erase all data". */
        fun of(focus: String?) = shown.find { it.key == focus?.substringBefore(':') }
    }
}

/** One option that can be looked for: the words on its row or above its card ([found] marks that place), and other words for it. [page] null is the account at the top of the first page. */
internal class Option(val page: SPage?, val label: String, val words: String = "")

/**
 * The options by name, so somebody who does not know the page still finds them. Those of only one kind of device are in its DeviceRows.kt.
 * SettingsMapTest opens every one of them, so a renamed row cannot be forgotten here.
 */
internal val OPTIONS: List<Option> get() = if (Edition.money) EVERY_OPTION.filter { it.page !in SPage.entries - SPage.shown.toSet() && it.label !in LIFE_OPTIONS } else EVERY_OPTION.filter { it.page != SPage.GOOGLE_CALENDAR || Edition.googleCalendar }

/** Rows that are not in the app Money. */
private val LIFE_OPTIONS = setOf("Hidden tasks and habits", "Focus timer over other apps", ALWAYS_ON, NEWS, TEST_VERSIONS)

private val EVERY_OPTION: List<Option> get() = listOf(
    Option(null, "Your name", "account profile"),
    Option(null, "Google Drive", "account sync login sign in out logout cloud save devices"),
    Option(SPage.NOTIFY, "Alerts on this device", "turn off on reminders permission test"),
    Option(SPage.NOTIFY, "Morning brief", "daily summary time"),
    Option(SPage.NOTIFY, "Evening nudge", "daily summary time"),
    Option(SPage.NOTIFY, "Monthly review", "report summary"),
    Option(SPage.NOTIFY, "What $APP reminds you of", "habits renewals warranties tasks backups bills budgets"),
    Option(SPage.NOTIFY, "Quiet hours", "night silent sleep do not disturb no reminders"),
    Option(SPage.NOTIFY, "How early", "remind before days minutes tasks bills"),
    Option(SPage.PLANNING, "Day starts", "work hours morning"),
    Option(SPage.PLANNING, "Day ends", "work hours evening"),
    Option(SPage.PLANNING, "Break between tasks", "gap pause"),
    Option(SPage.PLANNING, "Planning days", "weekend holiday sunday"),
    Option(SPage.PLANNING, "Finish early", "deadline buffer"),
    Option(SPage.PLANNING, "Use my real task lengths", "estimate duration"),
    Option(SPage.PLANNING, "Day types", "college free holiday busy hours kind of day"),
    Option(SPage.LOOK, "Background", "plain gradient page wallpaper"),
    Option(SPage.LOOK, "Your own colours", "pick custom color wheel accent"),
    Option(SPage.LOOK, "Light or dark", "night mode shade automatic"),
    Option(SPage.LOOK, "Move tiles", "order drag arrange usual"),
    Option(SPage.LOOK, "Same on all my devices", "sync theme color tiles"),
    Option(SPage.CURRENCY, "How amounts look", "decimals sign symbol numbers comma"),
    Option(SPage.AREAS, "Life area nudges", "quiet balance reminder"),
    Option(SPage.LOCK, "Lock $APP", "fingerprint face pin password"),
    Option(SPage.LOCK, "Hidden tasks and habits", "show private secret"),
    Option(SPage.BACKUP, "Download backup", "save copy file"),
    Option(SPage.BACKUP, "Restore from file", "import bring back"),
    Option(SPage.BACKUP, "Backup reminder"),
    Option(SPage.BACKUP, "Download Excel", "export spreadsheet"),
    Option(SPage.BACKUP, "Download PDF", "export report print"),
    Option(SPage.BACKUP, "Erase all data", "delete reset clear account"),
    Option(SPage.ABOUT, "Privacy policy", "data"),
    Option(SPage.ABOUT, NEWS, "release notes changes changelog update versions history"),
    Option(SPage.GENERAL, ALWAYS_ON, "screen saver display focus full screen awake"),
) + DEVICE_OPTIONS +
    // only where Lifora updates itself
    if (Updater.on) listOf(Option(SPage.ABOUT, TEST_VERSIONS, "beta experimental early preview try new features update")) else emptyList()

/** A page or an option that fits what was typed. */
internal class SettingFound(val page: SPage?, val option: String?) {
    val label get() = option ?: page!!.label
    /** Where it is, under its name. */
    val place get() = if (option == null) page!!.about else page?.label ?: "Account"
    /** Opens it from anywhere: the focus of the Settings tab. */
    val focus get() = listOfNotNull(page?.key ?: ACCOUNT, option).joinToString(":")
}

internal const val ACCOUNT = "account"
/** The part of "About and updates" with the release notes. */
internal const val NEWS = "What's new"
/** The switch for the timer alone on the screen (ui/shell/FocusCalm.kt). */
internal const val ALWAYS_ON = "Always-on focus timer"

/** Words people type around what they look for. */
internal val FILLER = setOf("how", "to", "do", "i", "the", "a", "my", "change", "set", "where", "is", "can", "settings", "setting")
/** Not \p{N} for the digits: Kotlin on an iPhone does not know it and stops the app. */
private val BREAK = Regex("[^\\p{L}\\p{M}\\d]+")
internal fun wordsOf(s: String) = s.lowercase().split(BREAK).filter { it.isNotEmpty() }

/** Pages and options for [q], the best first. With [names] only what is called so, not what is only about it (the search over everything). */
internal fun findSettings(q: String, names: Boolean = false): List<SettingFound> {
    val typed = wordsOf(q)
    val terms = typed.filter { it !in FILLER }.ifEmpty { typed }
    if (terms.isEmpty()) return emptyList()
    fun rank(label: String, more: String): Int? {
        val name = wordsOf(label)
        fun fits(words: List<String>) = terms.all { t -> words.any { it.startsWith(t) } }
        return if (name.first().startsWith(terms.first()) && fits(name)) 0 else if (fits(name)) 1 else if (!names && fits(name + wordsOf(more))) 2 else null
    }
    val pages = SPage.shown.mapNotNull { p -> rank(p.label, "${p.about} ${p.words}")?.let { it to SettingFound(p, null) } }
    val options = OPTIONS.mapNotNull { o -> rank(o.label, o.words)?.let { it to SettingFound(o.page, o.label) } }
    return (pages + options).sortedBy { it.first }.map { it.second }
}
