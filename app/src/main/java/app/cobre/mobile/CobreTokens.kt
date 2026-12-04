@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package app.cobre.mobile

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Tokens da identidade Cobre, espelhando cobre_desktop/Cobre/styles/tokens.css. */
internal object CobreColors {
    val Carvao = Color(0xFF121110)
    val Grafite = Color(0xFF181614)
    val Linha = Color(0xFF2A2623)
    val Trilho = Color(0xFF3A3430)
    val Creme = Color(0xFFECE6DF)
    val Pedra = Color(0xFF8D847B)
    val Cobre = Color(0xFFC9773F)
    val Brilho = Color(0xFFE6A06A)
    val Patina = Color(0xFF6FB5A5)
    val Elevado = Color(0xFF1D1A18)
    val Rebaixado = Color(0xFF0E0D0C)
    val Apagado = Color(0xFF6B635B)
}

/** Tipografia do Desktop: Bricolage Grotesque em tudo, títulos pesados e apertados, rótulos pequenos em mono. */
// lazy: as famílias de fonte abaixo são declaradas depois neste arquivo e ainda não existiriam na inicialização.
internal val CobreTypography: androidx.compose.material3.Typography by lazy { androidx.compose.material3.Typography().let { base ->
    fun androidx.compose.ui.text.TextStyle.display() = copy(fontFamily = CobreDisplay)
    fun androidx.compose.ui.text.TextStyle.heavy() = copy(fontFamily = CobreDisplay, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em)
    base.copy(
        displayLarge = base.displayLarge.heavy(), displayMedium = base.displayMedium.heavy(), displaySmall = base.displaySmall.heavy(),
        headlineLarge = base.headlineLarge.heavy(), headlineMedium = base.headlineMedium.heavy(), headlineSmall = base.headlineSmall.heavy(),
        titleLarge = base.titleLarge.heavy(), titleMedium = base.titleMedium.display(), titleSmall = base.titleSmall.display(),
        bodyLarge = base.bodyLarge.display(), bodyMedium = base.bodyMedium.display(), bodySmall = base.bodySmall.display(),
        labelLarge = base.labelLarge.display(), labelMedium = base.labelMedium.display(),
        labelSmall = base.labelSmall.copy(fontFamily = CobreMono, fontWeight = FontWeight.Medium),
    )
} }

/** Movimento "aquecer" do Desktop: cubic-bezier(.22,.8,.24,1). */
internal val WarmEasing: Easing = CubicBezierEasing(.22f, .8f, .24f, 1f)
internal const val T_FAST = 120
internal const val T_BASE = 240
internal const val T_SLOW = 480

private fun variableFont(resId: Int, weight: Int) =
    Font(resId, weight = FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

internal val CobreDisplay: FontFamily = FontFamily(
    variableFont(R.font.bricolage_grotesque, 400),
    variableFont(R.font.bricolage_grotesque, 600),
    variableFont(R.font.bricolage_grotesque, 800),
)

internal val CobreMono: FontFamily = FontFamily(
    variableFont(R.font.jetbrains_mono, 400),
    variableFont(R.font.jetbrains_mono, 500),
)

private const val INK_DARK = 0xFF121110.toInt()
private const val INK_LIGHT = 0xFFECE6DF.toInt()

private fun channel(value: Int): Double {
    val c = value / 255.0
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

private fun luminance(argb: Int): Double =
    0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)

private fun contrast(a: Int, b: Int): Double {
    val la = luminance(a); val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** Mantém legíveis letras e controles quando a cor extraída da capa é escura. */
internal fun legiblePlayerAccent(color: Color): Color {
    val panel = CobreColors.Elevado.toArgb()
    if (contrast(color.toArgb(), panel) >= 4.5) return color
    for (step in 1..8) {
        val candidate = lerp(color, CobreColors.Creme, step / 8f)
        if (contrast(candidate.toArgb(), panel) >= 4.5) return candidate
    }
    return CobreColors.Creme
}

/** Cor do ícone sobre o destaque: carvão (regra do Desktop) salvo quando o creme lê melhor. */
internal fun onAccentInk(accentArgb: Int): Int =
    if (contrast(accentArgb, INK_DARK) >= contrast(accentArgb, INK_LIGHT)) INK_DARK else INK_LIGHT

/** Reflexo do disco de cobre: brilho radial branco no canto superior esquerdo. */
internal fun Modifier.sheen(alpha: Float = 1f): Modifier = drawWithContent {
    drawContent()
    drawRect(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = .25f * alpha), Color.Transparent),
            center = Offset(size.width * .3f, size.height * .18f),
            radius = size.maxDimension * .6f,
        )
    )
}

/** Falso quando o usuário desligou as animações do Android (escala de duração = 0). */
@Composable internal fun animationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f
    }
}
