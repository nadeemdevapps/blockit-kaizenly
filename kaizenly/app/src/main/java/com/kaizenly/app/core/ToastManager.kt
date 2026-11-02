package com.kaizenly.app.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Singleton toast manager. Any screen can call [show] to display a custom MaterialCardView
 * toast at the bottom center of the screen. The [ToastOverlay] composable (placed in
 * MainActivity's root) collects [message] and renders the animated card.
 *
 * Blockit parity: HomeActivity.i2(String, boolean) — MaterialCardView toast, radius 19dp,
 * elevation 6dp, enter 240ms (alpha 0→1 + translationY 12dp→0), exit 220ms (alpha→0 +
 * translationY 10dp), auto-dismiss 2600ms. Duplicate message resets the timer.
 */
object ToastManager {
    private val _message = MutableStateFlow("")
    private val _counter = MutableStateFlow(0)

    val message: StateFlow<String> = _message.asStateFlow()
    val counter: StateFlow<Int> = _counter.asStateFlow()

    fun show(message: String) {
        _message.value = message
        _counter.value = _counter.value + 1
    }

    fun dismiss() {
        _message.value = ""
    }
}
