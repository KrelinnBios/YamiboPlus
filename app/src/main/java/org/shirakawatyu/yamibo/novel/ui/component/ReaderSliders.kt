package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import org.shirakawatyu.yamibo.novel.util.reader.ReadingBrightness
import org.shirakawatyu.yamibo.novel.util.localizedUiText
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

internal val ReaderSettingRowMinHeight = 48.dp

@Composable
internal fun ReaderBrightnessSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) = ReaderSettingSlider(
    label = localizedUiText("亮度"),
    value = value,
    valueRange = ReadingBrightness.MIN..ReadingBrightness.DEFAULT,
    steps = ReadingBrightness.SLIDER_STEPS,
    onValueChange = onValueChange,
    modifier = modifier
)

@Composable
internal fun ReaderBrightnessOverlay(brightness: Float, modifier: Modifier = Modifier) {
    val dim = 1f - ReadingBrightness.normalized(brightness)
    if (dim > 0f) Box(modifier.background(Color.Black.copy(alpha = dim)))
}

@Composable
fun ReaderProgressSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    YamiboSlider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = 0,
        modifier = modifier.height(24.dp)
    )
}

@Composable
fun ReaderSettingSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ReaderSettingRowMinHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            modifier = Modifier.width(82.dp)
        )
        YamiboSlider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
        )
    }
}

@Composable
fun ReaderSettingSlider(
    label: String,
    value: Float,
    options: List<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    require(options.size >= 2) { "ReaderSettingSlider 至少需要两个选项" }
    val selectedIndex = options.indices.minBy { index -> abs(options[index] - value) }
    ReaderSettingSlider(
        label = label,
        value = selectedIndex.toFloat(),
        valueRange = 0f..options.lastIndex.toFloat(),
        steps = (options.size - 2).coerceAtLeast(0),
        onValueChange = { index ->
            onValueChange(options[index.roundToInt().coerceIn(options.indices)])
        },
        modifier = modifier
    )
}
