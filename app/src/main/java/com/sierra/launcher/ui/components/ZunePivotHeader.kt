package com.sierra.launcher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZunePivotHeader(
    currentTitle: String,
    nextTitle: String?,
    swipeOffsetFraction: Float,
    onLongPressHeader: () -> Unit,
    modifier: Modifier = Modifier,
    onTapNextTitle: (() -> Unit)? = null
) {
    val palette = ZuneTheme.palette
    val haptics = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPressHeader()
                }
            ),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = currentTitle.zuneCased(),
                style = MaterialTheme.typography.headlineLarge,
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (!palette.isMinimalOled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .width(120.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accentBrush)
                )
            }
        }

        if (!nextTitle.isNullOrBlank() && nextTitle != currentTitle && !palette.isMinimalOled) {
            Spacer(modifier = Modifier.width(20.dp))
            Text(
                text = nextTitle.zuneCased(),
                style = MaterialTheme.typography.headlineLarge,
                color = palette.dimmedPivotText,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .offset(x = (18f - swipeOffsetFraction * 24f).dp)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onTapNextTitle?.invoke() },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressHeader()
                        }
                    )
            )
        }
    }
}
