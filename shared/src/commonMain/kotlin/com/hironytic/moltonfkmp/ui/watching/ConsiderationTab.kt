package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hironytic.moltonfkmp.story.FaceIcon
import com.hironytic.moltonfkmp.story.resolveAvatarFaceIcon
import com.hironytic.moltonfkmp.ui.theme.NeutralOutlinedButton
import com.hironytic.moltonfkmp.ui.theme.Palette
import com.hironytic.moltonfkmp.workspace.DEFAULT_MEMO_SECTION_ID
import com.hironytic.moltonfkmp.workspace.MemoEntry
import com.hironytic.moltonfkmp.workspace.MemoSection
import com.hironytic.moltonfkmp.workspace.moveCharacter
import com.hironytic.moltonfkmp.workspace.moveCharacterToSection
import com.hironytic.moltonfkmp.workspace.moveMemoSection
import com.hironytic.moltonfkmp.workspace.newTableRow
import com.hironytic.moltonfkmp.workspace.removeMemoSection
import com.hironytic.moltonfkmp.workspace.toMemoEntries
import kotlin.uuid.Uuid
import moltonf_kmp.shared.generated.resources.Res
import moltonf_kmp.shared.generated.resources.ic_drag_handle
import moltonf_kmp.shared.generated.resources.ic_keyboard_arrow_down
import moltonf_kmp.shared.generated.resources.ic_keyboard_arrow_up
import moltonf_kmp.shared.generated.resources.ic_more_vert
import org.jetbrains.compose.resources.painterResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Edit target meaning the memo about the whole village (other targets are avatar IDs). */
private const val VILLAGE_MEMO_TARGET = ""

/** The dialog about a section which is currently shown. */
private sealed interface SectionDialog {
    data object Add : SectionDialog
    data class Rename(val section: MemoSection) : SectionDialog
    data class Delete(val section: MemoSection) : SectionDialog
}

private val MemoSection.displayName: String
    get() = if (id == DEFAULT_MEMO_SECTION_ID) "未分類" else name

private const val HEADER_KEY_PREFIX = "section:"
private const val CHARACTER_KEY_PREFIX = "character:"
private const val TABLE_KEY_PREFIX = "table:"

private fun keyOf(entry: MemoEntry): String = when (entry) {
    is MemoEntry.Header -> HEADER_KEY_PREFIX + entry.sectionId
    is MemoEntry.Character -> CHARACTER_KEY_PREFIX + entry.avatarId
}

/** The entry of a list item key made by [keyOf], or null for the other items of the list. */
private fun entryOf(key: Any): MemoEntry? {
    val text = key as? String ?: return null
    return when {
        text.startsWith(HEADER_KEY_PREFIX) -> MemoEntry.Header(text.removePrefix(HEADER_KEY_PREFIX))
        text.startsWith(CHARACTER_KEY_PREFIX) -> MemoEntry.Character(text.removePrefix(CHARACTER_KEY_PREFIX))
        else -> null
    }
}

/**
 * The consideration screen: a memo for each character, grouped into user-made sections, followed by
 * the free-form consideration memo and the user-made tables. Tapping a memo opens a dialog to edit
 * it. Characters are reordered, also across sections, by dragging their handles.
 */
