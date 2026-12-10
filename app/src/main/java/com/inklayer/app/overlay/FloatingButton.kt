package com.inklayer.app.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.inklayer.app.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The small floating bubble shown while InkLayer is idle. Touch handling (tap / drag / long-press)
 * is done on the hosting window in [OverlayManager] with raw coordinates.
 */
@Composable
fun FloatingBubble(penColor: Long) {
    Box(Modifier.padding(6.dp)) {
        Box(
            Modifier
                .size(52.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xF21B1C24))
                .border(2.dp, Color(penColor).copy(alpha = 0.9f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painterResource(R.drawable.inklayer_logo),
                contentDescription = "Open InkLayer",
                modifier = Modifier.size(38.dp)
            )
        }
    }
}
