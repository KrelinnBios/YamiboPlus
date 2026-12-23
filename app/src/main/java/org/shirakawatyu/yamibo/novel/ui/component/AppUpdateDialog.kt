package org.shirakawatyu.yamibo.novel.ui.component

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.shirakawatyu.yamibo.novel.util.AppDownloadProgress
import org.shirakawatyu.yamibo.novel.util.AppErrorLog
import org.shirakawatyu.yamibo.novel.util.AppInstallOutcome
import org.shirakawatyu.yamibo.novel.util.AppUpdateInfo
import org.shirakawatyu.yamibo.novel.util.AppUpdateManager

private enum class UpdateDownloadState {
    READY,
    DOWNLOADING,
    OPENING_INSTALLER,
    PERMISSION_REQUIRED,
    INSTALL_FAILED,
    INSTALLER_OPENED,
    FAILED
}

internal data class AppUpdateActions(
    val download: suspend (Context, AppUpdateInfo, (AppDownloadProgress) -> Unit) -> Result<Unit> = AppUpdateManager::downloadUpdate,
    val openInstaller: suspend (Context, AppUpdateInfo, (Intent) -> Unit) -> Result<AppInstallOutcome> = AppUpdateManager::launchDownloadedInstaller,
    val permissionIntent: (Context) -> Intent = AppUpdateManager::installPermissionIntent
)

@Composable
fun AppUpdateDialog(info: AppUpdateInfo, onDismiss: () -> Unit) {
    AppUpdateDialog(info, onDismiss, AppUpdateActions())
}

