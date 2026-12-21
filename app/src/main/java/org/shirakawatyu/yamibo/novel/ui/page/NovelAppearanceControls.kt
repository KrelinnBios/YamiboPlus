package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog
import org.shirakawatyu.yamibo.novel.util.localizedUiText
import org.shirakawatyu.yamibo.novel.util.reader.NovelBodyFont
import org.shirakawatyu.yamibo.novel.util.reader.NovelPaper
import org.shirakawatyu.yamibo.novel.util.reader.novelPaperTexture

@Composable
internal fun NovelPaperSettingRow(paper: NovelPaper, onChange: (NovelPaper) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    NovelAppearanceRow("阅读背景", paper.label, { open = true }) {
        val color = if (paper == NovelPaper.THEME) scheme.background else paper.paper
        Spacer(Modifier.size(16.dp).background(color, CircleShape).border(1.dp, scheme.outline, CircleShape))
    }
    if (!open) return
    fun select(choice: NovelPaper) {
        onChange(choice)
        open = false
    }
    YamiboAlertDialog(
        onDismissRequest = { open = false },
        title = { Text(localizedUiText("阅读背景")) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NovelPaperChoice(NovelPaper.THEME, paper, Modifier.fillMaxWidth()) { select(NovelPaper.THEME) }
                NovelPaper.entries.drop(1).chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { option ->
                            NovelPaperChoice(option, paper, Modifier.weight(1f)) { select(option) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(localizedUiText("关闭")) } }
    )
}

@Composable
private fun NovelPaperChoice(option: NovelPaper, current: NovelPaper, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val followsTheme = option == NovelPaper.THEME
    val selected = option == current
    Surface(
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(9.dp),
        color = if (followsTheme) scheme.background else option.paper,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) {
            if (followsTheme) scheme.primary else option.ink
        } else {
            if (followsTheme) scheme.outlineVariant else option.ink.copy(alpha = 0.20f)
        })
    ) {
        Box(
            Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
                .novelPaperTexture(option).heightIn(min = 48.dp).padding(horizontal = 3.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(localizedUiText(option.label), color = if (followsTheme) scheme.onBackground else option.ink,
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun NovelFontSettingRow(font: NovelBodyFont, onChange: (NovelBodyFont) -> Unit) {
    var open by remember { mutableStateOf(false) }
    NovelAppearanceRow("正文字体", font.label, { open = true })
    if (!open) return
    val context = LocalContext.current
    YamiboAlertDialog(
        onDismissRequest = { open = false },
        title = { Text(localizedUiText("正文字体")) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()) {
                NovelBodyFont.entries.forEach { option ->
                    val family = remember(option, context) { FontFamily(option.typeface(context)) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 55.dp)
                            .selectable(font == option, role = Role.RadioButton, onClick = {
                                open = false
                                onChange(option)
                            }).padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = font == option, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(localizedUiText(option.label), style = MaterialTheme.typography.labelMedium)
                            Text(localizedUiText("风从书页间吹过。"), fontFamily = family, fontSize = 16.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(localizedUiText("关闭")) } }
    )
}

@Composable
private fun NovelAppearanceRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    beforeValue: @Composable () -> Unit = {}
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(localizedUiText(label), fontSize = 15.sp, modifier = Modifier.width(82.dp))
        OutlinedButton(onClick = onClick, modifier = Modifier.weight(1f), shape = RoundedCornerShape(7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                beforeValue()
                Text(localizedUiText(value), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
