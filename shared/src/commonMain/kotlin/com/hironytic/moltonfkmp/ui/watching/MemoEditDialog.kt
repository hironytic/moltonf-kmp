package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hironytic.moltonfkmp.ui.theme.moltonfTextFieldColors

/** Dialog to edit a memo. The edit is applied only with OK and discarded otherwise. */
@Composable
fun MemoEditDialog(
    title: String,
    initialMemo: String,
    onConfirm: (memo: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var memo by rememberSaveable { mutableStateOf(initialMemo) }
    AlertDialog(
        onDismissRequest = onDismiss,
        // A stray tap outside the dialog must not throw away what has been typed.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = memo,
                onValueChange = { memo = it },
                placeholder = { Text("自由に入力できます") },
                colors = moltonfTextFieldColors(),
                // Bounded so that a long memo scrolls inside the field, keeping the cursor in view.
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(memo) }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("キャンセル") }
        },
    )
}
