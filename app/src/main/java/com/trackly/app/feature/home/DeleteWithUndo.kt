package com.trackly.app.feature.home

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.trackly.app.R
import com.trackly.app.core.database.entity.TransactionEntity
import com.trackly.app.navigation.LocalSnackbarHostState
import kotlinx.coroutines.launch

/**
 * 删除一条记录，并在底部提示里提供“撤销”。
 *
 * @param delete 删除并返回被删的记录；已经不在了就返回 null
 */
@Composable
fun rememberDeleteWithUndo(
    delete: suspend (Long) -> TransactionEntity?,
    restore: (TransactionEntity) -> Unit,
): (Long) -> Unit {
    val snackbarHostState = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    val message = stringResource(R.string.record_deleted)
    val undo = stringResource(R.string.action_undo)
    return remember(snackbarHostState, scope, message, undo, delete, restore) {
        { id ->
            scope.launch {
                val deleted = delete(id) ?: return@launch
                // 只保留最近一次删除的撤销机会：新提示直接替换旧提示，不排队等它消失
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = undo,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) restore(deleted)
            }
        }
    }
}
