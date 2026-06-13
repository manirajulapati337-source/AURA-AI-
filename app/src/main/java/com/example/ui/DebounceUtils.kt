package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

/**
 * State helper to prevent double-keystroke input issues typical in web-streamed emulators.
 */
class InputDebouncer {
    private var lastTimeMs = 0L
    private var lastText = ""

    fun sanitize(old: String, new: String): String {
        val now = System.currentTimeMillis()
        
        // Scenario 1: single change with 2 identical characters added at once (e.g. "a" -> "aaa")
        if (new.length == old.length + 2) {
            var diffIndex = 0
            while (diffIndex < old.length && diffIndex < new.length && old[diffIndex] == new[diffIndex]) {
                diffIndex++
            }
            if (diffIndex < new.length - 1 && new[diffIndex] == new[diffIndex + 1]) {
                lastTimeMs = now
                lastText = new.substring(0, diffIndex + 1) + new.substring(diffIndex + 2)
                return lastText
            }
        }
        
        // Scenario 2: consecutive calls close to each other (< 55ms) appending the same character twice
        if (now - lastTimeMs < 55L && new.length == old.length + 1 && old == lastText) {
            val addedChar = new.lastOrNull()
            if (addedChar != null && old.endsWith(addedChar)) {
                return old
            }
        }
        
        lastTimeMs = now
        lastText = new
        return new
    }
}

@Composable
fun rememberInputDebouncer(): InputDebouncer {
    return remember { InputDebouncer() }
}

/**
 * Extension on Modifier to prevent double clicking/tapping on clickable elements.
 */
fun Modifier.clickableDebounced(
    enabled: Boolean = true,
    delayMs: Long = 400L,
    onClick: () -> Unit
): Modifier = composed {
    var lastClickTime by remember { mutableStateOf(0L) }
    this.clickable(enabled = enabled) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastClickTime >= delayMs) {
            lastClickTime = currentTime
            onClick()
        }
    }
}

/**
 * Wraps an onClick callback with visual/time-based debounce protection.
 */
@Composable
fun rememberDebouncedClick(delayMs: Long = 400L, onClick: () -> Unit): () -> Unit {
    var lastClickTime by remember { mutableStateOf(0L) }
    return remember(onClick) {
        {
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastClickTime >= delayMs) {
                lastClickTime = currentTime
                onClick()
            }
        }
    }
}
