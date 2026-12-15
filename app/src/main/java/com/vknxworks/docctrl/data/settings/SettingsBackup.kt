package com.vknxworks.docctrl.data.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * A DocCtrl settings file: reading, look and privacy switches, the same format as DocCtrl for Linux
 * ("docctrl-settings"), so a file from either restores on the other. Never the PIN, keys, recent documents,
 * bookmarks or library folders (folder permissions belong to this phone). Every field is optional, so files from
 * older or newer versions restore what they can. Privacy settings only get stricter.
 */
@Serializable
data class SettingsBackup(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val appVersion: String? = null,
    val createdAt: String? = null,
    val fit: String? = null,
    val colours: String? = null,
    val scroll: String? = null,
    val keepScreenOn: Boolean? = null,
    /** Restoring can only turn this off, never on. */
    val rememberRecents: Boolean? = null,
    val textSize: Int? = null,
    val serif: Boolean? = null,
    /** Restoring can only make it sooner. */
    val lockTimeout: String? = null,
    /** Restoring can only turn these on, never off. */
    val hideScreenshots: Boolean? = null,
    val hideRecents: Boolean? = null,
    val wallpaperColour: Boolean? = null,
    val reduceTransparency: Boolean? = null,
) {
    companion object {
        const val FORMAT = "docctrl-settings"
        const val VERSION = 1
    }
}

class BackupFormatException(val newer: Boolean) : Exception()

object SettingsBackups {
    const val MAX_BYTES = 256 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun from(s: AppSettings, wallpaperColour: Boolean, reduceTransparency: Boolean, appVersion: String, now: String) = SettingsBackup(
        appVersion = appVersion,
        createdAt = now,
        fit = s.fit.key,
        colours = s.colours.key,
        scroll = s.scroll.key,
        keepScreenOn = s.keepScreenOn,
        rememberRecents = s.rememberRecents,
        textSize = s.textSize,
        serif = s.serif,
        lockTimeout = s.lockTimeout.name,
        hideScreenshots = s.hideScreenshots,
        hideRecents = s.hideRecents,
        wallpaperColour = wallpaperColour,
        reduceTransparency = reduceTransparency,
    )

    fun export(b: SettingsBackup): String = json.encodeToString(SettingsBackup.serializer(), b)

    fun parse(text: String): SettingsBackup {
        // The format has to be in the file itself, not just the default of a missing field.
        val format = runCatching { (json.parseToJsonElement(text) as? JsonObject)?.get("format")?.jsonPrimitive?.contentOrNull }.getOrNull()
        if (format != SettingsBackup.FORMAT) throw BackupFormatException(newer = false)
        val b = runCatching { json.decodeFromString(SettingsBackup.serializer(), text) }.getOrNull()
            ?: throw BackupFormatException(newer = false)
        return check(b)
    }

    fun check(b: SettingsBackup): SettingsBackup {
        if (b.format != SettingsBackup.FORMAT) throw BackupFormatException(newer = false)
        if (b.version > SettingsBackup.VERSION) throw BackupFormatException(newer = true)
        return b
    }

    /**
     * [b] applied to [cur]: reading settings are replaced (anything unknown stays as it is); privacy only gets
     * stricter: the file can turn remembering recent documents off, never on, make "Lock again" sooner, never
     * later, and turn the hide switches on, never off.
     */
    fun apply(b: SettingsBackup, cur: AppSettings): AppSettings {
        val lock = LockTimeout.entries.firstOrNull { it.name == b.lockTimeout }
        return cur.copy(
            fit = Fit.entries.firstOrNull { it.key == b.fit } ?: cur.fit,
            colours = PageColours.entries.firstOrNull { it.key == b.colours } ?: cur.colours,
            scroll = Scroll.entries.firstOrNull { it.key == b.scroll } ?: cur.scroll,
            keepScreenOn = b.keepScreenOn ?: cur.keepScreenOn,
            rememberRecents = cur.rememberRecents && b.rememberRecents != false,
            textSize = b.textSize?.takeIf { it in TEXT_SIZES } ?: cur.textSize,
            serif = b.serif ?: cur.serif,
            lockTimeout = if (lock != null && lock.ordinal <= cur.lockTimeout.ordinal) lock else cur.lockTimeout,
            hideScreenshots = cur.hideScreenshots || b.hideScreenshots == true,
            hideRecents = cur.hideRecents || b.hideRecents == true,
        )
    }
}
