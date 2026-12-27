package com.engtap.app

import com.engtap.app.core.update.GitHubReleaseParser
import com.engtap.app.core.update.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun versionComparator_handlesStandardAndPrefixedVersions() {
        assertTrue(VersionComparator.isNewer("1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("v1.1.0", "1.0.9"))
        assertTrue(VersionComparator.isNewer("1.2", "1.1.9"))
        assertTrue(VersionComparator.isNewer("v1.0.0", "0.1.0-mvp"))
        assertTrue(VersionComparator.isNewer("2.0.0", "1.99.99"))

        assertFalse(VersionComparator.isNewer("1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "1.0.1"))
        assertFalse(VersionComparator.isNewer("0.9.5", "1.0.0"))
    }

    @Test
    fun githubReleaseParser_extractsApkAssetAndMetadata() {
        val json = """
            {
              "tag_name": "v1.2.3",
              "name": "EngTap v1.2.3",
              "draft": false,
              "body": "Исправлены ошибки и улучшен тренажёр",
              "html_url": "https://github.com/uykite/EngTap/releases/tag/v1.2.3",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://example.com/checksums.txt"
                },
                {
                  "name": "engtap.apk",
                  "size": 12345678,
                  "browser_download_url": "https://example.com/engtap.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parse(json)
        assertNotNull(parsed)
        assertEquals("v1.2.3", parsed?.tagName)
        assertEquals("1.2.3", parsed?.versionName)
        assertEquals("EngTap v1.2.3", parsed?.title)
        assertEquals("Исправлены ошибки и улучшен тренажёр", parsed?.releaseNotes)
        assertEquals("https://example.com/engtap.apk", parsed?.apkDownloadUrl)
        assertEquals(12345678L, parsed?.apkSizeBytes)
    }

    @Test
    fun githubReleaseParser_returnsNullWithoutApkOrForDraft() {
        val noApk = """
            {
              "tag_name": "v1.2.3",
              "draft": false,
              "assets": [
                { "name": "notes.txt", "browser_download_url": "https://example.com/notes.txt" }
              ]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parse(noApk))

        val draft = """
            {
              "tag_name": "v1.2.3",
              "draft": true,
              "assets": [
                { "name": "engtap.apk", "browser_download_url": "https://example.com/engtap.apk" }
              ]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parse(draft))
    }
}
