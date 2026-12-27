package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hironytic.moltonfkmp.story.Avatar
import com.hironytic.moltonfkmp.story.initial
import com.hironytic.moltonfkmp.story.resolveAvatarFaceIcon
import com.hironytic.moltonfkmp.ui.theme.MoltonfFilterChip
import com.hironytic.moltonfkmp.ui.theme.NeutralOutlinedButton
import com.hironytic.moltonfkmp.ui.theme.moltonfTextFieldColors
import com.hironytic.moltonfkmp.workspace.ConsiderationTable
import com.hironytic.moltonfkmp.workspace.TableRow
import com.hironytic.moltonfkmp.workspace.cellCandidates
import com.hironytic.moltonfkmp.workspace.updateRow
import com.hironytic.moltonfkmp.workspace.withCell
import com.hironytic.moltonfkmp.workspace.withColumnLabel
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moltonf_kmp.shared.generated.resources.Res
import moltonf_kmp.shared.generated.resources.ic_drag_handle
import org.jetbrains.compose.resources.painterResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** The dialog about the consideration tables which is currently shown. */
@Serializable
internal sealed interface TableDialog {
    @Serializable
    data object Add : TableDialog

    /** A dialog about an existing table. */
    @Serializable
    sealed interface OnTable : TableDialog {
        val tableId: String
    }

    @Serializable
    data class EditTitle(override val tableId: String) : OnTable

    @Serializable
    data class DeleteTable(override val tableId: String) : OnTable

    @Serializable
    data class EditColumnLabel(override val tableId: String, val avatarId: String) : OnTable

    @Serializable
    data class ArrangeColumns(override val tableId: String) : OnTable

    @Serializable
    data class ArrangeRows(override val tableId: String) : OnTable

    @Serializable
    data class EditRowName(override val tableId: String, val rowId: String) : OnTable

    @Serializable
    data class EditRemarks(override val tableId: String, val rowId: String) : OnTable

    /** Choosing the content of a character cell from the ones already used in the table. */
    @Serializable
    data class ChooseCell(override val tableId: String, val rowId: String, val avatarId: String) : OnTable

    /** Typing the content of a character cell. */
    @Serializable
    data class EditCell(override val tableId: String, val rowId: String, val avatarId: String) : OnTable
}

private val tableDialogSaver = Saver<TableDialog?, String>(
    save = { Json.encodeToString(it) },
    restore = { Json.decodeFromString<TableDialog?>(it) },
)

/** The state of the shown dialog, or null while there is none; survives recreation of the screen. */
@Composable
internal fun rememberTableDialog(): MutableState<TableDialog?> =
    rememberSaveable(stateSaver = tableDialogSaver) { mutableStateOf(null) }

private val TableRow.displayName: String
    get() = name.ifEmpty { "（項目名なし）" }

