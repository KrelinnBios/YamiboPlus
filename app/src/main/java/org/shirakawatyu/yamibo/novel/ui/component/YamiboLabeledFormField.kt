package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboOutlinedInputColors

internal val YamiboFormFieldShape = RoundedCornerShape(12.dp)


/** Uses the surrounding surface so the floating label has no contrasting patch. */
@Composable
internal fun YamiboLabeledFormField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    placeholder: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = YamiboFormFieldShape,
        colors = yamiboOutlinedInputColors(fill = Color.Transparent),
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        label = { Text(label) },
        placeholder = if (placeholder == null) null else ({ Text(placeholder) }),
        trailingIcon = trailingIcon
    )
}
