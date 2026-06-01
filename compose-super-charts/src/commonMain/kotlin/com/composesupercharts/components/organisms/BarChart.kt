package com.composesupercharts.components.organisms

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.composesupercharts.utils.ChartAccessibility.barChartDescription
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.composesupercharts.components.atoms.ChartDivider
import com.composesupercharts.components.atoms.ChartText
import com.composesupercharts.components.molecules.TooltipBubble
import com.composesupercharts.components.molecules.UniversalLegend
import com.composesupercharts.components.molecules.LegendItemData
import com.composesupercharts.components.molecules.LegendShape
import com.composesupercharts.models.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BarChart(
    modifier: Modifier = Modifier,
    data: BarChartData,
    maxX: Int,
    legendLabels: List<String>? = null,
    config: BarChartStyleConfig = BarChartStyleConfig()
) {
    if (data.points.isEmpty()) return
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val animationProgress = remember { Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(data) {
        animationProgress.snapTo(0f)
        animationProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = config.animationDuration, easing = FastOutSlowInEasing)
        )
    }

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var tapOffset by remember { mutableStateOf(Offset.Zero) }
    var hiddenSeriesIndexes by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val legendToggleMode = when {
        config.legendToggleMode != LegendToggleMode.NONE -> config.legendToggleMode
        config.allowLegendToggle -> LegendToggleMode.HIDE_SERIES
        else -> LegendToggleMode.NONE
    }
    val hiddenBarIndexes = if (legendToggleMode == LegendToggleMode.HIDE_SERIES) hiddenSeriesIndexes else emptySet()
    val dimmedBarIndexes = if (legendToggleMode == LegendToggleMode.DIM_SERIES) hiddenSeriesIndexes else emptySet()

    LaunchedEffect(data) {
        selectedIndex = null
    }

    val maxOfX = remember(data, maxX, config.type) {
        val highest = data.points.maxOf { point ->
            if (config.type == BarChartType.STACKED) point.values.sum() else point.values.maxOrNull() ?: 1f
        }
        val bufferedHighest = highest * 1.2f
        val step = kotlin.math.ceil(bufferedHighest / maxX).coerceAtLeast(1f)
        maxX * step
    }

    val scrollState = rememberScrollState()
    var scaleY by remember { mutableStateOf(1f) }
    
    val totalPointThickness = when (config.type) {
        BarChartType.CLUSTERED -> {
            val maxBars = data.points.maxOf { it.values.size }
            (config.barThickness * maxBars) + (config.clusterSpacing * (maxBars - 1))
        }
        else -> config.barThickness
    }
    
    val itemThickness = (totalPointThickness + config.barSpacing * 2) * scaleY
    val chartContentHeight = itemThickness * data.points.size


    Column(
        modifier = modifier.fillMaxWidth().semantics {
            barChartDescription(
                seriesCount = if (data.points.isNotEmpty()) data.points[0].values.size else 0,
                pointsCount = data.points.size,
                yAxisLabel = null
            )
        }
    ) {
        if (config.legendPosition == LegendPosition.TOP && legendLabels != null) {
            UniversalLegend(
                items = legendLabels.mapIndexed { index, label ->
                    LegendItemData(
                        label = label,
                        color = data.points.firstOrNull { it.colors.size > index }?.colors?.get(index) ?: Color.Gray
                    )
                },
                textStyle = config.legendTextStyle,
                shape = LegendShape.ROUNDED_SQUARE,
                shapeSize = config.legendBarWidth,
                itemSpacing = config.legendItemSpacing,
                rowSpacing = config.legendRowSpacing,
                contentAlignment = config.legendContentAlignment,
                contentPadding = config.legendContentPadding,
                layoutMode = config.legendLayoutMode,
                showWhenSingleSeries = config.showLegendWhenSingleSeries,
                hiddenItemIndexes = hiddenSeriesIndexes,
                onItemClick = if (legendToggleMode != LegendToggleMode.NONE) { index ->
                    hiddenSeriesIndexes = if (index in hiddenSeriesIndexes) hiddenSeriesIndexes - index else hiddenSeriesIndexes + index
                } else null
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Row(modifier = Modifier.fillMaxWidth().height(config.chartHeight).then(if (config.isScrollable) Modifier.verticalScroll(scrollState) else Modifier)) {
            if (config.yAxisPosition == YAxisPosition.LEFT) {
                YAxisLabels(data, config, chartContentHeight)
                ChartDivider(color = config.yAxisDividerColor, thickness = 1.dp, modifier = Modifier.height(chartContentHeight).width(1.dp))
            }

            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val chartWidth = constraints.maxWidth.toFloat() - with(density) { 32.dp.toPx() }
                Column {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .height(chartContentHeight)
                            .zIndex(10f)
                            .padding(horizontal = 16.dp)
                            .pointerInput(data) {
                                awaitEachGesture {
                                    var zoom = 1f
                                    var pastTouchSlop = false
                                    val touchSlop = viewConfiguration.touchSlop

                                    do {
                                        val event = awaitPointerEvent()
                                        val isZooming = event.changes.size > 1
                                        if (isZooming) {
                                            val zoomChange = event.calculateZoom()
                                            if (!pastTouchSlop) {
                                                zoom *= zoomChange
                                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                                val zoomMotion = kotlin.math.abs(1 - zoom) * centroidSize
                                                if (zoomMotion > touchSlop) {
                                                    pastTouchSlop = true
                                                }
                                            }

                                            if (pastTouchSlop) {
                                                if (zoomChange != 1f) {
                                                    scaleY = (scaleY * zoomChange).coerceIn(1f, 10f)
                                                }
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                            .pointerInput(data) {
                                detectTapGestures { tap ->
                                    tapOffset = tap
                                    val pointThickness = size.height / data.points.size
                                    val index = (tap.y / pointThickness).toInt().coerceIn(0, data.points.lastIndex)
                                    if (selectedIndex != index) {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    }
                                    selectedIndex = if (selectedIndex == index) null else index
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val canvasItemThickness = size.height / data.points.size
                            val progress = animationProgress.value
                            val cornerRadiusPx = 4.dp.toPx()

                            data.points.forEachIndexed { index, point ->
                                val centerY = canvasItemThickness * index + canvasItemThickness / 2
                                
                                when (config.type) {
                                    BarChartType.STANDARD -> {
                                        if (0 in hiddenBarIndexes) return@forEachIndexed
                                        val value = (point.values.getOrNull(0) ?: 0f) * progress
                                        val barWidth = (value / maxOfX) * size.width
                                        drawRoundRect(
                                            color = (point.colors.getOrNull(0) ?: Color.Gray).copy(alpha = if (0 in dimmedBarIndexes) 0.28f else 1f),
                                            topLeft = Offset(0f, centerY - config.barThickness.toPx() / 2),
                                            size = Size(barWidth, config.barThickness.toPx()),
                                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                                        )
                                        if (config.showValueLabels) {
                                            val raw = point.values.getOrNull(0) ?: 0f
                                            val label = config.valueFormatter?.invoke(raw) ?: raw.toInt().toString()
                                            val layout = textMeasurer.measure(label, config.xAxisLabelTextStyle)
                                            drawText(layout, topLeft = Offset(barWidth + 4.dp.toPx(), centerY - layout.size.height / 2))
                                        }
                                    }
                                    BarChartType.CLUSTERED -> {
                                        val barThicknessPx = config.barThickness.toPx()
                                        val clusterSpacingPx = config.clusterSpacing.toPx()
                                        val clusterThickness = (barThicknessPx * point.values.size) + (clusterSpacingPx * (point.values.size - 1))
                                        var currentY = centerY - clusterThickness / 2
                                        point.values.forEachIndexed valueLoop@{ valIdx, rawValue ->
                                            if (valIdx in hiddenBarIndexes) {
                                                currentY += barThicknessPx + clusterSpacingPx
                                                return@valueLoop
                                            }
                                            val value = rawValue * progress
                                            val barWidth = (value / maxOfX) * size.width
                                            drawRoundRect(
                                                color = (point.colors.getOrNull(valIdx) ?: Color.Gray).copy(alpha = if (valIdx in dimmedBarIndexes) 0.28f else 1f),
                                                topLeft = Offset(0f, currentY),
                                                size = Size(barWidth, barThicknessPx),
                                                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                                            )
                                            if (config.showValueLabels) {
                                                val label = config.valueFormatter?.invoke(rawValue) ?: rawValue.toInt().toString()
                                                val layout = textMeasurer.measure(label, config.xAxisLabelTextStyle)
                                                drawText(layout, topLeft = Offset(barWidth + 4.dp.toPx(), currentY + barThicknessPx / 2 - layout.size.height / 2))
                                            }
                                            currentY += barThicknessPx + clusterSpacingPx
                                        }
                                    }
                                    BarChartType.STACKED -> {
                                        val barThicknessPx = config.barThickness.toPx()
                                        var currentX = 0f
                                        point.values.forEachIndexed valueLoop@{ valIdx, rawValue ->
                                            if (valIdx in hiddenBarIndexes) return@valueLoop
                                            val value = rawValue * progress
                                            val barWidth = (value / maxOfX) * size.width
                                            drawRect(
                                                color = (point.colors.getOrNull(valIdx) ?: Color.Gray).copy(alpha = if (valIdx in dimmedBarIndexes) 0.28f else 1f),
                                                topLeft = Offset(currentX, centerY - barThicknessPx / 2),
                                                size = Size(barWidth, barThicknessPx)
                                            )
                                            if (config.showValueLabels && barWidth > 22.dp.toPx()) {
                                                val label = config.valueFormatter?.invoke(rawValue) ?: rawValue.toInt().toString()
                                                val layout = textMeasurer.measure(label, config.xAxisLabelTextStyle)
                                                drawText(layout, topLeft = Offset(currentX + barWidth / 2 - layout.size.width / 2, centerY - layout.size.height / 2))
                                            }
                                            currentX += barWidth
                                        }
                                    }
                                }
                            }
                        }

                        selectedIndex?.let { index ->
                            val point = data.points.getOrNull(index) ?: return@let
                            val itemThicknessPx = with(density) { itemThickness.toPx() }
                            val centerY = itemThicknessPx * index + (itemThicknessPx / 2)
                            
                            val barValue = if (config.type == BarChartType.STACKED) point.values.sum() else point.values.maxOrNull() ?: 0f
                            val barWidthPx = (barValue / maxOfX) * chartWidth
                            val tooltipOffsetY = if (index >= data.points.size / 2) {
                                centerY - with(density) { 112.dp.toPx() }
                            } else {
                                centerY + with(density) { 12.dp.toPx() }
                            }

                            Box(modifier = Modifier
                                .offset(
                                    x = 0.dp,
                                    y = with(density) { tooltipOffsetY.coerceAtLeast(0f).toDp() }
                                )
                                .fillMaxWidth()
                                .zIndex(15f)
                            ) {
                                TooltipBubble(
                                    xPosition = barWidthPx,
                                    labels = point.tooltipData ?: point.values.mapIndexedNotNull { idx, v ->
                                        if (idx in hiddenBarIndexes) null else TooltipBubbleData(legendLabels?.getOrNull(idx) ?: "Value", config.valueFormatter?.invoke(v) ?: v.toInt().toString())
                                    },
                                    isFirst = index == 0,
                                    isLast = barWidthPx > chartWidth * 0.5f,
                                    config = ChartStyleConfig(
                                        lines = emptyList(),
                                        tooltipBackgroundColor = config.tooltipBackgroundColor,
                                        tooltipBorderColor = config.tooltipBorderColor,
                                        tooltipElevation = config.tooltipElevation,
                                        tooltipLabelTextStyle = config.tooltipLabelTextStyle,
                                        tooltipValueTextStyle = config.tooltipValueTextStyle,
                                        tooltipAutoDismissMs = config.tooltipAutoDismissMs,
                                        showTooltipCloseButton = config.showTooltipCloseButton,
                                        tooltipAnchor = config.tooltipAnchor,
                                        tooltipOverflowStrategy = config.tooltipOverflowStrategy
                                    ),
                                    onClose = { selectedIndex = null }
                                )
                            }
                        }
                    }

                    ChartDivider(color = config.xAxisDividerColor, thickness = 1.dp, modifier = Modifier.padding(horizontal = 16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                    val ticks = config.xAxisTickProvider?.invoke(maxOfX, maxX)
                        ?: (0..maxX).map { i -> i * (maxOfX / maxX) }
                    ticks.forEach { tick ->
                            ChartText(
                                text = config.xAxisTickFormatter?.invoke(tick)
                                    ?: config.valueFormatter?.invoke(tick)
                                    ?: tick.toInt().toString(),
                                style = config.xAxisLabelTextStyle,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                    }
                    }
                }
            }

            if (config.yAxisPosition == YAxisPosition.RIGHT) {
                ChartDivider(color = config.yAxisDividerColor, thickness = 1.dp, modifier = Modifier.height(chartContentHeight).width(1.dp))
                YAxisLabels(data, config, chartContentHeight)
            }
        }

        if (config.legendPosition == LegendPosition.BOTTOM && legendLabels != null) {
            Spacer(modifier = Modifier.height(16.dp))
            UniversalLegend(
                items = legendLabels.mapIndexed { index, label ->
                    LegendItemData(
                        label = label,
                        color = data.points.firstOrNull { it.colors.size > index }?.colors?.get(index) ?: Color.Gray
                    )
                },
                textStyle = config.legendTextStyle,
                shape = LegendShape.ROUNDED_SQUARE,
                shapeSize = config.legendBarWidth,
                itemSpacing = config.legendItemSpacing,
                rowSpacing = config.legendRowSpacing,
                contentAlignment = config.legendContentAlignment,
                contentPadding = config.legendContentPadding,
                layoutMode = config.legendLayoutMode,
                showWhenSingleSeries = config.showLegendWhenSingleSeries,
                hiddenItemIndexes = hiddenSeriesIndexes,
                onItemClick = if (legendToggleMode != LegendToggleMode.NONE) { index ->
                    hiddenSeriesIndexes = if (index in hiddenSeriesIndexes) hiddenSeriesIndexes - index else hiddenSeriesIndexes + index
                } else null
            )
        }
    }
}

@Composable
private fun YAxisLabels(data: BarChartData, config: BarChartStyleConfig, height: androidx.compose.ui.unit.Dp) {
    Column(
        modifier = Modifier.width(config.yAxisWidth).height(height),
        verticalArrangement = Arrangement.SpaceAround
    ) {
        data.points.forEach { point ->
            ChartText(
                text = point.label,
                style = config.yAxisLabelTextStyle,
                textAlign = if (config.yAxisPosition == YAxisPosition.LEFT) TextAlign.End else TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                maxLines = 1
            )
        }
    }
}
