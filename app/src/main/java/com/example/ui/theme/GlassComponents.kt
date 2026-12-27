package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .drawBehind {
                // Soft emerald ambient studio glow from top-right & bottom-left
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MintPrimary.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.maxDimension * 0.55f,
                    ),
                    radius = size.maxDimension * 0.55f,
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            MintSecondary.copy(alpha = 0.06f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.88f),
                        radius = size.maxDimension * 0.48f,
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.15f, size.height * 0.88f),
                )
            },
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    elevated: Boolean = false,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = Brush.verticalGradient(
        colors = if (elevated) {
            listOf(Color.White.copy(alpha = 0.085f), Color.White.copy(alpha = 0.035f))
        } else {
            listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.025f))
        },
    )
    val borderColor = if (accentBorder) MintPrimary.copy(alpha = 0.35f) else GlassBorder

    val baseMod = modifier
        .clip(shape)
        .background(ObsidianSecondary.copy(alpha = 0.72f))
        .background(fillBrush)
        .border(width = 1.dp, color = borderColor, shape = shape)
        .let { m ->
            if (onClick != null) {
                m.clickable(role = Role.Button, onClick = onClick)
            } else {
                m
            }
        }
        .padding(contentPadding)

    Box(modifier = baseMod, content = content)
}

@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = MintPrimary,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun StudioSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun VuMeterBar(
    level: Float,
    peak: Float,
    modifier: Modifier = Modifier,
    vertical: Boolean = true,
) {
    val clampedLevel = level.coerceIn(0f, 1f)
    val clampedPeak = peak.coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = Color.White.copy(alpha = 0.08f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        if (vertical) {
            val activeH = size.height * clampedLevel
            if (activeH > 1f) {
                val barBrush = Brush.verticalGradient(
                    colors = listOf(
                        if (clampedLevel > 0.88f) ErrorCoral else if (clampedLevel > 0.72f) WarningAmber else MintPrimary,
                        MintSecondary,
                        MintPrimary.copy(alpha = 0.65f),
                    ),
                    startY = size.height - activeH,
                    endY = size.height,
                )
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(0f, size.height - activeH),
                    size = Size(size.width, activeH),
                    cornerRadius = CornerRadius(4f, 4f),
                )
            }
            if (clampedPeak > 0.02f) {
                val peakY = (size.height * (1f - clampedPeak)).coerceIn(0f, size.height - 3f)
                drawRect(
                    color = if (clampedPeak > 0.92f) ErrorCoral else MintPrimary,
                    topLeft = Offset(0f, peakY),
                    size = Size(size.width, 3f),
                )
            }
        } else {
            val activeW = size.width * clampedLevel
            if (activeW > 1f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            MintSecondary,
                            if (clampedLevel > 0.88f) ErrorCoral else if (clampedLevel > 0.72f) WarningAmber else MintPrimary,
                        ),
                    ),
                    topLeft = Offset.Zero,
                    size = Size(activeW, size.height),
                    cornerRadius = CornerRadius(4f, 4f),
                )
            }
        }
    }
}

@Composable
fun RotaryKnob(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueText: String = "${(value * 100).toInt()}%",
    accent: Color = MintPrimary,
) {
    var current by remember(value) { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(52.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = (-dragAmount.y + dragAmount.x) / 220f
                        current = (current + delta).coerceIn(0f, 1f)
                        onValueChange(current)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 4.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                // Track arc (270 degrees from 135)
                drawArc(
                    color = Color.White.copy(alpha = 0.12f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = accent,
                    startAngle = 135f,
                    sweepAngle = 270f * current,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                // Inner cap
                val radius = size.minDimension * 0.34f
                drawCircle(
                    color = ObsidianElevated,
                    radius = radius,
                    center = center,
                )
                drawCircle(
                    color = GlassBorder,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                val angleRad = ((135f + 270f * current) * PI / 180.0).toFloat()
                val pointerEnd = Offset(
                    center.x + cos(angleRad) * (radius * 0.78f),
                    center.y + sin(angleRad) * (radius * 0.78f),
                )
                drawLine(
                    color = accent,
                    start = center,
                    end = pointerEnd,
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
