package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hironytic.moltonfkmp.story.Avatar
import com.hironytic.moltonfkmp.story.Story
import com.hironytic.moltonfkmp.story.initial
import com.hironytic.moltonfkmp.story.resolveAvatarFaceIcon
import com.hironytic.moltonfkmp.ui.theme.Palette
import com.hironytic.moltonfkmp.workspace.ConsiderationTable
import com.hironytic.moltonfkmp.workspace.TableColumn
import com.hironytic.moltonfkmp.workspace.cellCandidates

private val NAME_COLUMN_WIDTH = 96.dp
private val CHARACTER_COLUMN_WIDTH = 44.dp
private val REMARKS_COLUMN_WIDTH = 200.dp
private val MIN_ROW_HEIGHT = 44.dp

internal val ConsiderationTable.displayTitle: String
    get() = title.ifEmpty { "無題の表" }

/** The heading of the column: the one entered by the user or the initial of the character. */
internal fun TableColumn.displayLabel(avatar: Avatar?): String = label ?: avatar?.initial.orEmpty()

/**
 * A table with its title and menu. The item names stay in place while the other columns scroll
 * horizontally. Every editable part requests its dialog with [onOpenDialog] when tapped.
 */
@Composable
internal fun ConsiderationTableView(
    table: ConsiderationTable,
    story: Story,
    avatars: Map<String, Avatar>,
    onAddRow: () -> Unit,
    onOpenDialog: (TableDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Shared by all the rows so that they scroll together.
    val scrollState = rememberScrollState()

    @Composable
    fun TableRowLayout(nameCell: @Composable () -> Unit, cells: @Composable RowScope.() -> Unit) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            nameCell()
            Row(modifier = Modifier.weight(1f, fill = false).horizontalScroll(scrollState), content = cells)
        }
    }

    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = "タイトルを変更") { onOpenDialog(TableDialog.EditTitle(table.id)) },
            ) {
                Text(
                    text = table.displayTitle,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            OverflowMenu(contentDescription = "${table.displayTitle}の操作") { close ->
                @Composable
                fun Item(label: String, action: () -> Unit) {
                    DropdownMenuItem(text = { Text(label) }, onClick = { close(); action() })
                }
                Item("行を追加", onAddRow)
                Item("行の並び替え・削除") { onOpenDialog(TableDialog.ArrangeRows(table.id)) }
                Item("列の並び替え") { onOpenDialog(TableDialog.ArrangeColumns(table.id)) }
                Item("表を削除") { onOpenDialog(TableDialog.DeleteTable(table.id)) }
            }
        }

        Column(modifier = Modifier.border(0.5.dp, MaterialTheme.colorScheme.outline)) {
            TableRowLayout(nameCell = { TableCell(NAME_COLUMN_WIDTH, isHeading = true) {} }) {
                table.columns.forEach { column ->
                    TableCell(
                        width = CHARACTER_COLUMN_WIDTH,
                        isHeading = true,
                        onClick = { onOpenDialog(TableDialog.EditColumnLabel(table.id, column.avatarId)) },
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            FaceIconImage(
                                icon = resolveAvatarFaceIcon(story, column.avatarId),
                                contentDescription = avatars[column.avatarId]?.fullName,
                                modifier = Modifier.size(28.dp),
                            )
                            CellText(column.displayLabel(avatars[column.avatarId]), TextAlign.Center, isHeading = true)
                        }
                    }
                }
                TableCell(REMARKS_COLUMN_WIDTH, isHeading = true) {
                    CellText("備考", TextAlign.Center, isHeading = true)
                }
            }
            table.rows.forEach { row ->
                TableRowLayout(
                    nameCell = {
                        TableCell(
                            width = NAME_COLUMN_WIDTH,
                            isHeading = true,
                            contentAlignment = Alignment.CenterStart,
                            onClick = { onOpenDialog(TableDialog.EditRowName(table.id, row.id)) },
                        ) { CellText(row.name, TextAlign.Start, isHeading = true) }
                    },
                ) {
                    table.columns.forEach { column ->
                        val content = row.cells[column.avatarId].orEmpty()
                        TableCell(
                            width = CHARACTER_COLUMN_WIDTH,
                            onClick = {
                                // Without anything else to choose from, go straight to typing.
                                val hasCandidates = table.cellCandidates(row.id).any { it != content }
                                onOpenDialog(
                                    if (hasCandidates) {
                                        TableDialog.ChooseCell(table.id, row.id, column.avatarId)
                                    } else {
                                        TableDialog.EditCell(table.id, row.id, column.avatarId)
                                    },
                                )
                            },
                        ) { CellText(content, TextAlign.Center) }
                    }
                    TableCell(
                        width = REMARKS_COLUMN_WIDTH,
                        contentAlignment = Alignment.CenterStart,
                        onClick = { onOpenDialog(TableDialog.EditRemarks(table.id, row.id)) },
                    ) { CellText(row.remarks, TextAlign.Start) }
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    width: Dp,
    isHeading: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        contentAlignment = contentAlignment,
        content = content,
        modifier = Modifier
            .width(width)
            .heightIn(min = MIN_ROW_HEIGHT)
            .fillMaxHeight()
            .then(if (isHeading) Modifier.background(MaterialTheme.colorScheme.surfaceContainer) else Modifier)
            // Adjoining cells make a line of double this width.
            .border(0.5.dp, MaterialTheme.colorScheme.outline)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "編集", onClick = onClick) else Modifier)
            .padding(4.dp),
    )
}

@Composable
private fun CellText(text: String, textAlign: TextAlign, isHeading: Boolean = false) {
    Text(
        text = text,
        color = if (isHeading) MaterialTheme.colorScheme.inverseSurface else Palette.White,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = textAlign,
    )
}
