package com.example

import com.example.core.common.AppConstants
import com.example.core.dictionary.BundledTerminologyDataset
import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDirection
import com.example.core.domain.model.TranslationDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase7ReleaseAuditTest {

    @Test
    fun `all six direct language directions are defined and distinct`() {
        val directions = TranslationDirection.ALL_INITIAL_DIRECTIONS
        assertEquals(6, directions.size)
        assertEquals(6, directions.toSet().size)
        directions.forEach { dir ->
            assertFalse(dir.source == dir.target)
        }
        assertTrue(SupportedLanguage.ARABIC.isRtl)
        assertFalse(SupportedLanguage.TURKISH.isRtl)
        assertFalse(SupportedLanguage.ENGLISH.isRtl)
    }

    @Test
    fun `bundled terminology covers all six directions across religious and news domains`() {
        val entries = BundledTerminologyDataset.entries
        assertTrue(entries.isNotEmpty())
        TranslationDirection.ALL_INITIAL_DIRECTIONS.forEach { dir ->
            val hasReligious = entries.any { it.direction == dir && it.domain == TranslationDomain.RELIGIOUS }
            val hasNews = entries.any { it.direction == dir && it.domain == TranslationDomain.NEWS }
            assertTrue("Missing RELIGIOUS terminology for ${dir.source.code}->${dir.target.code}", hasReligious)
            assertTrue("Missing NEWS terminology for ${dir.source.code}->${dir.target.code}", hasNews)
        }
    }

    @Test
    fun `app identity constants match Apache 2 offline release requirements`() {
        assertEquals("Lisan AI", AppConstants.APP_NAME)
        assertEquals("org.lisanai.app", AppConstants.APPLICATION_ID)
        assertEquals("Apache License 2.0", AppConstants.LICENSE_NAME)
        assertEquals("1.0.0", AppConstants.VERSION_NAME)
    }

    @Test
    fun `source manifest scopes permissions cleanly and disables backup`() {
        val manifest = File("src/main/AndroidManifest.xml")
        assertTrue("Expected src/main/AndroidManifest.xml to exist", manifest.exists())
        val content = manifest.readText(Charsets.UTF_8)
        assertTrue(content.contains("""android:allowBackup="false""""))
        assertTrue(content.contains("""android:supportsRtl="true""""))
        assertTrue(content.contains("""android:name="android.permission.INTERNET""""))
        assertTrue(content.contains("""android:name="android.permission.ACCESS_NETWORK_STATE""""))
        assertTrue(content.contains("""tools:node="remove""""))
        assertFalse(content.contains("READ_EXTERNAL_STORAGE"))
        assertFalse(content.contains("READ_MEDIA_IMAGES"))
    }
}
