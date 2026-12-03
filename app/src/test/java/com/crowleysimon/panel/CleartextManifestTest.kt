package com.crowleysimon.panel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A static check of the manifest, not a tier-4 test: cleartext is permitted by
 * default on Android, so it has to be refused explicitly ("HTTPS only; cleartext
 * disabled"). It is named for what it reads — the manifest — because it drives no
 * production code and cannot observe the runtime effect. The runtime half ("a
 * cleartext request is refused") is on the device checklist.
 *
 * Panel made no network calls when this was found, which is exactly why the
 * declaration matters: the default would have quietly permitted cleartext the
 * moment a call was added.
 */
class CleartextManifestTest {
    private fun manifest(): String {
        val candidates = listOf<String>(
            "app/src/main/AndroidManifest.xml",
            "../app/src/main/AndroidManifest.xml",
            "src/main/AndroidManifest.xml",
        )
        val file = candidates.map(::File).firstOrNull { it.isFile }
            ?: error("could not locate AndroidManifest.xml from ${java.io.File(".").absolutePath}")
        return file.readText()
    }

    @Test
    fun `the manifest declares cleartext refused on the application`() {
        val xml = manifest()
        assertTrue(
            "android:usesCleartextTraffic=\"false\" must be declared on <application>",
            xml.contains("android:usesCleartextTraffic=\"false\""),
        )
    }

    @Test
    fun `the cleartext declaration is on the application element, not merely present`() {
        // A stray attribute in a comment would satisfy a substring check, so
        // confirm the application block itself carries it.
        val application = manifest()
            .substringAfter("<application")
            .substringBefore(">")
        assertEquals(
            "the attribute must be on <application>, which is where the platform reads it",
            1,
            Regex("android:usesCleartextTraffic=\"false\"").findAll(application).count(),
        )
    }
}
