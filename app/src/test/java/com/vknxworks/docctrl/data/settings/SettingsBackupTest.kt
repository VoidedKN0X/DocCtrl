package com.vknxworks.docctrl.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SettingsBackupTest {
    @Test
    fun roundTripAndStricterOnly() {
        val s = AppSettings(fit = Fit.PAGE, colours = PageColours.SEPIA, textSize = 130, lockTimeout = LockTimeout.MINUTES_5, hideRecents = true)
        val text = SettingsBackups.export(SettingsBackups.from(s, wallpaperColour = false, reduceTransparency = true, appVersion = "0.1.0", now = "2026-01-02T10:00:00+01:00"))
        val b = SettingsBackups.parse(text)
        assertEquals(false, b.wallpaperColour)
        assertEquals(true, b.reduceTransparency)
        val cur = AppSettings(lockTimeout = LockTimeout.MINUTE_1, rememberRecents = false)
        val back = SettingsBackups.apply(b, cur)
        assertEquals(Fit.PAGE, back.fit)
        assertEquals(PageColours.SEPIA, back.colours)
        assertEquals(130, back.textSize)
        // A file never makes "Lock again" wait longer, never turns recents back on, never turns hiding off.
        assertEquals(LockTimeout.MINUTE_1, back.lockTimeout)
        assertFalse(back.rememberRecents)
        assertTrue(back.hideRecents)
        assertEquals(LockTimeout.IMMEDIATELY, SettingsBackups.apply(SettingsBackup(lockTimeout = "IMMEDIATELY"), cur).lockTimeout)
    }

    /** A file saved by DocCtrl for Linux restores here (its extra fields are ignored). */
    @Test
    fun linuxFile() {
        val linux = """{
          "format": "docctrl-settings", "version": 1, "appVersion": "1.0.1", "createdAt": "2026-12-14T20:00:00+01:00",
          "fit": "page", "colours": "night", "scroll": "single", "keepScreenOn": false, "rememberRecents": true,
          "textSize": 115, "serif": false, "useXdgFolders": true, "extraFolders": ["/home/user/Books"],
          "lockTimeout": "HOUR_1", "theme": "black", "wallpaperColour": true, "reduceTransparency": false
        }"""
        val s = SettingsBackups.apply(SettingsBackups.parse(linux), AppSettings(lockTimeout = LockTimeout.RESTART))
        assertEquals(Fit.PAGE, s.fit)
        assertEquals(PageColours.NIGHT, s.colours)
        assertEquals(Scroll.SINGLE, s.scroll)
        assertFalse(s.keepScreenOn)
        assertEquals(115, s.textSize)
        assertFalse(s.serif)
        assertEquals(LockTimeout.HOUR_1, s.lockTimeout)
    }

    @Test
    fun rejectsOtherFiles() {
        for (t in listOf("{}", "not json", """{"format":"sumctrl-settings","version":1}""")) {
            try {
                SettingsBackups.parse(t)
                fail(t)
            } catch (e: BackupFormatException) {
                assertFalse(e.newer)
            }
        }
        try {
            SettingsBackups.parse("""{"format":"docctrl-settings","version":9}""")
            fail()
        } catch (e: BackupFormatException) {
            assertTrue(e.newer)
        }
        val s = SettingsBackups.apply(SettingsBackups.parse("""{"format":"docctrl-settings","version":1,"fit":"nonsense","textSize":3}"""), AppSettings())
        assertEquals(Fit.WIDTH, s.fit)
        assertEquals(100, s.textSize)
    }
}
