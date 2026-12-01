package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalDownloadXColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom cyber-botanical 7-blade stylized leaf icon drawn smoothly via cached geometry.
 */
@Composable
fun BotanicalLeafGlyph(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    primaryColor: Color = LocalDownloadXColors.current.botanicalEmerald,
    secondaryColor: Color = LocalDownloadXColors.current.cyanAccent,
    filled: Boolean = true
) {
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.66f
        val maxLen = this.size.minDimension * 0.56f

        // 7 radiating botanical leaflets (-72, -48, -24, 0, +24, +48, +72 deg from vertical)
        val anglesAndLengths = listOf(
            -76f to 0.44f,
            -50f to 0.72f,
            -24f to 0.90f,
            0f to 1.00f,
            24f to 0.90f,
            50f to 0.72f,
            76f to 0.44f
        )

        val brush = Brush.linearGradient(
            colors = listOf(primaryColor, secondaryColor),
            start = Offset(0f, 0f),
            end = Offset(this.size.width, this.size.height)
        )

        val leafPath = Path()
        anglesAndLengths.forEach { (deg, scale) ->
            val rad = Math.toRadians((deg - 90.0))
            val len = maxLen * scale
            val tipX = cx + (len * cos(rad)).toFloat()
            val tipY = cy + (len * sin(rad)).toFloat()
            val perpRad = rad + Math.PI / 2.0
            val halfW = (len * 0.14f)
            val midX = cx + (len * 0.52f * cos(rad)).toFloat()
            val midY = cy + (len * 0.52f * sin(rad)).toFloat()

            val ctrl1X = midX + (halfW * cos(perpRad)).toFloat()
            val ctrl1Y = midY + (halfW * sin(perpRad)).toFloat()
            val ctrl2X = midX - (halfW * cos(perpRad)).toFloat()
            val ctrl2Y = midY - (halfW * sin(perpRad)).toFloat()

            leafPath.moveTo(cx, cy)
            leafPath.quadraticTo(ctrl1X, ctrl1Y, tipX, tipY)
            leafPath.quadraticTo(ctrl2X, ctrl2Y, cx, cy)
            leafPath.close()
        }

        if (filled) {
            drawPath(path = leafPath, brush = brush)
        } else {
            drawPath(
                path = leafPath,
                brush = brush,
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Stem
        drawLine(
            brush = brush,
            start = Offset(cx, cy),
            end = Offset(cx, this.size.height * 0.94f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Fluid spring-animated neon cyber-botanical button for primary actions.
 */
@Composable
fun BotanicalGlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showLeafGlyph: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
) {
    val colors = LocalDownloadXColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "button_spring_scale"
    )

    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    colors.botanicalEmerald.copy(alpha = 0.7f),
                    colors.cyanAccent.copy(alpha = 0.7f)
                )
            )
        ),
        shadowElevation = 10.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            colors.botanicalGlow.copy(alpha = 0.28f),
                            colors.blueAccent.copy(alpha = 0.36f),
                            colors.cyanAccent.copy(alpha = 0.24f)
                        )
                    )
                )
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(8.dp))
                } else if (showLeafGlyph) {
                    BotanicalLeafGlyph(size = 18.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
            }
        }
    }
}

/**
 * Reusable spring-scale modifier for fluid 120fps card & icon touch feedback.
 */
@Composable
fun Modifier.fluidPressScale(enabled: Boolean = true): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "fluid_press"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
