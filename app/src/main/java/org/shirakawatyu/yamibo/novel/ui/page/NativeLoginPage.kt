package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.ui.component.YamiboLabeledFormField
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.R
import org.shirakawatyu.yamibo.novel.MainActivity
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.AccountSyncManager
import org.shirakawatyu.yamibo.novel.util.localizedUiText

internal fun openForumBrowser(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" || uri.host !in setOf("bbs.yamibo.com", "m.yamibo.com")) return false
    return try {
        // 本应用也声明了论坛深链，避免验证操作再次被自身接收。
        val intent = Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "选择浏览器")
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        YamiboToast.show(message = "无法启动浏览器")
        false
    }
}

@Composable
internal fun NativeLoginPage(nav: NavController) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val repo = remember { SpaceAccountRepository() }
    var username by rememberSaveable { mutableStateOf("") }
    // 密码和安全问题答案仅随当前输入框存活，不写入保存状态或草稿。
    var password by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("0") }
    var choices by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    BackHandler(enabled = submitting) {}
    LaunchedEffect(owner, reload) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (submitting) return@repeatOnLifecycle
            ready = false
            error = null
            try {
                val form = withContext(Dispatchers.IO) { repo.loadLoginForm() }
                choices = form.choices["questionid"].orEmpty().filter { it.first.toIntOrNull() != null }
                if (choices.none { it.first == question }) question = form["questionid"] ?: "0"
                ready = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (e is IllegalStateException) e.message else "无法加载登录表单，请检查网络或论坛验证"
            }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding()) {
        AccountTopBar("登录") { if (!submitting) nav.popBackStack() }
        Column(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher),
                    contentDescription = null,
                    modifier = Modifier.size(76.dp).clip(MaterialTheme.shapes.extraLarge)
                )
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            }
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    YamiboLabeledFormField(username, { username = it }, Modifier.fillMaxWidth(), label = localizedUiText("用户名"),
                        singleLine = true, enabled = !submitting)
                    YamiboLabeledFormField(password, { password = it }, Modifier.fillMaxWidth(), label = localizedUiText("密码"),
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), enabled = !submitting,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    if (choices.isNotEmpty()) {
                        EditorChoice(localizedUiText("安全问题"), question, choices, !submitting) { question = it; answer = "" }
                    }
                    if (question != "0") {
                        YamiboLabeledFormField(answer, { answer = it }, Modifier.fillMaxWidth(), label = localizedUiText("安全问题答案"),
                        singleLine = true, enabled = !submitting, visualTransformation = PasswordVisualTransformation())
                    }
                }
            }
            error?.let { Text(localizedUiText(it), color = MaterialTheme.colorScheme.error) }
            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                enabled = ready && !submitting && username.isNotBlank() && password.isNotBlank() &&
                    (question == "0" || answer.isNotBlank()),
                onClick = {
                    submitting = true
                    error = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                repo.signInWithPassword(username, password, question.toInt(), answer)
                            }
                            password = ""
                            answer = ""
                            withContext(Dispatchers.IO) {
                                try {
                                    AccountSyncManager.syncCookieAndCheckSign(context.applicationContext, "NATIVE_LOGIN")
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // 登录已确认，附加同步失败交由下一次回到前台时重试。
                                }
                            }
                            nav.previousBackStackEntry?.savedStateHandle?.set(NATIVE_MINE_LOGIN_RESULT_KEY, true)
                            nav.popBackStack()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = if (e is IllegalStateException) e.message else "未能确认登录结果，请重试"
                        } finally {
                            submitting = false
                        }
                    }
                }
            ) {
                if (submitting || (!ready && error == null)) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(localizedUiText(if (submitting) "正在登录…" else "登录"), style = MaterialTheme.typography.titleMedium)
            }
            if (error != null) {
                TextButton(onClick = { reload++ }) { Text(localizedUiText("重新加载登录表单")) }
                TextButton(onClick = { openForumBrowser(context,
                    org.shirakawatyu.yamibo.novel.util.reader.ReaderReturnBridge.forceMobileTemplate(SpaceAccountRepository.LOGIN_URL)
                ) }) {
                    Text(localizedUiText("在浏览器中完成验证"))
                }
                Text(localizedUiText("浏览器和应用的登录状态相互独立。返回后会重新读取表单，仍需在应用内登录。"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