@Composable
fun ConsiderationTab(
    state: WatchingUiState.Loaded,
    viewModel: WatchingViewModel,
    modifier: Modifier = Modifier,
) {
    // VILLAGE_MEMO_TARGET, or the avatar ID of the character; null while no dialog is shown.
    var editingTarget by rememberSaveable { mutableStateOf<String?>(null) }

    // The sections as being rearranged by a drag, saved when it stops; null while not dragging.
    var draggedSections by remember { mutableStateOf<List<MemoSection>?>(null) }
    val sections = draggedSections ?: state.memoSections
    var sectionDialog by remember { mutableStateOf<SectionDialog?>(null) }

    val listState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        val dragged = entryOf(from.key) as? MemoEntry.Character ?: return@rememberReorderableLazyListState
        val target = entryOf(to.key) ?: return@rememberReorderableLazyListState
        draggedSections = moveCharacter(draggedSections ?: state.memoSections, dragged.avatarId, target)
    }
    val onDragStopped: () -> Unit = {
        draggedSections?.let(viewModel::saveMemoSections)
        draggedSections = null
    }
    val avatars = remember(state.story) { state.story.avatarList.associateBy { it.avatarId } }
    val memoEntries = sections.toMemoEntries()

    var tableDialog by rememberTableDialog()
    // The table which has just been added, to be scrolled into view.
    var addedTableId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(addedTableId, state.considerationTables) {
        val index = state.considerationTables.indexOfFirst { it.id == addedTableId }
        // Preceded by the character memos with their title, the memo with its title, and the title of the tables.
        if (index >= 0) {
            listState.animateScrollToItem(1 + memoEntries.size + 2 + 1 + index)
            addedTableId = null
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle("キャラクター別メモ")
                NeutralOutlinedButton(
                    onClick = { sectionDialog = SectionDialog.Add },
                    compact = true,
                    text = "セクションを追加",
                )
            }
        }
        items(memoEntries, key = { keyOf(it) }) { entry ->
            // Headings are reorderable items too, so that characters can be dropped onto them.
            ReorderableItem(reorderableState, key = keyOf(entry)) { isDragging ->
                when (entry) {
                    is MemoEntry.Header -> {
                        val index = sections.indexOfFirst { it.id == entry.sectionId }
                        val section = sections[index]
                        MemoSectionHeader(
                            name = section.displayName,
                            count = section.avatarIds.size,
                            collapsed = section.collapsed,
                            onToggleCollapsed = {
                                viewModel.saveMemoSections(
                                    sections.map { if (it.id == section.id) it.copy(collapsed = !it.collapsed) else it },
                                )
                            },
                            canRename = section.id != DEFAULT_MEMO_SECTION_ID,
                            canMoveUp = index > 0,
                            canMoveDown = index < sections.lastIndex,
                            onRename = { sectionDialog = SectionDialog.Rename(section) },
                            onMoveUp = { viewModel.saveMemoSections(moveMemoSection(sections, section.id, -1)) },
                            onMoveDown = { viewModel.saveMemoSections(moveMemoSection(sections, section.id, 1)) },
                            onDelete = { sectionDialog = SectionDialog.Delete(section) },
                        )
                    }

                    is MemoEntry.Character -> {
                        val avatar = avatars[entry.avatarId] ?: return@ReorderableItem
                        CharacterMemo(
                            name = avatar.fullName,
                            faceIcon = resolveAvatarFaceIcon(state.story, avatar.avatarId),
                            memo = state.characterMemos[avatar.avatarId].orEmpty(),
                            moveTargets = sections.filterNot { avatar.avatarId in it.avatarIds },
                            onEdit = { editingTarget = avatar.avatarId },
                            onMoveToSection = { sectionId ->
                                viewModel.saveMemoSections(moveCharacterToSection(sections, avatar.avatarId, sectionId))
                            },
                            dragHandleModifier = Modifier.draggableHandle(onDragStopped = onDragStopped),
                            modifier = if (isDragging) {
                                Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
            }
        }
        item { SectionTitle("考察メモ", Modifier.padding(top = 16.dp)) }
        item {
            MemoBox(
                memo = state.memo,
                onClick = { editingTarget = VILLAGE_MEMO_TARGET },
                modifier = Modifier.heightIn(min = 96.dp),
            )
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                SectionTitle("表")
                NeutralOutlinedButton(
                    onClick = { tableDialog = TableDialog.Add },
                    compact = true,
                    text = "表を追加",
                )
            }
        }
        items(state.considerationTables, key = { TABLE_KEY_PREFIX + it.id }) { table ->
            ConsiderationTableView(
                table = table,
                story = state.story,
                avatars = avatars,
                onAddRow = { viewModel.updateConsiderationTable(table.id) { it.copy(rows = it.rows + newTableRow()) } },
                onOpenDialog = { tableDialog = it },
            )
        }
    }

    tableDialog?.let { dialog ->
        TableDialogs(
            dialog = dialog,
            state = state,
            avatars = avatars,
            onAddTable = { addedTableId = viewModel.addConsiderationTable(it) },
            onUpdateTable = viewModel::updateConsiderationTable,
            onRemoveTable = viewModel::removeConsiderationTable,
            onChangeDialog = { tableDialog = it },
        )
    }

    when (val dialog = sectionDialog) {
        null -> {}
        SectionDialog.Add -> SectionNameDialog(
            title = "セクションを追加",
            initialName = "",
            onConfirm = {
                viewModel.saveMemoSections(state.memoSections + MemoSection(id = Uuid.random().toString(), name = it))
                sectionDialog = null
            },
            onDismiss = { sectionDialog = null },
        )

        is SectionDialog.Rename -> SectionNameDialog(
            title = "セクション名を変更",
            initialName = dialog.section.name,
            onConfirm = { name ->
                viewModel.saveMemoSections(
                    state.memoSections.map { if (it.id == dialog.section.id) it.copy(name = name) else it },
                )
                sectionDialog = null
            },
            onDismiss = { sectionDialog = null },
        )

        is SectionDialog.Delete -> SectionDeleteDialog(
            name = dialog.section.name,
            onConfirm = {
                viewModel.saveMemoSections(removeMemoSection(state.memoSections, dialog.section.id))
                sectionDialog = null
            },
            onDismiss = { sectionDialog = null },
        )
    }

    editingTarget?.let { target ->
        val isVillageMemo = target == VILLAGE_MEMO_TARGET
        MemoEditDialog(
            title = if (isVillageMemo) {
                "考察メモ"
            } else {
                state.story.avatarList.firstOrNull { it.avatarId == target }?.fullName.orEmpty()
            },
            initialMemo = if (isVillageMemo) state.memo else state.characterMemos[target].orEmpty(),
            onConfirm = {
                if (isVillageMemo) viewModel.saveMemo(it) else viewModel.saveCharacterMemo(target, it)
                editingTarget = null
            },
            onDismiss = { editingTarget = null },
        )
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.inverseSurface,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier,
    )
}

@Composable
private fun MemoSectionHeader(
    name: String,
    count: Int,
    collapsed: Boolean,
    onToggleCollapsed: () -> Unit,
    canRename: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Tapping the name or the arrow collapses or expands the section.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = if (collapsed) "開く" else "折りたたむ", onClick = onToggleCollapsed),
            ) {
                Icon(
                    painter = painterResource(
                        if (collapsed) Res.drawable.ic_keyboard_arrow_down else Res.drawable.ic_keyboard_arrow_up,
                    ),
                    contentDescription = if (collapsed) "折りたたみ中" else "展開中",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$name（$count）",
                    color = MaterialTheme.colorScheme.inverseSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            // The default section cannot be renamed or deleted, so it has a menu only if it can be moved.
            if (canRename || canMoveUp || canMoveDown) {
                OverflowMenu(contentDescription = "${name}の操作") { close ->
                    fun item(label: String, action: () -> Unit): @Composable () -> Unit = {
                        DropdownMenuItem(text = { Text(label) }, onClick = { close(); action() })
                    }
                    if (canRename) item("名前を変更", onRename)()
                    if (canMoveUp) item("上へ移動", onMoveUp)()
                    if (canMoveDown) item("下へ移動", onMoveDown)()
                    if (canRename) item("削除", onDelete)()
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun CharacterMemo(
    name: String,
    faceIcon: FaceIcon?,
    memo: String,
    moveTargets: List<MemoSection>,
    onEdit: () -> Unit,
    onMoveToSection: (sectionId: String) -> Unit,
    dragHandleModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = dragHandleModifier.size(40.dp)) {
                Icon(
                    painter = painterResource(Res.drawable.ic_drag_handle),
                    contentDescription = "ドラッグして並び替え",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            FaceIconImage(icon = faceIcon, contentDescription = null, modifier = Modifier.size(32.dp))
            Text(name, color = MaterialTheme.colorScheme.inverseSurface, modifier = Modifier.weight(1f))
            if (moveTargets.isNotEmpty()) {
                OverflowMenu(contentDescription = "${name}を移動") { close ->
                    moveTargets.forEach { section ->
                        DropdownMenuItem(
                            text = { Text("「${section.displayName}」へ移動") },
                            onClick = {
                                close()
                                onMoveToSection(section.id)
                            },
                        )
                    }
                }
            }
        }
        MemoBox(memo = memo, onClick = onEdit)
    }
}

/** A "more" button which opens a menu; [content] calls `close` to dismiss it. */
@Composable
internal fun OverflowMenu(contentDescription: String, content: @Composable (close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(Res.drawable.ic_more_vert),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            content { expanded = false }
        }
    }
}

/** A read-only display of a memo that is tapped to edit it. */
@Composable
private fun MemoBox(memo: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = memo.ifEmpty { "タップして入力" },
        color = if (memo.isEmpty()) MaterialTheme.colorScheme.onSurface else Palette.White,
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClickLabel = "編集", onClick = onClick)
            .padding(12.dp),
    )
}
