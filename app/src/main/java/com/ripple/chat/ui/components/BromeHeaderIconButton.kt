package com.ripple.chat.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ripple.chat.theme.expressiveIconBounce
import com.ripple.chat.theme.pressScale
import com.ripple.chat.theme.rememberPressedCornerShape

/**
 * Expressive tonal squircle icon button used in screen headers (back, search, overflow...).
 * Rests as an expressive squircle (18dp) and morphs to a full circle while pressed.
 */
@Composable
fun BromeHeaderIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    val source = remember { MutableInteractionSource() }
    var tapCount by remember { mutableIntStateOf(0) }
    Surface(
        onClick = {
            tapCount++
            onClick()
        },
        interactionSource = source,
        shape = rememberPressedCornerShape(source, rest = 18.dp, pressed = size / 2),
        color = containerColor,
        modifier = modifier.size(size).pressScale()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier
                    .size(22.dp)
                    .expressiveIconBounce(trigger = tapCount)
            )
        }
    }
}
