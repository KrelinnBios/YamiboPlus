package org.shirakawatyu.yamibo.novel.ui.component

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.R
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import java.io.File
import java.io.IOException
import java.io.OutputStream

private const val AFDIAN_SUPPORT_URL = "https://ifdian.net/a/krelinnbios"
private const val GITHUB_REPO_URL = "https://github.com/KrelinnBios/YamiboPlus"

@Composable
fun SupportProjectDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var savingCode by remember { mutableStateOf(false) }
    var showWeChatCode by remember { mutableStateOf(false) }

    val saveCode: () -> Unit = {
        if (!savingCode) {
            savingCode = true
            scope.launch {
                try {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching { saveAppreciationCode(context.applicationContext) }.isSuccess
                    }
                    YamiboToast.show(message = if (saved) "已保存" else "图片保存失败")
                } finally {
                    savingCode = false
                }
            }
        }
    }
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) saveCode() else YamiboToast.show(message = "保存图片需要存储权限")
    }
    val onSaveCode by rememberUpdatedState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            saveCode()
        }
    }

    YamiboAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(LanguageModeUtil.displayText("支持项目"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = LanguageModeUtil.displayText("感谢使用 300 Plus，你的支持有助于项目持续维护。"),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SupportMethodRow(
                    title = LanguageModeUtil.displayText("爱发电"),
                    icon = R.drawable.ic_support_afdian,
                    onClick = { openExternalSupportUrl(context, AFDIAN_SUPPORT_URL) }
                )
                SupportMethodRow(
                    title = LanguageModeUtil.displayText("微信赞赏"),
                    icon = R.drawable.ic_support_wechat,
                    expanded = showWeChatCode,
                    onClick = { showWeChatCode = !showWeChatCode }
                )
                if (showWeChatCode) {
                    Image(
                        painter = painterResource(R.drawable.appreciation_code),
                        contentDescription = LanguageModeUtil.displayText("微信赞赏码"),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .widthIn(max = 240.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .pointerInput(Unit) { detectTapGestures(onLongPress = { onSaveCode() }) }
                            .semantics {
                                onLongClick(label = LanguageModeUtil.displayText("保存图片")) {
                                    onSaveCode()
                                    true
                                }
                            }
                    )
                    Text(
                        text = LanguageModeUtil.displayText("长按保存，用微信扫一扫识别。"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            YamiboDialogTextButton(onClick = { openExternalSupportUrl(context, GITHUB_REPO_URL) }) {
                Text(LanguageModeUtil.displayText("去 GitHub 点 Star"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageModeUtil.displayText("关闭"))
            }
        }
    )
}

@Composable
private fun SupportMethodRow(
    title: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    expanded: Boolean = false
) {
    val iconColor = MaterialTheme.colorScheme.primary
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "support_method_arrow"
    )
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(10.dp),
                color = iconColor.copy(alpha = 0.13f),
                contentColor = iconColor
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(arrowRotation)
            )
        }
    }
}

private fun openExternalSupportUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        YamiboToast.show(message = "无法打开链接")
    }
}

private fun saveAppreciationCode(context: Context) {
    val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.appreciation_code)
        ?: throw IOException("Cannot decode the appreciation code")
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        saveLegacyAppreciationCode(context, bitmap)
        return
    }

    val resolver = context.contentResolver
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "300-Plus-appreciation-code.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values) ?: throw IOException("Cannot create the gallery image")
    var saved = false
    try {
        val output = resolver.openOutputStream(uri) ?: throw IOException("Cannot open the gallery image")
        bitmap.writePng(output)
        val published = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        if (resolver.update(uri, published, null, null) != 1) {
            throw IOException("Cannot publish the gallery image")
        }
        saved = true
    } finally {
        if (!saved) runCatching { resolver.delete(uri, null, null) }
    }
}

@Suppress("DEPRECATION")
private fun saveLegacyAppreciationCode(context: Context, bitmap: Bitmap) {
    val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
    if (!pictures.isDirectory && !pictures.mkdirs()) {
        throw IOException("Cannot create the Pictures directory")
    }
    val image = File.createTempFile("300-Plus-appreciation-code-", ".png", pictures)
    try {
        bitmap.writePng(image.outputStream())
        MediaScannerConnection.scanFile(context, arrayOf(image.absolutePath), arrayOf("image/png"), null)
    } catch (error: Exception) {
        image.delete()
        throw error
    }
}

private fun Bitmap.writePng(output: OutputStream) {
    output.use {
        if (!compress(Bitmap.CompressFormat.PNG, 100, it)) {
            throw IOException("Cannot write the appreciation code")
        }
    }
}
