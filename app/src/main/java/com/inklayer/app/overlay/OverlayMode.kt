package com.inklayer.app.overlay

/**
 * WRITING: drawing surface intercepts stylus/touch input; the app underneath does not receive it.
 * BROWSE: drawing surface stays visible but is made non-touchable (WindowManager FLAG_NOT_TOUCHABLE),
 * so events fall through to whatever app is underneath. Android 12+ overlays cannot do both at once,
 * so switching between these two explicit modes is how InkLayer reconciles drawing with interacting.
 */
enum class OverlayMode {
    HIDDEN,
    WRITING,
    BROWSE
}
