package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.ui.component.ForumSmileyGrid
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLabeledFormField
import org.shirakawatyu.yamibo.novel.ui.component.YamiboCharacterCountRow
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboInputContainerColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import org.shirakawatyu.yamibo.novel.util.forum.PollDraft
import org.shirakawatyu.yamibo.novel.util.forum.MAX_POLL_OPTIONS
import org.shirakawatyu.yamibo.novel.util.forum.MAX_POLL_OPTION_LENGTH
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import org.shirakawatyu.yamibo.novel.util.forum.BlogImagePublishing
import org.shirakawatyu.yamibo.novel.util.forum.EditorTarget
import org.shirakawatyu.yamibo.novel.util.forum.forumSmileyHtml
import org.shirakawatyu.yamibo.novel.util.localizedUiText

internal const val EDITOR_SAVED = "forum_editor_saved"

internal fun NavController.openEditor(url: String) {
    val route = if (EditorTarget.parse(url) != null) "NativeEditor" else "OtherWebPage"
    navigate("$route/${Uri.encode(url)}")
}

@OptIn(ExperimentalLayoutApi::class)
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
    val context = LocalContext.current
    var pendingBlogImage by remember(target) { mutableStateOf<Uri?>(null) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            if (target.blog) pendingBlogImage = uri else vm.attachImage(context, uri)
        }
    }
    pendingBlogImage?.let { localImage ->
        YamiboAlertDialog(
            onDismissRequest = { pendingBlogImage = null },
            title = { Text(localizedUiText("上传到论坛相册？")) },
            text = { Text(localizedUiText("图片会立即上传到百合会的默认相册。即使不发表日志，图片也可能在相册中可见。")) },
            confirmButton = {
                YamiboDialogTextButton(onClick = {
                    pendingBlogImage = null
                    vm.attachImage(context, localImage)
                }, enabled = vm.canAttachImages && !sending) {
                    Text(localizedUiText("上传到论坛相册"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBlogImage = null }) { Text(localizedUiText("取消")) }
            }
        )
    }
    val back = {
        if (!sending && !vm.uploadingImage) {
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
            val bodyField = remember(target) { TextFieldState(initialText = data.body) }
            var showSmilies by remember(target) { mutableStateOf(false) }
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
                color = yamiboInputContainerColor(),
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
                    NativeEditorBodyField(
                        text = data.body,
                        field = bodyField,
                        onTextChange = { vm.change(data.copy(body = it)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { bodyFocused = it.isFocused },
                        enabled = enabled,
                        textStyle = bodyTextStyle,
                        placeholder = {
                            Text(
                                localizedUiText(if (data.source) "正文（HTML）" else "输入正文"),
                                style = bodyTextStyle
                            )
                        },
                        colors = fieldColors
                    )
                    if (!vm.canAttachImages && target.blog && data.visibility != BlogImagePublishing.PUBLIC) {
                        Text(
                            localizedUiText("仅公开日志可上传本地图片，因为论坛会先将图片保存到默认相册。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    Column {
                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                enabled = enabled,
                                onClick = { showSmilies = !showSmilies },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.SentimentSatisfied, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(localizedUiText("表情"))
                            }
                            if (vm.canAttachImages || vm.attachments.isNotEmpty()) TextButton(
                                enabled = enabled && !vm.uploadingImage && vm.canAttachImages,
                                onClick = { imagePicker.launch("image/*") },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                if (vm.uploadingImage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(localizedUiText("正在上传图片…"))
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(localizedUiText("添加图片"))
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            if (vm.attachments.isNotEmpty()) {
                                Text(
                                    text = "${localizedUiText("已添加")} ${vm.attachments.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        }
                        if (showSmilies) {
                            Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
                                ForumSmileyGrid(enabled = enabled) { token ->
                                    val insertion = if (data.source && target.blog) forumSmileyHtml(token) ?: return@ForumSmileyGrid else token
                                    bodyField.insertAtSelection(insertion)
                                    vm.change(data.copy(body = bodyField.text.toString()))
                                }
                            }
                        }
                        if (vm.attachments.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                vm.attachments.forEach { image ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clickable(enabled = enabled && !vm.uploadingImage) {
                                                    vm.insertAttachmentCode(image)
                                                }
                                                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "${localizedUiText("图片")} #${image.id}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            IconButton(
                                                onClick = { vm.removeAttachment(image) },
                                                enabled = enabled && !vm.uploadingImage,
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = localizedUiText("移除图片"),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        vm.uploadError?.let { err ->
                            Text(
                                text = localizedUiText(err),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                            )
                        }
                    }
                }
            }
            data.poll?.let { poll ->
                PollEditorSection(poll, enabled) { vm.change(data.copy(poll = it)) }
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
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (vm.error?.contains("登录") == true) {
                TextButton(onClick = login) { Text(localizedUiText("保存草稿并重新登录")) }
            }
            Button(onClick = { vm.submit(target) }, enabled = enabled && !vm.uploadingImage,
                modifier = Modifier.fillMaxWidth()) {
                Text(localizedUiText(if (sending) "正在提交…" else if (target.editing) "保存修改" else if (target.poll) "发布投票" else "发表"))
            }
        }
    }
}

internal fun TextFieldState.insertAtSelection(value: String) {
    edit {
        val start = selection.min
        val end = selection.max
        replace(start, end, value)
        selection = TextRange(start + value.length)
    }
}

/** Keep the text field bounded so IME insets bring its caret, not an entire long post, into view. */
@Composable
internal fun NativeEditorBodyField(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle,
    placeholder: @Composable () -> Unit,
    colors: TextFieldColors,
    scrollState: ScrollState = rememberScrollState(),
    field: TextFieldState = remember { TextFieldState(initialText = text) }
) {
    // The state-based field owns selection and viewport throughout the input session.
    val latestText by rememberUpdatedState(text)
    val publish by rememberUpdatedState(onTextChange)
    LaunchedEffect(field, text) {
        if (field.text.toString() != text) {
            val currentSelection = field.selection
            field.edit {
                replace(0, length, text)
                selection = TextRange(
                    currentSelection.start.coerceAtMost(length),
                    currentSelection.end.coerceAtMost(length)
                )
            }
        }
    }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { edited ->
            if (edited != latestText) publish(edited)
        }
    }
    Column {
        TextField(
            state = field,
            scrollState = scrollState,
            modifier = modifier,
            enabled = enabled,
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 9, maxHeightInLines = 16),
            textStyle = textStyle,
            placeholder = placeholder,
            colors = colors
        )
        YamiboCharacterCountRow(field.text.toString(), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    }
}

@Composable
private fun PollEditorSection(
    draft: PollDraft,
    enabled: Boolean,
    onChange: (PollDraft) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(localizedUiText("投票设置"), style = MaterialTheme.typography.titleMedium)
            Text(
                localizedUiText("至少填写两个选项。最多可选 1 项就是单选。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            draft.options.forEachIndexed { index, value ->
                YamiboLabeledFormField(
                    value = value,
                    onValueChange = { text ->
                        if (text.length <= MAX_POLL_OPTION_LENGTH) {
                            onChange(draft.copy(options = draft.options.toMutableList().apply { this[index] = text }))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    label = localizedUiText("选项 ${index + 1}"),
                    trailingIcon = if (draft.options.size > 2) {
                        {
                            IconButton(
                                enabled = enabled,
                                onClick = {
                                    val options = draft.options.filterIndexed { i, _ -> i != index }
                                    val maximum = draft.maxChoices.toIntOrNull()
                                    onChange(draft.copy(
                                        options = options,
                                        maxChoices = if (maximum != null && maximum > options.size) {
                                            options.size.toString()
                                        } else draft.maxChoices
                                    ))
                                }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = localizedUiText("移除选项 ${index + 1}"))
                            }
                        }
                    } else null
                )
            }
            TextButton(
                enabled = enabled && draft.options.size < MAX_POLL_OPTIONS,
                onClick = { onChange(draft.copy(options = draft.options + "")) }
            ) { Text(localizedUiText("添加选项")) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YamiboLabeledFormField(
                    value = draft.maxChoices,
                    onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) onChange(draft.copy(maxChoices = it)) },
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = localizedUiText("最多可选项数")
                )
                YamiboLabeledFormField(
                    value = draft.expiration,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) onChange(draft.copy(expiration = it)) },
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = localizedUiText("截止天数"),
                    placeholder = localizedUiText("不限")
                )
            }
        }
    }
}

@Composable
internal fun EditorChoice(label: String, value: String, choices: List<Pair<String, String>>, enabled: Boolean,
                         settingsRow: Boolean = false, onSelect: (String) -> Unit) {
    val unselectedText = localizedUiText("未选择")
    val optionLabels = choices.map { (_, raw) ->
        val text = raw.takeUnless { it.all { c -> c == '-' || c.isWhitespace() } }
        if (text == null) unselectedText else localizedUiText(text)
    }
    val selectedIndex = choices.indexOfFirst { it.first == value }
    val selected = optionLabels.getOrNull(selectedIndex) ?: localizedUiText("请选择")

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
