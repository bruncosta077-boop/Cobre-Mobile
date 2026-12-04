package app.cobre.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Componentes com o visual do Cobre Desktop (styles/app.css), adaptados ao toque.

/** O símbolo do Cobre: anel aberto à direita, na cor de destaque, com três barras dentro. */
@Composable internal fun CobreBrandRing(size: Dp = 24.dp) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension * .125f
        val r = this.size.minDimension / 2f - stroke / 2f
        drawArc(accent, startAngle = 45f, sweepAngle = 270f, useCenter = false,
            topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2), style = Stroke(stroke, cap = StrokeCap.Round))
        val bar = this.size.minDimension * .09f
        listOf(-1 to .26f, 0 to .42f, 1 to .3f).forEach { (i, h) ->
            val x = center.x + i * bar * 2f
            val half = this.size.minDimension * h / 2f
            drawLine(CobreColors.Creme, Offset(x, center.y - half), Offset(x, center.y + half), bar, StrokeCap.Round)
        }
    }
}

/** Título de página: Bricolage 800, 30 sp, apertado. */
@Composable internal fun CobrePageTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = CobreColors.Creme, fontFamily = CobreDisplay, fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp, lineHeight = 33.sp, letterSpacing = (-0.032).em, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Rótulo de grupo: mono maiúscula, apagado, espaçado. */
@Composable internal fun CobreSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.padding(start = 4.dp, bottom = 8.dp), color = CobreColors.Apagado,
        fontFamily = CobreMono, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = .14.em)
}

/** Pílula de filtro com contagem em mono. */
@Composable internal fun CobrePill(label: String, count: Int?, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(99.dp)
    Row(
        Modifier.minimumInteractiveComponentSize().heightIn(min = 36.dp).clip(shape)
            .background(if (selected) CobreColors.Creme.copy(alpha = .07f) else Color.Transparent)
            .border(1.dp, if (selected) CobreColors.Trilho else CobreColors.Linha, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else CobreColors.Pedra, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (selected) CobreColors.Creme else CobreColors.Pedra, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
        if (count != null) {
            Spacer(Modifier.width(6.dp))
            Text(count.toString(), color = if (selected) CobreColors.Brilho else CobreColors.Apagado, fontFamily = CobreMono,
                fontWeight = FontWeight.Medium, fontSize = 10.5.sp, maxLines = 1)
        }
    }
}

/** Fileira horizontal de pílulas que rola quando não cabe. */
@Composable internal fun CobrePillRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

/** Abas sublinhadas em cobre, com um texto opcional em mono à direita. */
@Composable internal fun CobreTabs(
    items: List<String>, selected: Int, trailing: String?, modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null, compact: Boolean = false, onSelect: (Int) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxWidth().padding(horizontal = if (compact) 11.dp else 18.dp)) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(CobreColors.Linha))
        Row(verticalAlignment = Alignment.Bottom) {
            items.forEachIndexed { index, item ->
                val on = index == selected
                Column(
                    Modifier.padding(end = if (compact) 13.dp else 20.dp).width(IntrinsicSize.Max).heightIn(min = 48.dp).selectable(selected = on, role = Role.Tab) { onSelect(index) },
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(item, color = if (on) CobreColors.Creme else CobreColors.Pedra, fontSize = if (compact) 13.sp else 14.5.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.padding(bottom = 10.dp))
                    Box(Modifier.height(2.dp).fillMaxWidth().background(if (on) accent else Color.Transparent, RoundedCornerShape(2.dp)))
                }
            }
            Spacer(Modifier.weight(1f))
            if (trailing != null) Text(trailing, color = CobreColors.Apagado, fontFamily = CobreMono, fontWeight = FontWeight.Medium,
                fontSize = 10.5.sp, modifier = Modifier.padding(bottom = 12.dp))
            trailingAction?.invoke()
        }
    }
}

/** Cartão elevado das Preferências do Desktop. */
@Composable internal fun CobreCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(CobreColors.Elevado).border(1.dp, CobreColors.Linha, shape)
        .padding(horizontal = 14.dp, vertical = 6.dp), content = content)
}

/** Divisor fino entre linhas. */
@Composable internal fun CobreDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(CobreColors.Linha.copy(alpha = .6f)))
}

