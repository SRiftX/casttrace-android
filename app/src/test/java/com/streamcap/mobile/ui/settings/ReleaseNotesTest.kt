package com.streamcap.mobile.ui.settings

import com.streamcap.mobile.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    @Test
    fun releaseNotesVersionMatchesInstalledApplicationVersion() {
        assertEquals(BuildConfig.VERSION_NAME, ReleaseNotes.VERSION)
    }

    @Test
    fun releaseNotesCoverTheDocumentedUserFacingChanges() {
        val content = ReleaseNotes.changes.joinToString(" ")

        assertTrue(content.contains("浏览器搜索"))
        assertTrue(content.contains("批量导入"))
        assertTrue(content.contains("自动识别"))
        assertTrue(content.contains("录制"))
        assertTrue(content.contains("最近浏览"))
    }
}
