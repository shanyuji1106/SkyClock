package com.justin.skyclock.content

// Dimensions in dp. The target is the 3rd AppKit reference at 84/64 scale.
// Keep the same touch height even when the timer adds two more actions.
internal object BarLayout {
    const val hit = 64
    const val inset = 10
    const val gap = 20
    const val margin = 4
    // The same external toolbar surface for every menu, including resize errors.
    const val host = 960
    const val command = 112
    const val play = 154
    const val reset = 100
    const val face = 144
    const val size = 120
    const val hint = 148
    fun mode(focus: Boolean) = if (focus) 124 else 158
    fun setting(focus: Boolean) = if (focus) 102 else 148
    fun close(focus: Boolean) = if (focus) 102 else 132
}
