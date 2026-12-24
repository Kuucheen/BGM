package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput

/** The outline of a file. */
@Composable
fun SymbolsSheet(symbols: List<CodeSymbol>, onSelect: (CodeSymbol) -> Unit, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val visible = remember(symbols, filter) { symbols.filter { it.name.contains(filter.trim(), ignoreCase = true) } }
    BottomSheet(onDismiss, "Symbols", scrollable = false) {
        SearchInput(filter, { filter = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), placeholder = "Filter symbols")
        LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
            items(visible) { symbol ->
                SymbolRow(symbol, depth = if (filter.isEmpty()) symbol.depth else 0) {
                    onDismiss()
                    onSelect(symbol)
                }
            }
            if (visible.isEmpty()) {
                item { Text("Nothing matches", Modifier.padding(24.dp), color = PrimerTheme.colors.foreground.muted) }
            }
        }
    }
}

@Composable
private fun SymbolRow(symbol: CodeSymbol, depth: Int, onClick: () -> Unit) {
    ActionListItem(
        onClick = onClick,
        leading = { SymbolIcon(symbol.kind, Modifier.padding(start = 16.dp * depth.coerceAtMost(6))) },
        trailing = {
            Text("${symbol.line}", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
        },
    ) {
        Text(
            symbol.name,
            style = if (symbol.kind == SymbolKind.Heading) PrimerTheme.typography.bodyMedium else PrimerTheme.typography.codeInline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SymbolIcon(kind: SymbolKind, modifier: Modifier) {
    val display = PrimerTheme.colors.display
    val (letter, foreground, background) = when (kind) {
        SymbolKind.Type -> Triple("T", display.orangeFg, display.orangeBg)
        SymbolKind.Function -> Triple("F", display.purpleFg, display.purpleBg)
        SymbolKind.Value -> Triple("V", display.blueFg, display.blueBg)
        SymbolKind.Heading -> Triple("H", display.grayFg, display.grayBg)
    }
    Box(modifier.size(20.dp).background(background, RoundedCornerShape(4.dp)), Alignment.Center) {
        Text(letter, style = PrimerTheme.typography.caption, color = foreground, fontWeight = FontWeight.SemiBold)
    }
}
