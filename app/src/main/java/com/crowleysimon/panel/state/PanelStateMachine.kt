package com.crowleysimon.panel.state

enum class PanelPage { NOTIFICATIONS, QUICK_SETTINGS }

data class PanelUiState(
    val page: PanelPage = PanelPage.NOTIFICATIONS,
    val visible: Boolean = false,
    val lastFlipAtMs: Long = 0L,
    val ownJumpPending: Boolean = false,
)

class PanelStateMachine(
    private val debounceMs: Long = 300,
) {
    var state: PanelUiState = PanelUiState()
        private set

    /** The navigator stack owns Setup; a fresh session always starts on Notifications. */
    fun onCreate() {
        state = PanelUiState()
    }

    /** Adopts the page a saved session restores after recreation or process death (family §2). */
    fun restorePage(page: PanelPage) {
        state = state.copy(page = page)
    }

    fun onNewIntent(nowMs: Long) {
        if (!state.visible) {
            // Stopped activity: this press is a fresh summon, not a flip (spec §2, §5.1).
            state = state.copy(lastFlipAtMs = nowMs)
            return
        }
        if (nowMs - state.lastFlipAtMs < debounceMs) return
        val target = when (state.page) {
            PanelPage.NOTIFICATIONS -> PanelPage.QUICK_SETTINGS
            PanelPage.QUICK_SETTINGS -> PanelPage.NOTIFICATIONS
        }
        state = state.copy(page = target, lastFlipAtMs = nowMs)
    }

    fun markOwnJump() {
        state = state.copy(ownJumpPending = true)
    }

    fun clearOwnJump() {
        state = state.copy(ownJumpPending = false)
    }

    fun onPause() {
        if (state.ownJumpPending) {
            state = state.copy(visible = false)
            return
        }
        state = state.copy(
            visible = false,
            page = PanelPage.NOTIFICATIONS,
        )
    }

    fun onResume() {
        state = state.copy(visible = true, ownJumpPending = false)
    }
}
