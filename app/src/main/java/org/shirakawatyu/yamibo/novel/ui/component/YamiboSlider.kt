package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboSliderColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YamiboSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val source = remember { MutableInteractionSource() }
    val colors = yamiboSliderColors()
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = source,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = source,
                colors = colors,
                thumbSize = DpSize(4.dp, 26.dp)
            )
        }
    )
}
