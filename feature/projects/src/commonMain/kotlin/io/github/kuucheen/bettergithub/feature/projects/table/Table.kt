package io.github.kuucheen.bettergithub.feature.projects.table

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.board.ItemIcon
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.SortKey
import io.github.kuucheen.bettergithub.feature.projects.shared.AddItemRow
import io.github.kuucheen.bettergithub.feature.projects.shared.FieldValueView
import io.github.kuucheen.bettergithub.feature.projects.shared.GroupHeader
import io.github.kuucheen.bettergithub.feature.projects.shared.Sums
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.ViewContent
import io.github.kuucheen.bettergithub.feature.projects.view.groupableTypes
import kotlinx.datetime.number

/** Everything that can be done in a table. Null where the user may not change the project. */
internal class TableActions(
    val onOpen: (ProjectItem) -> Unit,
    val onEdit: ((ProjectItem, ProjectField) -> Unit)?,
    val onSort: (SortKey?) -> Unit,
    val onGroup: (ProjectField) -> Unit,
    val onHide: (ProjectField) -> Unit,
    val onAdd: ((ItemGroup) -> Unit)?,
)

private val TitleWidth = 196.dp
private val RowHeight = 56.dp

/** A height that has room for the same lines when the user chose a larger font. */
@Composable
private fun Dp.forText(): Dp = this * LocalDensity.current.fontScale.coerceAtLeast(1f)

private val ProjectField.columnWidth: Dp
    get() = when (type) {
        FieldType.NUMBER -> 96.dp
        FieldType.DATE, FieldType.CREATED, FieldType.UPDATED, FieldType.CLOSED -> 124.dp
        FieldType.LABELS, FieldType.PARENT_ISSUE, FieldType.TEXT -> 200.dp
        else -> 152.dp
    }

/** Rows with the title staying in place while the other fields scroll sideways together. */
@Composable
internal fun Table(content: ViewContent, viewId: String, sort: List<SortKey>, actions: TableActions, modifier: Modifier = Modifier) {
    val scroll = rememberSaveable(viewId, saver = ScrollState.Saver) { ScrollState(0) }
    var collapsed by rememberSaveable(viewId) { mutableStateOf(emptyList<String>()) }
    val fields = content.visibleFields.filter { it.type != FieldType.TITLE }
    LazyColumn(modifier.fillMaxSize()) {
        stickyHeader(key = "header") { HeaderRow(fields, scroll, sort, actions) }
        content.groups.forEach { group ->
            val isCollapsed = group.key in collapsed
            if (content.groupField != null) {
                item(key = "group-${group.key}") {
                    GroupHeader(group, content.sumFields, isCollapsed) {
                        collapsed = if (isCollapsed) collapsed - group.key else collapsed + group.key
                    }
                }
            } else if (content.sumFields.isNotEmpty()) {
                item(key = "sums") { Sums(group, content.sumFields, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            }
            if (!isCollapsed) {
                items(group.items, key = { it.id }) { ItemRow(it, fields, scroll, actions) }
                actions.onAdd?.let { add -> item(key = "add-${group.key}") { AddItemRow { add(group) } } }
            }
        }
    }
}

@Composable
private fun HeaderRow(fields: List<ProjectField>, scroll: ScrollState, sort: List<SortKey>, actions: TableActions) {
    val colors = PrimerTheme.colors
    Column(Modifier.background(colors.background.muted)) {
        Row(Modifier.height(44.dp.forText())) {
            HeaderCell("Title", null, Modifier.width(TitleWidth))
            VerticalLine()
            Row(Modifier.weight(1f).horizontalScroll(scroll)) {
                fields.forEach { field ->
                    val key = sort.firstOrNull { it.fieldId == field.id }
                    val menu = buildList {
                        add(MenuItem(
                            "Sort ascending", Octicons.SortAsc16, selected = key?.descending == false,
                        ) { actions.onSort(SortKey(field.id)) })
                        add(MenuItem(
                            "Sort descending", Octicons.SortDesc16, selected = key?.descending == true,
                        ) { actions.onSort(SortKey(field.id, true)) })
                        if (key != null) add(MenuItem("Clear sorting", Octicons.X16) { actions.onSort(null) })
                        if (field.type in groupableTypes) {
                            add(MenuItem("Group by values", Octicons.Rows16, startsGroup = true) { actions.onGroup(field) })
                        }
                        add(MenuItem(
                            "Hide field", Octicons.EyeClosed16, startsGroup = field.type !in groupableTypes,
                        ) { actions.onHide(field) })
                    }
                    ActionMenu(menu) { open ->
                        HeaderCell(field.name, key, Modifier.width(field.columnWidth).clickable(onClickLabel = "Options", onClick = open))
                    }
                    VerticalLine()
                }
            }
        }
        Divider(color = colors.border.default)
    }
}

@Composable
private fun HeaderCell(title: String, sort: SortKey?, modifier: Modifier) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(modifier.fillMaxHeight().padding(horizontal = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f, fill = false),
            style = PrimerTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (sort != null) {
            Octicon(
                if (sort.descending) Octicons.SortDesc16 else Octicons.SortAsc16,
                if (sort.descending) "Descending" else "Ascending",
                tint = muted,
                size = 14.dp,
            )
        }
    }
}

@Composable
private fun ItemRow(item: ProjectItem, fields: List<ProjectField>, scroll: ScrollState, actions: TableActions) {
    val colors = PrimerTheme.colors
    Column {
        Row(Modifier.height(RowHeight.forText())) {
            Row(
                Modifier.width(TitleWidth).fillMaxHeight().clickable { actions.onOpen(item) }.padding(horizontal = 12.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                ItemIcon(item)
                Text(titleWithNumber(item), style = PrimerTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            VerticalLine()
            Row(Modifier.weight(1f).horizontalScroll(scroll)) {
                fields.forEach { field ->
                    Cell(item, field, actions.onEdit?.takeIf { item.canEdit(field) })
                    VerticalLine()
                }
            }
        }
        Divider(color = colors.border.muted)
    }
}

@Composable
private fun titleWithNumber(item: ProjectItem) = buildAnnotatedString {
    append(item.title)
    item.number?.let { number -> withStyle(SpanStyle(color = PrimerTheme.colors.foreground.muted)) { append(" #$number") } }
}

@Composable
private fun Cell(item: ProjectItem, field: ProjectField, onEdit: ((ProjectItem, ProjectField) -> Unit)?) {
    val value = item.valueOf(field)
    val click = if (onEdit == null) {
        Modifier.clickable(enabled = false) { }
    } else {
        Modifier.clickable(onClickLabel = "Edit ${field.name}") { onEdit(item, field) }
    }
    Box(Modifier.width(field.columnWidth).fillMaxHeight().then(click).padding(horizontal = 12.dp), Alignment.CenterStart) {
        if (value != null) FieldValueView(field, value)
    }
}

@Composable
private fun VerticalLine() = Box(Modifier.width(1.dp).fillMaxHeight().background(PrimerTheme.colors.border.muted))
