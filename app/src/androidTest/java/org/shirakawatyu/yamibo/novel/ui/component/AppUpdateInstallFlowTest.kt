package org.shirakawatyu.yamibo.novel.ui.component

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import org.shirakawatyu.yamibo.novel.util.AppInstallOutcome
import org.shirakawatyu.yamibo.novel.util.AppUpdateInfo
import org.shirakawatyu.yamibo.novel.util.AppUpdateManager
import java.io.File

class AppUpdateInstallFlowTest {
    @get:Rule val compose = createComposeRule()
    private val info = AppUpdateInfo("1.0.99", 99, "测试更新说明", "", "")

    private fun assertSingleLineNotice(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        assertEquals(1, layouts.single().lineCount)
        val layout = layouts.single()
        assertFalse("Overflow width=${layout.didOverflowWidth} height=${layout.didOverflowHeight} size=${layout.size} constraints=${layout.layoutInput.constraints} font=${layout.layoutInput.style.fontSize} paragraph=${layout.multiParagraph.width}x${layout.multiParagraph.height}", layout.hasVisualOverflow)
        assertTrue(layout.getLineRight(0) <= layout.size.width)
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        Thread.sleep(1000)
        val i = InstrumentationRegistry.getInstrumentation()
        File(i.targetContext.filesDir, name).outputStream().use {
            assertTrue(i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun downloadedApkLaunchesInstallerAndWaitsForResult() {
        var downloads = 0
        var opens = 0
        compose.setContent {
            _300文学Theme {
                AppUpdateDialog(info, {}, AppUpdateActions(
                    download = { _, _, _ -> downloads++; Result.success(Unit) },
                    openInstaller = { _, _, _ -> opens++; Result.success(AppInstallOutcome.INSTALLER_OPENED) }
                ))
            }
        }
        compose.onNodeWithText("下载并安装").performClick()
        compose.waitUntil(5000) { opens == 1 }
        compose.onNodeWithText("等待安装").assertIsDisplayed().assertIsNotEnabled()
        screenshot("update-installer-requested.png")
        assertEquals(1, downloads)
    }

    @Test fun downloadedApkShowsPermissionRequiredInsteadOfFalseSuccess() {
        compose.setContent {
            _300文学Theme {
                AppUpdateDialog(info, {}, AppUpdateActions(
                    download = { _, _, _ -> Result.success(Unit) },
                    openInstaller = { _, _, _ -> Result.success(AppInstallOutcome.PERMISSION_REQUIRED) }
                ))
            }
        }
        compose.onNodeWithText("下载并安装").performClick()
        compose.onNodeWithText("授权安装").assertIsDisplayed()
        assertSingleLineNotice("请授予安装权限。")
        screenshot("update-permission-needed.png")
    }

    @Test fun installFailureOffersManualDownloadOnlyAndClearsApk() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val updateDir = File(context.externalCacheDir ?: context.cacheDir, "update")
        updateDir.mkdirs()
        val apk = File(updateDir, "300-Plus-1.0.99.apk")
        apk.writeText("fixture APK")
        try {
            compose.setContent {
                _300文学Theme {
                    AppUpdateDialog(info, {}, AppUpdateActions(
                        download = { _, _, _ -> Result.success(Unit) },
                        openInstaller = { ctx, version, _ ->
                            AppUpdateManager.discardDownloadedApk(ctx, version)
                            Result.failure(IllegalStateException("系统安装失败"))
                        }
                    ))
                }
            }
            compose.onNodeWithText("下载并安装").performClick()
            compose.onNodeWithText("手动下载").assertIsDisplayed().assertIsEnabled()
            assertSingleLineNotice("安装失败，请到 GitHub 下载。")
            assertFalse(apk.exists())
            screenshot("update-install-failed.png")
        } finally {
            apk.delete()
        }
    }

    @Test fun cancelledInstallResultCleansDownload() = verifyInstallerResult(Activity.RESULT_CANCELED)
    @Test fun successfulInstallResultCleansDownload() = verifyInstallerResult(Activity.RESULT_OK)

    private fun verifyInstallerResult(resultCode: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val updateDir = File(context.externalCacheDir ?: context.cacheDir, "update")
        updateDir.mkdirs()
        val apk = File(updateDir, "300-Plus-1.0.99.apk")
        var resultRequest = -1
        var dismissed = false
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                input: I, options: ActivityOptionsCompat?) {
                resultRequest = requestCode
            }
        }
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        apk.writeText("test download")
        try {
            compose.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    _300文学Theme {
                        AppUpdateDialog(info, { dismissed = true }, AppUpdateActions(
                            download = { _, _, _ -> Result.success(Unit) },
                            openInstaller = { _, _, launch ->
                                launch(Intent("test.installer"))
                                Result.success(AppInstallOutcome.INSTALLER_OPENED)
                            }
                        ))
                    }
                }
            }
            compose.onNodeWithText("下载并安装").performClick()
            compose.onNodeWithText("等待安装").assertIsNotEnabled()
            assertTrue(apk.exists())
            compose.runOnIdle { registry.dispatchResult(resultRequest, resultCode, null) }
            compose.waitForIdle()
            assertFalse(apk.exists())
            assertEquals(resultCode == Activity.RESULT_OK, dismissed)
            if (resultCode != Activity.RESULT_OK) {
                compose.onNodeWithText("手动下载").assertIsEnabled()
                assertSingleLineNotice("安装未完成，请到 GitHub 下载。")
                screenshot("update-install-cancelled.png")
            }
        } finally {
            apk.delete()
        }
    }

    @Test fun installerIntentGrantsReadAccessToCachedApk() {
        val uri = Uri.parse("content://com.krelinnbios.yamiboplus.fileprovider/cache/update/test.apk")
        val intent = AppUpdateManager.installerIntent(uri, false)
        assertEquals(Intent.ACTION_INSTALL_PACKAGE, intent.action)
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_RETURN_RESULT, false))
        assertEquals(uri, intent.data)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
        assertTrue(AppUpdateManager.installerIntent(uri, true).flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}