package io.github.z1d0v.kawahari.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(AppUpdateManager.isNewerVersion("0.9.1", "0.9.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v0.10.0", "0.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("1.0.0", "0.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("0.9.0", "0.9.0"))
        assertFalse(AppUpdateManager.isNewerVersion("0.8.9", "0.9.0"))
    }

    @Test
    fun `parseLatestRelease picks newest non-draft APK and extracts SHA-256 digest`() {
        val sampleJson = """
            [
              {
                "tag_name": "v0.9.1",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/z1d0v/kawahari/releases/tag/v0.9.1",
                "assets": [
                  {
                    "name": "SHA256SUMS.txt",
                    "size": 85,
                    "browser_download_url": "https://example.com/SHA256SUMS.txt"
                  },
                  {
                    "name": "kawahari-0.9.1.apk",
                    "size": 103000000,
                    "digest": "sha256:abcdef1234567890",
                    "browser_download_url": "https://github.com/z1d0v/kawahari/releases/download/v0.9.1/kawahari-0.9.1.apk"
                  }
                ]
              },
              {
                "tag_name": "v0.9.0",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/z1d0v/kawahari/releases/tag/v0.9.0",
                "assets": []
              }
            ]
        """.trimIndent()

        val found = AppUpdateManager.parseLatestRelease(sampleJson, currentVersion = "0.9.0")
        assertNotNull(found)
        found!!
        assertEquals("v0.9.1", found.tagName)
        assertEquals("kawahari-0.9.1.apk", found.apkName)
        assertEquals("abcdef1234567890", found.expectedSha256)
        assertEquals(103000000L, found.sizeBytes)

        // Same version returns null (up to date)
        assertNull(AppUpdateManager.parseLatestRelease(sampleJson, currentVersion = "0.9.1"))
    }
}
