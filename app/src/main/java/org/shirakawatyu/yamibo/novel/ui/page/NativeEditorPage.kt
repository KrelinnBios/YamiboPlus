package org.shirakawatyu.yamibo.novel.ui.page

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import org.shirakawatyu.yamibo.novel.ui.component.YamiboChoiceRow
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboFocusBorderColor
import org.shirakawatyu.yamibo.novel.ui.vm.NativeEditorVM
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.forum.EditorTarget
import org.shirakawatyu.yamibo.novel.util.localizedUiText

internal const val EDITOR_SAVED = "forum_editor_saved"

internal fun NavController.openEditor(url: String) {
    val route = if (EditorTarget.parse(url) != null) "NativeEditor" else "OtherWebPage"
    navigate("$route/${Uri.encode(url)}")
}

@Composable
internal fun NativeEditorPage(url: String, nav: NavController, vm: NativeEditorVM = viewModel()) {
    val target = remember(url) { EditorTarget.parse(url) }
    if (target == null) {
        YamiboLoadError("无法打开编辑器", "链接无效", { nav.popBackStack() }, buttonText = "返回")
        return
    }
    val data = vm.draft
    fun openOriginalForm() {
        vm.persist(target)
        // 离开原生表单后不保留可再次提交的旧表单。返回只刷新，不判定发表成功。
        nav.previousBackStackEntry?.savedStateHandle?.set(
            if (target.blog) BLOG_REFRESH_ON_RETURN else EDITOR_SAVED, true
        )
        val mobile = org.shirakawatyu.yamibo.novel.util.reader.ReaderReturnBridge.forceMobileTemplate(url)
        nav.navigate("OtherWebPage/${Uri.encode(mobile)}") {
            popUpTo("NativeEditor/{url}") { inclusive = true }
        }
    }
    val sending = vm.busy && data != null
    val back = {
        if (!sending) {
            vm.persist(target)
            nav.popBackStack()
        }
        Unit
    }
    BackHandler(onBack = back)
    LaunchedEffect(target) {
        val signedIn = nav.currentBackStackEntry?.savedStateHandle?.remove<Boolean>(NATIVE_MINE_LOGIN_RESULT_KEY) == true
        vm.load(target, afterLogin = signedIn)
    }
    val login = {
        vm.persist(target)
        nav.navigate("ForumLoginPage")
    }
    LaunchedEffect(data) {
        delay(500)
        vm.persist(target)
    }
    DisposableEffect(vm) { onDispose { vm.persist(target) } }
    LaunchedEffect(vm.saved) {
        val message = vm.saved ?: return@LaunchedEffect
        YamiboToast.show(message = message)
        nav.previousBackStackEntry?.savedStateHandle?.set(
            if (target.blog) BLOG_REFRESH_ON_RETURN else EDITOR_SAVED, true
        )
        nav.popBackStack()
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding()) {
        AccountTopBar(localizedUiText(target.title), back)
        if (data == null) {
            if (vm.error != null) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    YamiboLoadError("编辑器加载失败", vm.error.orEmpty(), { vm.load(target) }, Modifier.weight(1f))
                    if (vm.error?.contains("登录") == true) {
                        TextButton(onClick = login) { Text("登录后继续编辑") }
                    } else {
                        TextButton(onClick = ::openOriginalForm) {
                            Text("打开论坛原始表单")
                        }
                    }
                }
            } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val enabled = !vm.busy && !vm.hasPending
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (vm.hasPending) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(localizedUiText("有一份未提交的本地草稿。恢复后请核对内容和可见范围。"))
                        Row {
                            TextButton(onClick = { vm.resolveDraft(target, true) }) { Text(localizedUiText("恢复草稿")) }
                            TextButton(onClick = { vm.resolveDraft(target, false) }) { Text(localizedUiText("丢弃草稿")) }
                        }
                    }
                }
            }
            val fieldColors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent
            )
            var titleFocused by remember { mutableStateOf(false) }
            var bodyFocused by remember { mutableStateOf(false) }
            val editorFocused = titleFocused || bodyFocused
            val titleTextStyle = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 22.sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
            val bodyTextStyle = MaterialTheme.typography.bodyLarge.copy(
                lineHeight = 19.sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    width = if (editorFocused) 1.5.dp else 1.dp,
                    color = if (editorFocused) yamiboFocusBorderColor()
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                )
            ) {
                Column {
                    if (vm.hasTitle) {
                        TextField(
                            value = data.title,
                            onValueChange = { vm.change(data.copy(title = it)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { titleFocused = it.isFocused },
                            enabled = enabled,
                            singleLine = true,
                            textStyle = titleTextStyle,
                            placeholder = { Text(localizedUiText("输入标题"), style = titleTextStyle) },
                            colors = fieldColors
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (data.source) {
                        Text(
                            localizedUiText("正在编辑 HTML 原文。保留图片和排版标签，可避免丢失原有格式。"),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextField(
                        value = data.body,
                        onValueChange = { vm.change(data.copy(body = it)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { bodyFocused = it.isFocused },
                        enabled = enabled,
                        minLines = 9,
                        textStyle = bodyTextStyle,
                        placeholder = {
                            Text(
                                localizedUiText(if (data.source) "正文（HTML）" else "输入正文"),
                                style = bodyTextStyle
                            )
                        },
                        colors = fieldColors
                    )
                }
            }
            val showCategory = vm.categories.isNotEmpty() && (target.blog || !target.editing)
            if (showCategory || target.blog) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column {
                        if (showCategory) {
                            EditorChoice("分类", data.category, vm.categories, enabled, settingsRow = true) {
                                vm.change(data.copy(category = it))
                            }
                            if (target.blog) {
                                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                        if (target.blog) {
                            EditorChoice("可见范围", data.visibility, vm.visibilityOptions, enabled, settingsRow = true) {
                                vm.change(data.copy(visibility = it))
                            }
                            if (vm.blogOptions.isNotEmpty()) {
                                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            vm.blogOptions.forEach { (key, label) ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(localizedUiText(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                    Switch(checked = key in data.blogOptions, enabled = enabled, onCheckedChange = { checked ->
                                        vm.change(data.copy(blogOptions = if (checked) data.blogOptions + key else data.blogOptions - key))
                                    })
                                }
                            }
                        }
                    }
                }
            }
            if (vm.dirty) Text(localizedUiText("退出后草稿保留在本机"), style = MaterialTheme.typography.bodySmall)
            TextButton(enabled = enabled, onClick = ::openOriginalForm) {
                Text(localizedUiText("打开论坛原始表单（不带入草稿）"))
            }
        }
        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
        if (vm.error?.contains("登录") == true) {
            TextButton(onClick = login) { Text(localizedUiText("保存草稿并重新登录")) }
        }
        Button(onClick = { vm.submit(target) }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(localizedUiText(if (sending) "正在提交…" else if (target.editing) "保存修改" else "发表"))
        }
    }
}

@Composable
internal fun EditorChoice(label: String, value: String, choices: List<Pair<String, String>>, enabled: Boolean,
                         settingsRow: Boolean = false, onSelect: (String) -> Unit) {
    val unselectedText = localizedUiText("未选择")
    fun displayChoice(raw: String): String =
        raw.takeUnless { it.all { c -> c == '-' || c.isWhitespace() } } ?: unselectedText
    val selectedIndex = choices.indexOfFirst { it.first == value }
    val selected = choices.getOrNull(selectedIndex)?.second?.let(::displayChoice) ?: localizedUiText("请选择")
    val optionLabels = choices.map { displayChoice(it.second) }

    if (settingsRow) {
        YamiboChoiceRow(
            title = label,
            selectedLabel = selected,
            options = optionLabels,
            selectedIndex = selectedIndex,
            enabled = enabled,
            onSelect = { index -> onSelect(choices[index].first) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        )
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            YamiboChoiceRow(
                title = label,
                selectedLabel = selected,
                options = optionLabels,
                selectedIndex = selectedIndex,
                enabled = enabled,
                onSelect = { index -> onSelect(choices[index].first) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
