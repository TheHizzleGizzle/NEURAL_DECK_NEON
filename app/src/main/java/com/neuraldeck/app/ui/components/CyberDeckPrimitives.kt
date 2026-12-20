package com.neuraldeck.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neuraldeck.app.ui.theme.LocalDeckColors

fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        if (clean.length == 6) {
            Color(android.graphics.Color.parseColor("#$clean"))
        } else {
            fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

/**
 * Draws the subtle technical drafting grid & dot intersections behind the workstation.
 */
fun Modifier.cyberGridBackdrop(
    enabled: Boolean,
    gridLineColor: Color,
    gridDotColor: Color
): Modifier = this.drawBehind {
    if (!enabled) return@drawBehind
    val spacing = 24.dp.toPx()
    var x = 0f
    while (x < size.width) {
        drawLine(
            color = gridLineColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 1f
        )
        x += spacing
    }
    var y = 0f
    while (y < size.height) {
        drawLine(
            color = gridLineColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
        y += spacing
    }
    var gx = 0f
    while (gx < size.width) {
        var gy = 0f
        while (gy < size.height) {
            drawRect(
                color = gridDotColor,
                topLeft = Offset(gx - 1f, gy - 1f),
                size = Size(2f, 2f)
            )
            gy += spacing
        }
        gx += spacing
    }
}

/**
 * Hard pixel drop-shadow matching `.px-cartridge` (3dp x 3dp offset).
 */
fun Modifier.pixelShadow(
    color: Color,
    offsetX: Dp = 3.dp,
    offsetY: Dp = 3.dp
): Modifier = this.drawBehind {
    drawRect(
        color = color,
        topLeft = Offset(offsetX.toPx(), offsetY.toPx()),
        size = size
    )
}

/**
 * Stepped 90-degree neon pixel circuit connector for nested Idea Cards.
 */
@Composable
fun PixelBranchConnector(
    depth: Int,
    accentHex: String,
    modifier: Modifier = Modifier
) {
    if (depth <= 0) return
    val colors = LocalDeckColors.current
    val clampedDepth = depth.coerceAtMost(5)
    val stepWidth = 16.dp
    val totalWidth = stepWidth * clampedDepth
    val accent = parseHexColor(accentHex, colors.cyan)

    Canvas(
        modifier = modifier
            .width(totalWidth)
            .fillMaxHeight()
    ) {
        val stepPx = stepWidth.toPx()
        val stroke = 2.dp.toPx()
        // Faint vertical guide rails for ancestor depths
        for (i in 0 until clampedDepth - 1) {
            val railX = (i * stepPx) + (stepPx * 0.45f)
            drawLine(
                color = colors.border.copy(alpha = 0.65f),
                start = Offset(railX, 0f),
                end = Offset(railX, size.height),
                strokeWidth = stroke
            )
        }
        // Active L-shaped stepped connector for current depth
        val activeX = ((clampedDepth - 1) * stepPx) + (stepPx * 0.45f)
        val midY = 22.dp.toPx().coerceAtMost(size.height * 0.5f)
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = Offset(activeX, 0f),
            end = Offset(activeX, midY),
            strokeWidth = stroke
        )
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = Offset(activeX, midY),
            end = Offset(size.width, midY),
            strokeWidth = stroke
        )
        // Pixel terminal node dot
        val dotSize = 5.dp.toPx()
        drawRect(
            color = accent,
            topLeft = Offset(activeX - dotSize / 2f, midY - dotSize / 2f),
            size = Size(dotSize, dotSize)
        )
    }
}

enum class CyberButtonVariant {
    CYAN,
    MAGENTA,
    GREEN,
    CRIMSON,
    ACTIVE_CHIP,
    IDLE_CHIP,
    GHOST
}

/**
 * Sharp-cornered cyber-deck button that preserves >= 48.dp minimum touch targets
 * while rendering crisp pixel-bordered visuals.
 */
@Composable
fun CyberButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CyberButtonVariant = CyberButtonVariant.IDLE_CHIP,
    enabled: Boolean = true,
    testTag: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalDeckColors.current
    val (bg, borderColor, contentColor) = when (variant) {
        CyberButtonVariant.CYAN -> Triple(colors.cyanBtnBg, colors.cyanBtnBorder, colors.cyanBtnText)
        CyberButtonVariant.MAGENTA -> Triple(colors.magentaBg, colors.magenta, colors.magenta)
        CyberButtonVariant.GREEN -> Triple(colors.greenBg, colors.green, colors.green)
        CyberButtonVariant.CRIMSON -> Triple(colors.crimsonBg, colors.crimson, colors.crimson)
        CyberButtonVariant.ACTIVE_CHIP -> Triple(colors.chipActiveBg, colors.cyan, colors.cyan)
        CyberButtonVariant.IDLE_CHIP -> Triple(colors.chipIdleBg, colors.border, colors.text)
        CyberButtonVariant.GHOST -> Triple(Color.Transparent, Color.Transparent, colors.textMuted)
    }

    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier

    Box(
        modifier = modifier
            .then(tagMod)
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .background(bg)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.5.dp, borderColor)
                } else Modifier
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun CyberTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    testTag: String? = null
) {
    val colors = LocalDeckColors.current
    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Box(
        modifier = modifier
            .then(tagMod)
            .fillMaxWidth()
            .background(colors.inputBg)
            .border(1.5.dp, colors.borderStrong)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            textStyle = textStyle.copy(color = colors.text),
            cursorBrush = SolidColor(colors.cyan),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = colors.textFaint
                    )
                }
                innerTextField()
            }
        )
    }
}
