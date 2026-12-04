package app.cobre.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Mantém os estados da navegação e das listas quando as barras mudam de lugar. */
internal val LocalWideMobileLayout = compositionLocalOf { false }

@Composable
internal fun MobileBrowserShell(items: List<CobreNavItem>, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val wide = maxWidth >= 510.dp && maxWidth > maxHeight
        CompositionLocalProvider(LocalWideMobileLayout provides wide) {
            Row(Modifier.fillMaxSize().then(if (wide) Modifier.navigationBarsPadding() else Modifier)) {
                if (wide) MobileSideBar(items)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    content()
                    if (!wide) CobreBottomBar(items)
                }
            }
        }
    }
}

@Composable
private fun MobileSideBar(items: List<CobreNavItem>) {
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxHeight().background(CobreColors.Carvao)) {
        Column(
            Modifier.width(65.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                .selectableGroup().padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                CobreBrandRing(22.dp)
            }
            items.forEach { item ->
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 2.dp)
                        .background(if (item.selected) CobreColors.Elevado else CobreColors.Carvao, RoundedCornerShape(9.dp))
                        .selectable(item.selected, role = Role.Tab, onClick = item.onClick)
                        .padding(horizontal = 2.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, null, tint = if (item.selected) accent else CobreColors.Pedra, modifier = Modifier.size(19.dp))
                    Text(item.label, color = if (item.selected) CobreColors.Creme else CobreColors.Pedra,
                        fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium, fontSize = 10.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.fillMaxHeight().width(1.dp).background(CobreColors.Linha))
    }
}
