package com.ripple.chat.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ripple.chat.theme.LocalBromeAppearance

/**
 * Tonal container behind a screen's header area (title row, search, filters, categories).
 * Follows the user's corner-radius setting.
 */
@Composable
fun BromeHeaderContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(LocalBromeAppearance.current.cornerRadius.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), content = content)
    }
}

/**
 * Separate tonal container behind a screen's body (the scrolling list / content). Fills the
 * remaining height, so call it as the last child of the screen's Column.
 */
@Composable
fun ColumnScope.BromeBodyContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(LocalBromeAppearance.current.cornerRadius.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        modifier = modifier
            .fillMaxWidth()
            .weight(1f)
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
            content = content
        )
    }
}
