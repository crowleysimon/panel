package com.crowleysimon.panel.ui.nav

import android.os.Bundle
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList

class Navigator(initialStack: List<Screen> = listOf(Screen.Panel)) {
    private val stack: SnapshotStateList<Screen> = mutableStateListOf<Screen>().apply {
        addAll(initialStack.ifEmpty { listOf(Screen.Panel) })
    }

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun replaceTop(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun popToRoot() {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Writes the stack into [outState] so recreation and process death restore it (family §2). */
    fun saveTo(outState: Bundle) {
        outState.putStringArrayList(STACK_KEY, ArrayList(stack.map { it.saveKey() }))
    }

    companion object {
        private const val STACK_KEY = "navigator.stack"

        /** Rebuilds the stack saved by [saveTo]; a fresh [Screen.Panel] root otherwise. */
        fun restore(state: Bundle?): Navigator =
            Navigator(
                state?.getStringArrayList(STACK_KEY)
                    ?.mapNotNull(::screenForKey)
                    .orEmpty(),
            )
    }
}
