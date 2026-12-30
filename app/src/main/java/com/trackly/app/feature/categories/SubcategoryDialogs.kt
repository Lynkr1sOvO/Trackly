package com.trackly.app.feature.categories

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.trackly.app.R
import kotlinx.coroutines.delay

/**
 * 新建或重命名子分类。名称不能为空，也不能和同一分类下的其他子分类重名。
 *
 * @param existingNames 同一分类下其他子分类的名称（重命名时不含它自己）
 * @param onDelete 不为空时显示“删除”按钮（编辑已有子分类时）
 */
@Composable
fun SubcategoryNameDialog(
    title: String,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initial: String = "",
    onDelete: (() -> Unit)? = null,
) {
    // 光标放在已有文字的末尾，改名时直接接着删改
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length)))
    }
    val name = field.text.trim()
    val duplicate = name.isNotEmpty() && existingNames.any { it.equals(name, ignoreCase = true) }
    val canConfirm = name.isNotEmpty() && !duplicate
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // 对话框窗口挂载需要一帧，稍等再请求焦点弹出键盘
        delay(120)
        try {
            focusRequester.requestFocus()
        } catch (_: IllegalStateException) {
            // 对话框已关闭，忽略
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { if (it.text.length <= CategoryEditorViewModel.MAX_NAME_LENGTH) field = it },
                placeholder = { Text(stringResource(R.string.subcategory_name_hint)) },
                singleLine = true,
                isError = duplicate,
                supportingText = if (duplicate) {
                    { Text(stringResource(R.string.subcategory_error_duplicate)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(name) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = canConfirm) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
