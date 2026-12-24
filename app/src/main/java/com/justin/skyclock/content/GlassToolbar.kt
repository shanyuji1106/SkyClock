package com.justin.skyclock.content

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.windows.Toolbar
import com.pico.spatial.ui.design.windows.ToolbarDefaults
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.foundation.vibrant.Vibrant
import com.pico.spatial.ui.foundation.vibrant.vibrantEffect
import com.pico.spatial.ui.platform.Material
import com.pico.spatial.ui.platform.MaterialHighlight
import kotlin.math.abs

// A low-opacity neutral wash lets the native material carry the scene hue.
// Reserve the high-contrast backing for the immediate edges of the lettering.
internal class BarColors(
    val ink: Color, val backing: Color, val selection: Color,
    val center: Color, val feather: Color, val outline: Color
) {
    companion object {
        val light = BarColors(
            Color(0xFF101729), Color(0x39ABB3C9), Color(0x1D19253A),
            Color(0x46DADFF1), Color(0x24F3F6FF), Color(0x34F3F6FF)
        )
        val dark = BarColors(
            Color.White, Color(0x4C111B2D), Color(0x2EFFFFFF),
            Color(0x670E182B), Color(0x2D07101D), Color(0x5307101D)
        )
        val action = Color(0x204B90E0)
    }
}

@Composable
internal fun barColors() = if (isSystemInDarkTheme()) BarColors.dark else BarColors.light

@Composable
internal fun GlassToolbar(content: @Composable RowScope.() -> Unit) {
    // The host only attaches the controls to the window. Leave the three
    // silhouettes independent, including transparent space between them.
    Toolbar(focusable = true, contentConfiguration = ToolbarDefaults.contentConfiguration(
        enableMaterial = false, backgroundColor = Color.Transparent, cornerSize = 0.dp,
        contentPadding = PaddingValues(BarLayout.margin.dp), itemGap = 0.dp
    )) {
        Row(
            Modifier.width((BarLayout.host - 2 * BarLayout.margin).dp),
            horizontalArrangement = Arrangement.spacedBy(BarLayout.gap.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

// The compositor supplies background blur, environment tint and the internal
// shadow. A fine, discontinuous highlight follows the shoulders of each capsule.
private fun Modifier.opticalEdges(colors: BarColors) = drawWithCache {
    val radius = CornerRadius(size.height / 2f)
    // Gradually reduce transmission only at the height of the text. The
    // shoulders stay clear and there is no separate backing behind each word.
    val wash = colors.center
    val transparent = wash.copy(alpha = 0f)
    val half = wash.copy(alpha = wash.alpha * .5f)
    val tint = Brush.verticalGradient(
        0f to transparent, .14f to half, .31f to wash, .69f to wash,
        .86f to half, 1f to transparent
    )
    val line = .72.dp.toPx()
    val edge = Brush.linearGradient(
        0f to Color(0x91FFFFFF), .12f to Color(0x2AFFFFFF),
        .35f to Color(0x24121C30), .66f to Color(0x32121C30),
        .90f to Color(0x39FFFFFF), 1f to Color(0x91FFFFFF),
        start = Offset.Zero, end = Offset(size.width, size.height)
    )
    val lip = Brush.verticalGradient(
        0f to Color(0x20FFFFFF), .2f to Color.Transparent,
        .68f to Color.Transparent, .91f to Color(0x16111A34), 1f to Color(0x29FFFFFF)
    )
    val soft = 1.8.dp.toPx()
    val borderSize = Size(size.width - line, size.height - line)
    val glintSize = Size(size.width - soft, size.height - soft)
    onDrawBehind {
        drawRoundRect(tint, cornerRadius = radius)
        drawRoundRect(lip, Offset(soft/2,soft/2), glintSize, radius, style = Stroke(soft))
        drawRoundRect(edge, Offset(line/2,line/2), borderSize, radius, style = Stroke(line))
    }
}

@Composable
internal fun GlassGroup(
    active: Int = -1,
    cell: Int = 0,
    content: @Composable RowScope.() -> Unit
) {
    val colors = barColors()
    // Scope the spatial material to the parent of the controls. A separate
    // spatial surface is not ordered like a regular Canvas sibling on PICO.
    Box(
        Modifier.clip(CircleShape)
            .backgroundMaterial(style = Material.Thin, highlight = MaterialHighlight.Hidden)
            .background(colors.backing)
            .opticalEdges(colors)
            .padding(BarLayout.inset.dp)
    ) {
        if (active >= 0) Selection(active, cell, colors.selection, Modifier.matchParentSize())
        Row(verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

// Two damped springs put a short stretch into a moving selection. Neither
// spring alters a hit target, the group's measured size or the text position.
@Composable
private fun Selection(active: Int, cell: Int, body: Color, modifier: Modifier) {
    val leading = animateFloatAsState(active.toFloat(), spring(1f, 620f), label = "selection")
    val trailing = animateFloatAsState(active.toFloat(), spring(1f, 375f), label = "settling")
    Box(modifier.drawWithCache {
        val w = cell.dp.toPx()
        val h = size.height
        val light = Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color.Transparent, Color(0x06131B2D)))
        onDrawBehind {
            val front = leading.value
            val back = trailing.value
            val stretch = abs(front - back).coerceAtMost(.17f)
            val width = (w * (1 + stretch)).coerceAtMost(size.width)
            val left = (((front + back) * .5f - stretch * .5f) * w).coerceIn(0f, size.width - width)
            val dy = h * .16f * stretch
            val p = Offset(left, dy)
            val shape = Size(width, h - 2 * dy)
            val radius = CornerRadius(shape.height * .5f)
            drawRoundRect(body, p, shape, radius)
            drawRoundRect(light, p, shape, radius)
        }
    })
}

@Composable
internal fun BarLabel(title: String, style: TextStyle, modifier: Modifier = Modifier) {
    val colors = barColors()
    // Reuse the actual measured glyphs, including the headset's CJK fallback.
    // These two short falloffs stay behind the ink, outside the hit-test tree.
    var layout by remember(title, style) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = title, color = colors.ink, style = style, maxLines = 1, softWrap = false,
        onTextLayout = { layout = it },
        modifier = modifier.vibrantEffect(Vibrant.None).drawWithCache {
            val soft = Stroke(3.dp.toPx(), join = StrokeJoin.Round)
            val fine = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round)
            onDrawBehind {
                layout?.let {
                    drawText(it, color = colors.feather, drawStyle = soft)
                    drawText(it, color = colors.outline, drawStyle = fine)
                }
            }
        }
    )
}

@Composable
internal fun Choice(
    title: String, width: Int = BarLayout.command, chosen: Boolean? = null,
    primary: Boolean = false, click: () -> Unit
) {
    val target = if (chosen == null) Modifier else Modifier.semantics { selected = chosen }
    val ink = barColors().ink
    Button(
        onClick = click, modifier = target,
        size = ButtonDefaults.buttonSize(width = width.dp, height = BarLayout.hit.dp),
        shape = CircleShape, contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) BarColors.action else Color.Transparent,
            contentColor = ink
        )
    ) {
        BarLabel(title, PicoTheme.typography.titleMedium.copy(
            fontSize = 26.sp, fontWeight = if (chosen == true || primary)
                FontWeight.SemiBold else FontWeight.Medium))
    }
}
