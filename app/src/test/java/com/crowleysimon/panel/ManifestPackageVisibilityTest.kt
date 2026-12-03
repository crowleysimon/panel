package com.crowleysimon.panel

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * The notification listener resolves a posting app's label and icon through
 * `PackageManager`. Since Android 11 those calls only see packages the
 * manifest declares in `<queries>`; without a launcher-intent query Calendar
 * and Gmail are invisible, so their rows fall back to the raw package id and
 * a letter. Robolectric does not apply package-visibility filtering, so this
 * reads the *merged* manifest rather than the source file and catches both an
 * AGP merge that drops the declaration and a dependency that overwrites it.
 */
class ManifestPackageVisibilityTest {

    @Test
    fun `the merged manifest can see launcher apps that post notifications`() {
        val manifest = mergedManifest()
        val queries = manifest.getElementsByTagName("queries")
        val hasLauncherQuery = (0 until queries.length)
            .map { queries.item(it) as Element }
            .flatMap { queriesElement ->
                val intents = queriesElement.getElementsByTagName("intent")
                (0 until intents.length).map { intents.item(it) as Element }
            }
            .any { intent ->
                intent.androidNames("action").contains("android.intent.action.MAIN") &&
                    intent.androidNames("category")
                        .contains("android.intent.category.LAUNCHER")
            }

        assertTrue(
            "the merged manifest must declare <queries><intent> for " +
                "android.intent.action.MAIN / android.intent.category.LAUNCHER, " +
                "or notification rows cannot resolve Calendar/Gmail labels and icons; " +
                "queries were ${queries.describe()}",
            hasLauncherQuery,
        )
    }

    private fun mergedManifest(): Document {
        val candidates = listOf(
            "build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml",
            "../app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml",
            "app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml",
            "build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml",
            "../app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml",
            "app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml",
        )
        val file = candidates.map(::File).firstOrNull { it.isFile }
            ?: error("could not locate a merged AndroidManifest.xml from ${File(".").absolutePath}")
        return DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(file)
    }

    private fun Element.androidNames(tag: String): List<String> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map {
            (nodes.item(it) as Element).getAttributeNS(ANDROID_NAMESPACE, "name")
        }
    }

    private fun org.w3c.dom.NodeList.describe(): List<String> =
        (0 until length).map { (item(it) as Element).textContent.trim() }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