/** Shows [dialog]; [onChangeDialog] is called to close it (with null) or to move to another one. */
@Composable
internal fun TableDialogs(
    dialog: TableDialog,
    state: WatchingUiState.Loaded,
    avatars: Map<String, Avatar>,
    onAddTable: (title: String) -> Unit,
    onUpdateTable: (tableId: String, update: (ConsiderationTable) -> ConsiderationTable) -> Unit,
    onRemoveTable: (tableId: String) -> Unit,
    onChangeDialog: (TableDialog?) -> Unit,
) {
    val close = { onChangeDialog(null) }
    if (dialog !is TableDialog.OnTable) {
        LineEditDialog(
            title = "表を追加",
            label = "表のタイトル",
            initialText = "",
            onConfirm = {
                onAddTable(it)
                close()
            },
            onDismiss = close,
        )
        return
    }

    val table = state.considerationTables.firstOrNull { it.id == dialog.tableId } ?: return

    fun updateAndClose(update: (ConsiderationTable) -> ConsiderationTable) {
        onUpdateTable(table.id, update)
        close()
    }

    fun row(rowId: String) = table.rows.firstOrNull { it.id == rowId }
    fun cellTitle(row: TableRow, avatarId: String) =
        listOf(row.name, avatars[avatarId]?.fullName.orEmpty()).filter { it.isNotEmpty() }.joinToString(" - ")

    when (dialog) {
        is TableDialog.EditTitle -> LineEditDialog(
            title = "表のタイトルを変更",
            label = "表のタイトル",
            initialText = table.title,
            onConfirm = { title -> updateAndClose { it.copy(title = title) } },
            onDismiss = close,
        )

        is TableDialog.DeleteTable -> DeleteConfirmDialog(
            title = "表を削除",
            message = "「${table.displayTitle}」を削除しますか？入力した内容はすべて失われます。",
            onConfirm = {
                onRemoveTable(table.id)
                close()
            },
            onDismiss = close,
        )

        is TableDialog.EditColumnLabel -> {
            val column = table.columns.firstOrNull { it.avatarId == dialog.avatarId } ?: return
            val avatar = avatars[dialog.avatarId]
            LineEditDialog(
                title = avatar?.fullName.orEmpty(),
                label = "列の見出し",
                supportingText = "空にすると「${avatar?.initial.orEmpty()}」に戻ります",
                initialText = column.displayLabel(avatar),
                onConfirm = { text ->
                    // The default is not stored, so that the column keeps following it.
                    val label = if (text == avatar?.initial) "" else text
                    updateAndClose { it.withColumnLabel(dialog.avatarId, label) }
                },
                onDismiss = close,
            )
        }

        is TableDialog.ArrangeColumns -> ArrangeDialog(
            title = "列の並び替え",
            items = table.columns,
            keyOf = { it.avatarId },
            onArrange = { columns -> onUpdateTable(table.id) { it.copy(columns = columns) } },
            onDismiss = close,
        ) { column ->
            val avatar = avatars[column.avatarId]
            FaceIconImage(
                icon = resolveAvatarFaceIcon(state.story, column.avatarId),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
            ArrangedItemText("${column.displayLabel(avatar)}（${avatar?.fullName.orEmpty()}）")
        }

        is TableDialog.ArrangeRows -> {
            var deletingRowId by rememberSaveable { mutableStateOf<String?>(null) }
            ArrangeDialog(
                title = "行の並び替え・削除",
                items = table.rows,
                keyOf = { it.id },
                onArrange = { rows -> onUpdateTable(table.id) { it.copy(rows = rows) } },
                onDismiss = close,
            ) { row ->
                ArrangedItemText(row.displayName)
                TextButton(
                    onClick = { deletingRowId = row.id },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("削除") }
            }
            deletingRowId?.let(::row)?.let { row ->
                DeleteConfirmDialog(
                    title = "行を削除",
                    message = "「${row.displayName}」の行を削除しますか？入力した内容は失われます。",
                    onConfirm = {
                        onUpdateTable(table.id) { t -> t.copy(rows = t.rows.filterNot { it.id == row.id }) }
                        deletingRowId = null
                    },
                    onDismiss = { deletingRowId = null },
                )
            }
        }

        is TableDialog.EditRowName -> LineEditDialog(
            title = "項目名",
            initialText = row(dialog.rowId)?.name.orEmpty(),
            onConfirm = { name -> updateAndClose { t -> t.updateRow(dialog.rowId) { it.copy(name = name) } } },
            onDismiss = close,
        )

        is TableDialog.EditRemarks -> {
            val row = row(dialog.rowId) ?: return
            MemoEditDialog(
                title = listOf(row.name, "備考").filter { it.isNotEmpty() }.joinToString(" - "),
                initialMemo = row.remarks,
                onConfirm = { text -> updateAndClose { t -> t.updateRow(row.id) { it.copy(remarks = text) } } },
                onDismiss = close,
            )
        }

        is TableDialog.ChooseCell -> {
            val row = row(dialog.rowId) ?: return
            CellChooserDialog(
                title = cellTitle(row, dialog.avatarId),
                candidates = table.cellCandidates(row.id),
                current = row.cells[dialog.avatarId].orEmpty(),
                onChoose = { text -> updateAndClose { it.withCell(row.id, dialog.avatarId, text) } },
                onEdit = { onChangeDialog(TableDialog.EditCell(table.id, row.id, dialog.avatarId)) },
                onDismiss = close,
            )
        }

        is TableDialog.EditCell -> {
            val row = row(dialog.rowId) ?: return
            LineEditDialog(
                title = cellTitle(row, dialog.avatarId),
                initialText = row.cells[dialog.avatarId].orEmpty(),
                onConfirm = { text -> updateAndClose { it.withCell(row.id, dialog.avatarId, text) } },
                onDismiss = close,
            )
        }
    }
}

/** Dialog to edit a short text, which may be empty. The edit is applied only with OK. */
@Composable
private fun LineEditDialog(
    title: String,
    initialText: String,
    onConfirm: (text: String) -> Unit,
    onDismiss: () -> Unit,
    label: String? = null,
    supportingText: String? = null,
) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length)))
    }
    val confirm = { onConfirm(value.text.trim()) }
    val focusRequester = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        // A stray tap outside the dialog must not throw away what has been typed.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = label?.let { { Text(it) } },
                supportingText = supportingText?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                colors = moltonfTextFieldColors(),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = confirm) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("キャンセル") }
        },
    )
}

/** Dialog to fill a cell by just tapping one of [candidates], or to go on to typing with [onEdit]. */
@Composable
private fun CellChooserDialog(
    title: String,
    candidates: List<String>,
    current: String,
    onChoose: (text: String) -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                candidates.forEach { candidate ->
                    MoltonfFilterChip(
                        selected = candidate == current,
                        onClick = { onChoose(candidate) },
                        label = candidate,
                    )
                }
                if (current.isNotEmpty()) {
                    NeutralOutlinedButton(onClick = { onChoose("") }, compact = true, text = "空にする")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onEdit) { Text("直接入力") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("キャンセル") }
        },
    )
}

/** Dialog to reorder [items] by dragging their handles. The new order is applied on each drop. */
@Composable
private fun <T> ArrangeDialog(
    title: String,
    items: List<T>,
    keyOf: (T) -> String,
    onArrange: (List<T>) -> Unit,
    onDismiss: () -> Unit,
    itemContent: @Composable RowScope.(T) -> Unit,
) {
    // The items as being rearranged by a drag; null while not dragging.
    var draggedItems by remember { mutableStateOf<List<T>?>(null) }
    val listState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        draggedItems = (draggedItems ?: items).toMutableList().apply { add(to.index, removeAt(from.index)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                items(draggedItems ?: items, key = keyOf) { item ->
                    ReorderableItem(reorderableState, key = keyOf(item)) { isDragging ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .then(
                                    if (isDragging) {
                                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .draggableHandle(
                                        onDragStopped = {
                                            draggedItems?.let(onArrange)
                                            draggedItems = null
                                        },
                                    )
                                    .size(40.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_drag_handle),
                                    contentDescription = "ドラッグして並び替え",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            itemContent(item)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("閉じる") }
        },
    )
}

@Composable
private fun RowScope.ArrangedItemText(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.inverseSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
}
