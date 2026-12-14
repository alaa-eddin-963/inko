package com.inklayer.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ToolbarAutoHideTest {
    private fun rest(start: ToolbarLook, video: Boolean): List<ToolbarLook> =
        generateSequence(start) { ToolbarAutoHide.next(it, video)?.look }.take(10).toList()

    private val full = ToolbarLook(ToolbarSize.FULL)
    private val pill = ToolbarLook(ToolbarSize.PILL)
    private val fadedPill = ToolbarLook(ToolbarSize.PILL, faded = true)
    private val line = ToolbarLook(ToolbarSize.LINE)

    @Test fun `unused toolbar shrinks, then fades`() =
        assertEquals(listOf(full, pill, fadedPill), rest(full, video = false))

    @Test fun `during a video it becomes a line`() =
        assertEquals(listOf(full, pill, line), rest(full, video = true))

    @Test fun `a resting pill reacts at once when a video starts or ends`() {
        assertEquals(ToolbarAutoHide.Step(line, 0), ToolbarAutoHide.next(fadedPill, video = true))
        assertEquals(ToolbarAutoHide.Step(fadedPill, 0), ToolbarAutoHide.next(line, video = false))
        assertNull(ToolbarAutoHide.next(line, video = true))
    }
}
