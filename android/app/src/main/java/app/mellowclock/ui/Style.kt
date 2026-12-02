package app.mellowclock.ui

import android.graphics.BlurMaskFilter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mellowclock.R

/**
 * The surface style picked in Settings > Theme: how backgrounds and cards look. The colour theme
 * ([AppTheme]) still sets the accent colours on top. The values match iOS (Style.swift).
 * [forcedDark] is the mode the style always uses, or null to follow the phone.
 */
enum class AppStyle(
    val key: String, @StringRes val label: Int, @StringRes val shortLabel: Int, @StringRes val blurb: Int,
    val forcedDark: Boolean?, val cornerRadius: Dp,
) {
    GLASS("glass", R.string.style_glass, R.string.style_glass_short, R.string.style_glass_blurb, null, 24.dp),
    AURORA("aurora", R.string.style_aurora, R.string.style_aurora_short, R.string.style_aurora_blurb, true, 24.dp),
    CLAY("clay", R.string.style_clay, R.string.style_clay_short, R.string.style_clay_blurb, false, 28.dp);

    /** The background picture, if any. Glass in dark mode is drawn from the theme instead. */
    @DrawableRes
    fun backdrop(dark: Boolean): Int? = when (this) {
        GLASS -> if (dark) null else R.drawable.bg_glass
        AURORA -> R.drawable.bg_aurora
        CLAY -> R.drawable.bg_clay
    }

    fun surfaces(dark: Boolean): StyleSurfaces = when (this) {
        GLASS -> if (dark) StyleSurfaces.glassDark else StyleSurfaces.glassLight
        AURORA -> StyleSurfaces.aurora
        CLAY -> StyleSurfaces.clay
    }

    companion object {
        val default = AURORA
        fun fromKey(key: String?): AppStyle = entries.firstOrNull { it.key == key } ?: default
    }
}

/** The colours a style puts in place of the theme's surfaces and text; null keeps the theme's. */
data class StyleSurfaces(
    /** Solid page colour, under the background picture. */
    val base: Color?,
    /** Card fill (surfaceContainerLow). */
    val card: Color?,
    /** Solid fill for dialogs and sheets (surfaceContainerHigh). */
    val sheet: Color?,
    /** Fields and icon circles (surfaceContainerHighest). */
    val inset: Color?,
    val onSurface: Color?,
    val onSurfaceVariant: Color?,
    /** Card border; null uses the theme's primary colour (Aurora's glowing edge). */
    val stroke: Color?,
) {
    companion object {
        val glassLight = StyleSurfaces(Color(0xFFF4F8FA), Color(0x9EFFFFFF), Color(0xFFF4F8FA), Color(0xBFFFFFFF),
            Color(0xFF1F3038), Color(0xFF55686F), Color(0xD9FFFFFF))
        val glassDark = StyleSurfaces(null, Color(0x14FFFFFF), null, Color(0x1FFFFFFF), null, null, Color(0x24FFFFFF))
        val aurora = StyleSurfaces(Color(0xFF0B101D), Color(0xD9141B2D), Color(0xFF141B2D), Color(0xFF1E2740),
            Color(0xFFF1F5F9), Color(0xFF94A3B8), null)
        val clay = StyleSurfaces(Color(0xFFECE8E1), Color(0xFFF5F2EC), Color(0xFFF5F2EC), Color(0xFFE6E1D8),
            Color(0xFF292D2A), Color(0xFF5E6661), Color(0x99FFFFFF))
    }
}

/** The current style and whether it is showing in dark mode. */
data class StyleState(val style: AppStyle, val dark: Boolean, val base: ColorScheme)

val LocalStyle = staticCompositionLocalOf { StyleState(AppStyle.default, false, AppTheme.default.light) }

/**
 * The theme's colours with the style's surfaces. Background and surface are transparent, so
 * every Scaffold, list item and top bar shows the style's backdrop behind it.
 */
fun ColorScheme.styled(s: StyleSurfaces): ColorScheme {
    val onSurface = s.onSurface ?: onSurface
    return copy(
        background = Color.Transparent,
        surface = Color.Transparent,
        onBackground = onSurface,
        onSurface = onSurface,
        onSurfaceVariant = s.onSurfaceVariant ?: onSurfaceVariant,
        surfaceContainerLow = s.card ?: surfaceContainerLow,
        surfaceContainer = s.sheet ?: surfaceContainer,
        surfaceContainerHigh = s.sheet ?: surfaceContainerHigh,
        surfaceContainerHighest = s.inset ?: surfaceContainerHighest,
    )
}

/** The full-screen background for the current style, tinted with the colour theme. */
@Composable
fun StyleBackdrop() {
    val (style, dark, theme) = LocalStyle.current
    val base = style.surfaces(dark).base ?: theme.surface
    Box(Modifier.fillMaxSize().background(base)) {
        val image = style.backdrop(dark)
        if (image != null) {
            Image(painterResource(image), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            // Glass at night: soft blobs of the theme's colours on its dark surface.
            Box(Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.radialGradient(listOf(theme.primary.copy(alpha = 0.30f), Color.Transparent), Offset.Zero, size.width * 1.3f))
                drawRect(Brush.radialGradient(listOf(theme.tertiary.copy(alpha = 0.22f), Color.Transparent),
                    Offset(size.width, size.height), size.width * 1.4f))
            })
        }
        // A light wash of the colour theme, so each theme shows through the picture.
        val wash = if (style == AppStyle.CLAY) 0.08f else 0.16f
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(listOf(theme.primary.copy(alpha = wash), Color.Transparent),
                Offset(size.width / 2, 0f), size.width * 1.2f))
        })
    }
}

/** A card in the current style: frosted, glowing-edged or raised clay. */
fun Modifier.mellowCard(fill: Color? = null, highlighted: Boolean = false, cornerRadius: Dp? = null): Modifier = composed {
    val (style, dark, _) = LocalStyle.current
    val colors = MaterialTheme.colorScheme
    val radius = cornerRadius ?: style.cornerRadius
    val shape = RoundedCornerShape(radius)
    val edge = style.surfaces(dark).stroke ?: colors.primary.copy(alpha = if (highlighted) 0.7f else 0.3f)
    this
        .drawBehind {
            val r = radius.toPx()
            when (style) {
                AppStyle.GLASS -> softShadow(Color.Black.copy(alpha = if (dark) 0.25f else 0.06f), 16.dp.toPx(), 0f, 6.dp.toPx(), r)
                AppStyle.AURORA -> if (highlighted) softShadow(colors.primary.copy(alpha = 0.35f), 12.dp.toPx(), 0f, 0f, r)
                AppStyle.CLAY -> {
                    softShadow(Color(0x99C2BCB0), 10.dp.toPx(), 6.dp.toPx(), 6.dp.toPx(), r)
                    softShadow(Color(0xE6FFFFFF), 10.dp.toPx(), -6.dp.toPx(), -6.dp.toPx(), r)
                }
            }
        }
        .background(fill ?: colors.surfaceContainerLow, shape)
        .border(1.dp, edge, shape)
}

/** A blurred rounded rectangle the size of the card, offset by [dx], [dy]. */
private fun DrawScope.softShadow(color: Color, blur: Float, dx: Float, dy: Float, corner: Float) {
    drawIntoCanvas { canvas ->
        val paint = Paint()
        paint.asFrameworkPaint().apply {
            this.color = color.toArgb()
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(dx, dy, size.width + dx, size.height + dy, corner, corner, paint)
    }
}
