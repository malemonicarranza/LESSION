package com.example.app_lession.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.app_lession.core.model.EmgSample
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun EmgLineChart(
    samples: List<EmgSample>,
    visibleWindowMillis: Long? = null,
    timeOriginMillis: Long? = null,
    timeRangeDurationMillis: Long? = null,
    timeTickIntervalMillis: Long? = null,
    horizontalScrollable: Boolean = false,
    modifier: Modifier = Modifier
) {
    val chartSamples = remember(samples, visibleWindowMillis, horizontalScrollable) {
        val startTime = visibleWindowMillis?.let {
            samples.lastOrNull()?.deviceTimeMs?.minus(it)
        }
        val visible = if (startTime == null) samples else {
            samples.filter { it.deviceTimeMs >= startTime }
        }
        if (horizontalScrollable) visible else decimate(visible)
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val axisStartTime = timeOriginMillis ?: visibleWindowMillis?.let {
        chartSamples.lastOrNull()?.deviceTimeMs?.minus(it)
    } ?: chartSamples.firstOrNull()?.deviceTimeMs
    val lastSampleTime = chartSamples.maxOfOrNull { it.deviceTimeMs }
    val requestedEndTime = if (
        axisStartTime != null && timeRangeDurationMillis != null
    ) {
        axisStartTime + timeRangeDurationMillis.coerceAtLeast(0L)
    } else {
        null
    }
    val axisEndTime = listOfNotNull(lastSampleTime, requestedEndTime)
        .maxOrNull()
        ?.let { endTime -> axisStartTime?.let(endTime::coerceAtLeast) ?: endTime }
    val timeSpan = if (axisStartTime != null && axisEndTime != null) {
        (axisEndTime - axisStartTime).coerceAtLeast(1L)
    } else {
        1L
    }
    val timeTicks = if (axisStartTime != null && axisEndTime != null) {
        createTimeTicks(axisStartTime, axisEndTime, timeTickIntervalMillis)
    } else {
        emptyList()
    }
    val timeLabelTicks = selectTimeLabelTicks(timeTicks)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Text("Valor ADC", style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(CHART_HEIGHT),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(Y_AXIS_GUTTER)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                ADC_TICK_VALUES.forEach { value ->
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.End
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val viewportWidth = maxWidth
                val plotWidth = if (
                    horizontalScrollable &&
                    timeTickIntervalMillis != null &&
                    timeSpan > timeTickIntervalMillis
                ) {
                    maxOf(
                        viewportWidth,
                        MIN_WIDTH_PER_TIME_INTERVAL *
                            (timeSpan.toFloat() / timeTickIntervalMillis)
                    )
                } else {
                    viewportWidth
                }
                val horizontalScrollState = rememberScrollState()
                LaunchedEffect(timeOriginMillis) {
                    horizontalScrollState.scrollTo(0)
                }

                Column(
                    modifier = if (horizontalScrollable) {
                        Modifier.horizontalScroll(horizontalScrollState)
                    } else {
                        Modifier
                    }
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(plotWidth)
                            .fillMaxHeight()
                    ) {
                        if (chartSamples.isEmpty() || axisStartTime == null || axisEndTime == null) {
                            return@Canvas
                        }

                        for (step in 0..4) {
                            val y = size.height * step / 4f
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        timeTicks.forEach { tick ->
                            val x = (tick - axisStartTime).toFloat() / timeSpan * size.width
                            drawLine(
                                color = gridColor,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.dp.toPx()
                        )

                        val path = Path()
                        chartSamples.forEachIndexed { index, sample ->
                            val x = (
                                (sample.deviceTimeMs - axisStartTime).toFloat() / timeSpan
                                ).coerceIn(0f, 1f) * size.width
                            val y = size.height * (1f - sample.adcValue / MAX_ADC_VALUE)
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        if (chartSamples.size == 1) {
                            val sample = chartSamples.single()
                            val x = (
                                (sample.deviceTimeMs - axisStartTime).toFloat() / timeSpan
                                ).coerceIn(0f, 1f) * size.width
                            val y = size.height * (1f - sample.adcValue / MAX_ADC_VALUE)
                            drawCircle(
                                color = lineColor,
                                radius = 4.dp.toPx(),
                                center = Offset(x, y)
                            )
                        }
                    }
                    BoxWithConstraints(
                        modifier = Modifier.width(plotWidth)
                    ) {
                        val labelTicks = if (horizontalScrollable) {
                            timeTicks
                        } else {
                            timeLabelTicks
                        }
                        Layout(
                            content = {
                                labelTicks.forEach { tick ->
                                    Text(
                                        text = if (
                                            timeTickIntervalMillis != null &&
                                            axisStartTime != null
                                        ) {
                                            formatElapsedSeconds(tick - axisStartTime)
                                        } else {
                                            tick.toString()
                                        },
                                        modifier = Modifier.width(TIME_TICK_LABEL_WIDTH),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            },
                            modifier = Modifier.padding(top = 4.dp)
                        ) { measurables, constraints ->
                            val labelWidthPx = TIME_TICK_LABEL_WIDTH.roundToPx()
                            val labels = measurables.map { measurable ->
                                measurable.measure(
                                    Constraints.fixedWidth(labelWidthPx)
                                )
                            }
                            val layoutWidth = constraints.maxWidth
                            val layoutHeight = labels.maxOfOrNull { it.height } ?: 0
                            layout(layoutWidth, layoutHeight) {
                                labels.forEachIndexed { index, label ->
                                    val fraction = if (
                                        axisStartTime != null &&
                                        index < labelTicks.size
                                    ) {
                                        (
                                            (labelTicks[index] - axisStartTime).toFloat() /
                                                timeSpan
                                            ).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    val x = (
                                        layoutWidth * fraction - label.width / 2f
                                        ).toInt().coerceIn(0, (layoutWidth - label.width).coerceAtLeast(0))
                                    label.placeRelative(x, 0)
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(
            text = if (timeTickIntervalMillis == null) "Tiempo (ms)" else "Tiempo (s)",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center
        )
    }
}

private fun createTimeTicks(
    startTimeMillis: Long,
    endTimeMillis: Long,
    intervalMillis: Long?
): List<Long> {
    val durationMillis = (endTimeMillis - startTimeMillis).coerceAtLeast(0L)
    if (intervalMillis == null || intervalMillis <= 0L) {
        return listOf(startTimeMillis, startTimeMillis + durationMillis / 2, endTimeMillis)
            .distinct()
    }

    if (durationMillis < intervalMillis) {
        return listOf(startTimeMillis, endTimeMillis).distinct()
    }

    val ticks = (0L..(durationMillis / intervalMillis))
        .map { startTimeMillis + it * intervalMillis }
        .toMutableList()
    if (ticks.lastOrNull() != endTimeMillis) ticks += endTimeMillis
    return ticks.distinct()
}

private fun selectTimeLabelTicks(ticks: List<Long>): List<Long> {
    if (ticks.size <= MAX_TIME_LABELS) return ticks

    val stride = ceil(
        (ticks.lastIndex).toDouble() / (MAX_TIME_LABELS - 1)
    ).toInt().coerceAtLeast(1)
    val selected = ticks.filterIndexed { index, _ -> index % stride == 0 }.toMutableList()
    val lastTick = ticks.last()
    if (selected.size < MAX_TIME_LABELS && selected.last() != lastTick) {
        selected += lastTick
    }
    return selected
}

private fun formatElapsedSeconds(elapsedMillis: Long): String {
    return if (elapsedMillis % 1000L == 0L) {
        (elapsedMillis / 1000L).toString()
    } else {
        "%.3f".format(java.util.Locale.US, elapsedMillis / 1000.0)
            .trimEnd('0')
            .trimEnd('.')
    }
}

private fun decimate(samples: List<EmgSample>): List<EmgSample> {
    if (samples.size <= MAX_CHART_POINTS) return samples

    val bucketSize = ceil(samples.size.toDouble() / (MAX_CHART_POINTS / 4)).toInt()
    val result = ArrayList<EmgSample>(MAX_CHART_POINTS)
    var start = 0
    while (start < samples.size) {
        val end = (start + bucketSize).coerceAtMost(samples.size)
        var minimumIndex = start
        var maximumIndex = start
        for (index in start + 1 until end) {
            val sample = samples[index]
            if (sample.adcValue < samples[minimumIndex].adcValue) minimumIndex = index
            if (sample.adcValue > samples[maximumIndex].adcValue) maximumIndex = index
        }
        listOf(start, minimumIndex, maximumIndex, end - 1)
            .distinct()
            .sorted()
            .forEach { result.add(samples[it]) }
        start = end
    }
    return result
}

private const val MAX_CHART_POINTS = 2_000
private const val MAX_ADC_VALUE = 4095f
private val CHART_HEIGHT = 160.dp
private val Y_AXIS_GUTTER = 40.dp
private val TIME_TICK_LABEL_WIDTH = 48.dp
private val MIN_WIDTH_PER_TIME_INTERVAL = 160.dp
private const val MAX_TIME_LABELS = 7
private val ADC_TICK_VALUES = (0..4).map { step ->
    (MAX_ADC_VALUE * (4 - step) / 4f).roundToInt()
}
