// SPDX-License-Identifier: Apache-2.0
package uk.mr_biz.fourlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * P1: the library contains no accessibility code, and no way to type into or
 * tap another app. Read from the source set so it runs with every other test
 * and fails the moment someone adds an import.
 */
class NoAccessibilityCodeTest {

    private val sources = File("src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java", "xml") }.toList()

    @Test fun `the main source set is where we think it is`() {
        assertTrue(sources.any { it.name == "FourLinkProvider.kt" })
    }

    @Test fun `no accessibility, input-method or gesture API is referenced`() {
        val forbidden = listOf(
            "accessibilityservice", "AccessibilityService", "AccessibilityNodeInfo", "AccessibilityEvent",
            "performGlobalAction", "dispatchGesture", "ACTION_CLICK", "ACTION_SET_TEXT",
            "InputMethodService", "inputmethod", "ClipboardManager", "UiAutomation",
        )
        val hits = sources.flatMap { f -> forbidden.filter { f.readText().contains(it) }.map { "${f.name}: $it" } }
        assertEquals(emptyList<String>(), hits)
    }

    @Test fun `the only Android entry points are the provider, the client, the art frame, the pairing helper, the stores, the state and the receiver`() {
        val android = sources.filter { it.path.contains("/android/") }.map { it.name }.sorted()
        assertEquals(
            listOf("FourLinkArt.kt", "FourLinkClient.kt", "FourLinkProvider.kt", "FourLinkState.kt", "FourLinkStores.kt", "PackageRemovedReceiver.kt", "PackageSigners.kt", "PairingRequest.kt"),
            android,
        )
        // And nothing outside that folder imports android.* — the deciding code is pure.
        val leaks = sources.filter { !it.path.contains("/android/") && it.extension == "kt" && it.readText().contains("import android.") }
        assertEquals(emptyList<File>(), leaks)
    }

    /** §15c: state is never announced through a URI any app may observe, and every ping names its package. */
    @Test fun `state goes by explicit broadcast, never notifyChange`() {
        val hits = sources.filter { it.readText().contains("notifyChange") }.map { it.name }
        assertEquals(emptyList<String>(), hits)
        val state = sources.single { it.name == "FourLinkState.kt" }.readText()
        assertTrue(state.contains("Intent(State.ACTION_STATE).setPackage(subscriber)"))
        // State v2 §4: two calls (Android 14+ shares the sender's identity), both of the ONE intent built with setPackage.
        assertEquals(1, Regex("Intent\\(State.ACTION_STATE\\)").findAll(state).count())
        assertEquals(Regex("sendBroadcast\\(").findAll(state).count(), Regex("sendBroadcast\\(intent[,)]").findAll(state).count())
        // The ping comes from another app: a context-registered receiver must be exported.
        assertTrue(state.contains("Context.RECEIVER_EXPORTED"))
    }
}