/** Linha de ação: ícone em quadro, título, descrição e seta. A linha inteira é o botão. */
@Composable internal fun CobreActionRow(icon: ImageVector, title: String, summary: String?, accentIcon: Boolean = false, onClick: () -> Unit) {
    val compact = LocalWideMobileLayout.current
    val iconShape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (compact) 48.dp else 56.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = if (compact) 5.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (compact) 29.dp else 34.dp).clip(iconShape).background(CobreColors.Rebaixado).border(1.dp, CobreColors.Linha, iconShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (accentIcon) MaterialTheme.colorScheme.primary else CobreColors.Pedra, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = CobreColors.Creme, fontSize = if (compact) 14.sp else 15.sp, lineHeight = if (compact) 18.sp else 24.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!summary.isNullOrBlank()) Text(summary, color = CobreColors.Pedra, fontSize = if (compact) 11.5.sp else 12.5.sp, lineHeight = if (compact) 15.sp else 17.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
        }
        Icon(Icons.Default.KeyboardArrowRight, null, tint = CobreColors.Apagado, modifier = Modifier.size(18.dp))
    }
}

/** Linha com título, descrição e interruptor no estilo do Desktop. */
@Composable internal fun CobreSwitchRow(title: String, summary: String?, checked: Boolean, enabled: Boolean = true, onChecked: (Boolean) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, role = Role.Switch) { onChecked(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = CobreColors.Creme, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (!summary.isNullOrBlank()) Text(summary, color = CobreColors.Pedra, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(
            checked = checked, onCheckedChange = onChecked, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent, checkedThumbColor = Color(onAccentInk(accent.toArgb())), checkedBorderColor = accent,
                uncheckedTrackColor = CobreColors.Trilho, uncheckedThumbColor = CobreColors.Creme, uncheckedBorderColor = CobreColors.Trilho,
            ),
        )
    }
}

/** Escolha entre poucas opções, em pílula. */
@Composable internal fun CobreSegmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(99.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(CobreColors.Rebaixado).border(1.dp, CobreColors.Linha, shape).padding(3.dp)) {
        options.forEachIndexed { index, option ->
            val on = index == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                    .background(if (on) CobreColors.Elevado else Color.Transparent)
                    .then(if (on) Modifier.border(1.dp, CobreColors.Trilho, shape) else Modifier)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(option, color = if (on) CobreColors.Creme else CobreColors.Pedra, fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** Botão principal: pílula na cor de destaque. */
@Composable internal fun CobrePrimaryButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(99.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(onAccentInk(accent.toArgb())),
            disabledContainerColor = CobreColors.Trilho, disabledContentColor = CobreColors.Pedra),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Botão secundário: pílula com contorno trilho. */
@Composable internal fun CobreSecondaryButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(99.dp),
        border = BorderStroke(1.dp, CobreColors.Trilho),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CobreColors.Creme, disabledContentColor = CobreColors.Apagado),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** As barras do símbolo do Cobre, animadas, no lugar do número da faixa que está tocando. */
@Composable internal fun NowPlayingBars(color: Color, modifier: Modifier = Modifier) {
    val animate = animationsEnabled()
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "barras")
    val heights = listOf(.45f to 1f, .8f to .4f, 1f to .55f).mapIndexed { i, (from, to) ->
        if (!animate) androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(from) }
        else transition.animateFloat(
            from, to,
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(550 + i * 120, easing = WarmEasing),
                androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "barra$i",
        )
    }
    Canvas(modifier.size(16.dp, 12.dp)) {
        val bar = 2.5.dp.toPx()
        val gap = (this.size.width - bar * 3) / 2
        heights.forEachIndexed { i, state ->
            val h = this.size.height * state.value
            drawRect(color, Offset(i * (bar + gap), this.size.height - h), Size(bar, h))
        }
    }
}

/** Item da navegação inferior. */
internal data class CobreNavItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

/** Navegação inferior: item ativo em creme, ícone no destaque e um traço de cobre no topo. */
@Composable internal fun CobreBottomBar(items: List<CobreNavItem>) {
    val accent = MaterialTheme.colorScheme.primary
    // navigationBarsPadding: com edge-to-edge (Android 15+) a barra do sistema ficaria por cima dos itens.
    Column(Modifier.fillMaxWidth().background(CobreColors.Carvao).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(CobreColors.Linha))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            items.forEach { item ->
                // weight(1f): cada item recebe uma fatia igual. Com fillMaxWidth sem peso, o primeiro ocupava
                // a largura toda e os outros ficavam com largura zero (texto quebrando letra a letra).
                // O traço de cobre fica fora do recorte do item, colado à linha superior da barra.
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    Box(
                        Modifier.padding(top = 4.dp, bottom = 4.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
                            .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(item.icon, null, tint = if (item.selected) accent else CobreColors.Pedra, modifier = Modifier.size(22.dp))
                        Text(item.label, color = if (item.selected) CobreColors.Creme else CobreColors.Pedra, fontSize = 11.5.sp,
                            fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    if (item.selected) Box(Modifier.width(24.dp).height(3.dp)
                        .background(accent, RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)))
                }
            }
        }
    }
}
