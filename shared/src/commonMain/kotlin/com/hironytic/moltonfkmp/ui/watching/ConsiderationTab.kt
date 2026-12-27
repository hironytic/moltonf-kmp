package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hironytic.moltonfkmp.story.resolveAvatarFaceIcon
import com.hironytic.moltonfkmp.ui.theme.Palette

/** Edit target meaning the memo about the whole village (other targets are avatar IDs). */
private const val VILLAGE_MEMO_TARGET = ""

/**
 * The consideration screen: the free-form consideration memo, followed by a memo for each character.
 * Tapping a memo opens a dialog to edit it.
 */
@Composable
fun ConsiderationTab(
    state: WatchingUiState.Loaded,
    viewModel: WatchingViewModel,
    modifier: Modifier = Modifier,
) {
    // VILLAGE_MEMO_TARGET, or the avatar ID of the character; null while no dialog is shown.
    var editingTarget by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionTitle("考察メモ") }
        item {
            MemoBox(
                memo = state.memo,
                onClick = { editingTarget = VILLAGE_MEMO_TARGET },
                modifier = Modifier.heightIn(min = 96.dp),
            )
        }
        item { SectionTitle("キャラクター別メモ", Modifier.padding(top = 8.dp)) }
        items(state.story.avatarList, key = { it.avatarId }) { avatar ->
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    FaceIconImage(
                        icon = resolveAvatarFaceIcon(state.story, avatar.avatarId),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(avatar.fullName, color = MaterialTheme.colorScheme.inverseSurface)
                }
                MemoBox(
                    memo = state.characterMemos[avatar.avatarId].orEmpty(),
                    onClick = { editingTarget = avatar.avatarId },
                )
            }
        }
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
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.inverseSurface,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier,
    )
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
