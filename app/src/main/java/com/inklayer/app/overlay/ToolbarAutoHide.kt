package com.inklayer.app.overlay

/** FULL: every tool. PILL: current tool and Draw/Touch only. LINE: a thin mark at the screen edge. */
enum class ToolbarSize { FULL, PILL, LINE }

data class ToolbarLook(val size: ToolbarSize, val faded: Boolean = false)

/** How the small toolbar gets out of the way when it is not used (no Android classes: JVM-tested). */
object ToolbarAutoHide {
    const val SHRINK_MS = 6_000L
    const val FADE_MS = 3_000L

    data class Step(val look: ToolbarLook, val afterMs: Long)

    /** What happens next if the toolbar is left alone; null when it already rests. */
    fun next(look: ToolbarLook, video: Boolean): Step? = when (look.size) {
        ToolbarSize.FULL -> Step(ToolbarLook(ToolbarSize.PILL), SHRINK_MS)
        ToolbarSize.PILL -> when {
            video -> Step(ToolbarLook(ToolbarSize.LINE), if (look.faded) 0 else FADE_MS)
            look.faded -> null
            else -> Step(look.copy(faded = true), FADE_MS)
        }
        ToolbarSize.LINE -> if (video) null else Step(ToolbarLook(ToolbarSize.PILL, faded = true), 0)
    }
}