@Composable
internal fun AppUpdateDialog(
    info: AppUpdateInfo,
    onDismiss: () -> Unit,
    actions: AppUpdateActions
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(info.versionName) { mutableStateOf(UpdateDownloadState.READY) }
    var installIncomplete by remember(info.versionName) { mutableStateOf(false) }
    var downloadProgress by remember(info.versionName) { mutableStateOf<AppDownloadProgress?>(null) }
    val busy = state == UpdateDownloadState.DOWNLOADING || state == UpdateDownloadState.OPENING_INSTALLER || state == UpdateDownloadState.INSTALLER_OPENED
    fun dismissAndCleanUp() {
        AppUpdateManager.discardDownloadedApk(context, info)
        onDismiss()
    }
    val installerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        AppUpdateManager.discardDownloadedApk(context, info)
        if (result.resultCode == Activity.RESULT_OK) {
            onDismiss()
        } else {
            installIncomplete = true
            state = UpdateDownloadState.INSTALL_FAILED
        }
    }
    suspend fun reopenInstaller() {
        state = UpdateDownloadState.OPENING_INSTALLER
        installIncomplete = false
        actions.openInstaller(context, info) { installerLauncher.launch(it) }.fold(
            onSuccess = { outcome ->
                if (state == UpdateDownloadState.OPENING_INSTALLER) state = when (outcome) {
                    AppInstallOutcome.INSTALLER_OPENED -> UpdateDownloadState.INSTALLER_OPENED
                    AppInstallOutcome.PERMISSION_REQUIRED -> UpdateDownloadState.PERMISSION_REQUIRED
                }
            },
            onFailure = { error ->
                AppUpdateManager.discardDownloadedApk(context, info)
                AppErrorLog.record("更新安装失败：${error.message ?: error.javaClass.simpleName}")
                state = UpdateDownloadState.INSTALL_FAILED
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Whether or not Settings returns RESULT_OK, recheck the actual installation permission.
        scope.launch { reopenInstaller() }
    }
    fun requestInstallPermission() {
        runCatching { permissionLauncher.launch(actions.permissionIntent(context)) }.onFailure {
            AppUpdateManager.discardDownloadedApk(context, info)
            state = UpdateDownloadState.INSTALL_FAILED
            AppErrorLog.record("更新授权失败：${it.message ?: it.javaClass.simpleName}")
        }
    }
    fun downloadAndInstall() {
        scope.launch {
            state = UpdateDownloadState.DOWNLOADING
            installIncomplete = false
            downloadProgress = null
            actions.download(context, info) { downloadProgress = it }.fold(
                onSuccess = { reopenInstaller() },
                onFailure = { error ->
                    AppErrorLog.record("更新下载失败：${error.message ?: error.javaClass.simpleName}")
                    state = UpdateDownloadState.FAILED
                }
            )
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!busy) dismissAndCleanUp()
        },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text("发现新版本 ${info.versionName}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (state) {
                    UpdateDownloadState.DOWNLOADING -> {
                        val p = downloadProgress
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (p == null) {
                                    "正在准备下载…"
                                } else {
                                    val src = if (p.sourceCount > 1) {
                                        "${p.sourceLabel}（第 ${p.sourceIndex}/${p.sourceCount} 个源）"
                                    } else {
                                        p.sourceLabel
                                    }
                                    "正在下载并校验 APK\n来源：$src"
                                }
                            )
                            Spacer(Modifier.height(12.dp))
                            if (p != null && p.totalBytes > 0L) {
                                val frac = (p.downloadedBytes.toFloat() / p.totalBytes)
                                    .coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = String.format(
                                        "%.1f / %.1f MB（%d%%）",
                                        p.downloadedBytes / 1048576.0,
                                        p.totalBytes / 1048576.0,
                                        (frac * 100).toInt()
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }

                    UpdateDownloadState.OPENING_INSTALLER -> {
                        UpdateNotice("正在打开安装器…")
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    UpdateDownloadState.PERMISSION_REQUIRED -> {
                        UpdateNotice("请授予安装权限。")
                    }

                    UpdateDownloadState.INSTALL_FAILED -> {
                        UpdateNotice(
                            if (installIncomplete) "安装未完成，请到 GitHub 下载。" else "安装失败，请到 GitHub 下载。",
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    UpdateDownloadState.INSTALLER_OPENED -> {
                        UpdateNotice("等待系统安装完成。")
                    }

                    UpdateDownloadState.FAILED -> {
                        UpdateNotice("下载失败，请到 GitHub 下载。", color = MaterialTheme.colorScheme.error)
                    }

                    UpdateDownloadState.READY -> {
                        Text(
                            text = info.releaseNotes.ifBlank { "新版本已经发布。" },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            BoxWithConstraints(Modifier.widthIn(max = 340.dp).fillMaxWidth()) {
                // Preserve one action row at narrow widths and larger font scales.
                val labelSize = minOf(
                    MaterialTheme.typography.labelLarge.fontSize.value,
                    with(LocalDensity.current) { ((maxWidth - 20.dp) / 15f).toSp().value }
                ).sp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state != UpdateDownloadState.INSTALL_FAILED) TextButton(
                        modifier = Modifier.weight(4.4f),
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        onClick = {
                            AppUpdateManager.openReleasesPage(context)
                            dismissAndCleanUp()
                        }
                    ) {
                        Text("手动下载", fontSize = labelSize, maxLines = 1, softWrap = false)
                    }
                    TextButton(
                        modifier = Modifier.weight(3f),
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        onClick = ::dismissAndCleanUp
                    ) {
                        Text("稍后", fontSize = labelSize, maxLines = 1, softWrap = false)
                    }
                    Button(
                        modifier = Modifier.weight(7.6f),
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        onClick = {
                            when (state) {
                                UpdateDownloadState.PERMISSION_REQUIRED -> requestInstallPermission()
                                UpdateDownloadState.INSTALL_FAILED -> {
                                    AppUpdateManager.openReleasesPage(context)
                                    dismissAndCleanUp()
                                }
                                UpdateDownloadState.FAILED, UpdateDownloadState.READY -> downloadAndInstall()
                                else -> Unit
                            }
                        }
                    ) {
                        Text(
                            text = when (state) {
                                UpdateDownloadState.DOWNLOADING -> "下载中"
                            UpdateDownloadState.OPENING_INSTALLER -> "打开安装器"
                            UpdateDownloadState.PERMISSION_REQUIRED -> "授权安装"
                            UpdateDownloadState.INSTALL_FAILED -> "手动下载"
                                UpdateDownloadState.INSTALLER_OPENED -> "等待安装"
                                UpdateDownloadState.FAILED -> "重试自动更新"
                                UpdateDownloadState.READY -> "下载并安装"
                            },
                            fontSize = labelSize, maxLines = 1, softWrap = false
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun UpdateNotice(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val style = LocalTextStyle.current
        val measurer = rememberTextMeasurer()
        val available = with(LocalDensity.current) { maxWidth.toPx().toInt().coerceAtLeast(1) }
        val constraints = Constraints(maxWidth = available)
        var fitted = style
        for (attempt in 0 until 20) {
            val layout = measurer.measure(AnnotatedString(text), style = fitted, maxLines = 1,
                softWrap = false, constraints = constraints)
            if (layout.getLineRight(0) <= available && !layout.didOverflowHeight) break
            fitted = fitted.copy(fontSize = fitted.fontSize * 0.95f)
        }
        Text(text, modifier = Modifier.fillMaxWidth(), style = fitted,
            color = color, maxLines = 1, softWrap = false)
    }
}

@Composable
fun AppUpdateFailureDialog(
    reason: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(reason) { AppErrorLog.record("检查更新失败：$reason") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text("自动检查更新失败") },
        text = {
            UpdateNotice("检查失败，请到 GitHub 查看。", color = MaterialTheme.colorScheme.error)
        },
        confirmButton = {
            Button(
                onClick = {
                    AppUpdateManager.openReleasesPage(context)
                    onDismiss()
                }
            ) {
                Text("打开下载页")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
