package com.inklayer.app.capture

import kotlinx.coroutines.flow.MutableStateFlow

/** Lets the capture service ask the overlay to step out of the way while a frame is grabbed. */
object CaptureSignals {
    /** True while a screenshot is being taken: every InkLayer window must be invisible. */
    val hideOverlays = MutableStateFlow(false)

    /** True while the meaning card is on screen, so the toolbar and ink don't cover it. */
    val cardOpen = MutableStateFlow(false)
}
