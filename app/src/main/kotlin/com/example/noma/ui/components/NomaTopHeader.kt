package com.example.noma.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.noma.ui.theme.NomaBackground
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOutlineVariant

private val HeaderHorizontalMargin = 20.dp

@Composable
fun NomaTopHeader(
    shrinkFractionProvider: () -> Float,
    statusBarTop: Dp,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {}
) {
    val bgColor = NomaBackground
    val dividerColor = NomaOutlineVariant
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusBarTop + 56.dp)
            .drawBehind {
                val f = shrinkFractionProvider()
                val currentHeight = size.height - 8.dp.toPx() * f
                if (f > 0.01f) {
                    drawRect(
                        color = bgColor.copy(alpha = (0.85f + 0.15f * f).coerceIn(0f, 1f)),
                        size = Size(size.width, currentHeight)
                    )
                }
                if (f > 0.05f) {
                    drawLine(
                        color = dividerColor.copy(alpha = 0.35f * f),
                        start = Offset(0f, currentHeight),
                        end = Offset(size.width, currentHeight),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
            .padding(top = statusBarTop, start = HeaderHorizontalMargin, end = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = -4.dp.toPx() * shrinkFractionProvider()
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "NOMA",
                fontSize = 20.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 5.sp,
                color = NomaOnSurface,
                modifier = Modifier.graphicsLayer {
                    val s = 1f - 0.25f * shrinkFractionProvider()
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
            )
            Spacer(modifier = Modifier.weight(1f))
            trailingContent()
        }
    }
}
