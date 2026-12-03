package com.crowleysimon.panel.key

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.crowleysimon.panel.panel.PanelActivity
import com.crowleysimon.panel.settings.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * ORs the runtime request bit into [info]. The manifest declares
 * `canRequestFilterKeyEvents` and `flagRequestFilterKeyEvents`, but Android parses
 * that once and keeps the parsed info until the service is re-enabled, so a bound
 * info can arrive without the bit — and the framework then never calls
 * [KeyInterceptor.onKeyEvent]. Pure so the JVM test can feed the stale info.
 */
fun ensureFilterKeyEventsRequested(info: AccessibilityServiceInfo): AccessibilityServiceInfo {
    info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
    return info
}

@AndroidEntryPoint
class KeyInterceptor : AccessibilityService() {

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var appScope: CoroutineScope

    @Volatile
    private var configuredKeyCode: Int = UNSET_KEY_CODE
    private var cacheStarted = false

    override fun onCreate() {
        super.onCreate()
        // onKeyEvent cannot suspend: mirror the persisted key into a volatile cache.
        if (!cacheStarted) {
            cacheStarted = true
            appScope.launch {
                settingsStore.configuredKeyCode.collect { configuredKeyCode = it }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // After a reinstall Android reuses the previously parsed service info until
        // the service is re-enabled (device note, 2026-10-04), so re-assert the
        // request at bind time: the declared capability makes the flag settable
        // here. Without it the framework never calls onKeyEvent, and with the
        // launcher alias hidden after onboarding a dead panel button leaves no way in.
        val info = ensureFilterKeyEventsRequested(serviceInfo ?: AccessibilityServiceInfo())
        setServiceInfo(info)
        // The effective flags let the next device walk tell a flags problem from a
        // vendor hijack: a missing onKeyEvent with the bit set is not ours to fix.
        Log.i(
            TAG,
            "onServiceConnected: effective flags=0x${info.flags.toString(16)} " +
                "requestFilterKeyEvents=" +
                (info.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS != 0),
        )
    }

    override fun onInterrupt() = Unit

    /** We only filter key events; accessibility events are deliberately ignored. */
    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val decision = interceptKey(
            action = event.action,
            repeatCount = event.repeatCount,
            keyCode = event.keyCode,
            configured = configuredKeyCode,
            learning = KeyLearningState.learning.value,
        )
        return when (decision) {
            is KeyDecision.Record -> {
                KeyLearningState.record(decision.keyCode)
                false                          // let the key through while learning
            }

            KeyDecision.OpenPanel -> {
                startActivity(
                    Intent(this, PanelActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true                           // consume it: we replaced its meaning
            }

            KeyDecision.Consume -> true        // key-up / repeat of our key: swallow only

            KeyDecision.Pass -> false
        }
    }

    private companion object {
        const val TAG = "KeyInterceptor"
    }
}
