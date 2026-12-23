package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import org.shirakawatyu.yamibo.novel.util.localizedUiText

@Composable
internal fun DailySignReminderDialog(onLater: () -> Unit, onGoSign: () -> Unit) {
    YamiboAlertDialog(
        onDismissRequest = onLater,
        title = { Text(localizedUiText("签到提醒")) },
        text = { Text(localizedUiText("今天还没有打卡。")) },
        dismissButton = {
            TextButton(onClick = onLater) { Text(localizedUiText("稍后")) }
        },
        confirmButton = {
            Button(onClick = onGoSign) { Text(localizedUiText("去打卡")) }
        }
    )
}
