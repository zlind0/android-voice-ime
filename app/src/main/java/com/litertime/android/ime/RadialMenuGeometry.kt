package com.litertime.android.ime

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class MicSource {
    WHISPER,
    GEMMA,
}

enum class RadialAction(val label: String) {
    NONE(""),
    WHISPER_TRANSCRIBE("Whisper 识别"),
    GEMMA_POLISH_FORMAL("润色·正式"),
    GEMMA_SCREENSHOT_CORRECTION("截屏纠错"),
    GEMMA_SCREENSHOT_INSTRUCTION("截屏指令"),
    GEMMA_SCREENSHOT_REBUTTAL("截屏反驳"),
    CUSTOM_POLISH_1("自定义润色 1"),
    CUSTOM_POLISH_2("自定义润色 2"),
    CUSTOM_POLISH_3("自定义润色 3"),
    CUSTOM_POLISH_4("自定义润色 4"),
    CANCEL("取消"),
}

/**
 * App-level actions revealed by dragging a mic button *below* the mic row instead of into the
 * semicircle. Only model residency operations live here; they run without feeding audio to a model.
 */
enum class DragAppAction(val label: String) {
    UNLOAD_WHISPER("卸载 Whisper"),
    UNLOAD_GEMMA("卸载 Gemma"),
    RELOAD_GEMMA_GPU("GPU 重载"),
    LOAD_GEMMA_GPU("GPU 加载"),
}

data class RadialEvaluation(
    val knobX: Float,
    val knobY: Float,
    val action: RadialAction,
    val distanceRatio: Float,
    val angleDegrees: Float,
)

data class StreamlinedCanopyLayout(
    val domeCx: Float,
    val domeCy: Float,
    val canopyRadius: Float,
    /** Inner edge of the original five petals (also the center-zone radius). */
    val centerRadius: Float = canopyRadius * RadialMenuGeometry.CENTER_ZONE_RATIO,
    /** Outer edge of the original five petals. Equals [canopyRadius] when no custom ring is shown. */
    val baseRingRadius: Float = canopyRadius,
    /** Radial gap between the inner and outer rings; zero when there is no custom ring. */
    val ringGapPx: Float = 0f,
)

/** One radial petal, expressed as an angular wedge and a normalized radial band. */
data class GemmaSector(
    val action: RadialAction,
    val startDegrees: Float,
    val sweepDegrees: Float,
    /** Inner radius as a fraction of the canopy radius. */
    val innerRatio: Float,
    /** Outer radius as a fraction of the canopy radius. */
    val outerRatio: Float,
) {
    fun contains(angleDegrees: Float, distanceRatio: Float): Boolean =
        angleDegrees >= startDegrees &&
            angleDegrees < startDegrees + sweepDegrees &&
            distanceRatio >= innerRatio &&
            distanceRatio <= outerRatio
}

/**
 * Concentric two-ring layout of the AI mic. The original five petals always keep their 36°
 * angular slots; the custom petals live in an outer ring that starts where the original petals
 * end. The cancel petal spans both rings, so it becomes visibly longer once a custom ring exists.
 */
data class GemmaSectorLayout(
    val sectors: List<GemmaSector>,
    val customSectors: List<GemmaSector>,
    val centerRatio: Float,
    val baseRingRatio: Float,
) {
    fun sectorAt(angleDegrees: Float, distanceRatio: Float): GemmaSector? =
        customSectors.firstOrNull { it.contains(angleDegrees, distanceRatio) }
            ?: sectors.firstOrNull { it.contains(angleDegrees, distanceRatio) }

    fun allSectors(): List<GemmaSector> = sectors + customSectors
}

data class StreamlinedTrayChip(
    val action: DragAppAction,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class StreamlinedTrayLayout(
    val bottomExtensionPx: Float,
    val activationY: Float,
    val isVerticalStack: Boolean,
    val chips: List<StreamlinedTrayChip>,
)

/**
 * Pure geometry solver for the expandable radial semicircle menu anchored above the pressed mic
 * button.
 *
 * Angles are measured in degrees from the positive X-axis going upward (`0°` = right, `90°` = up,
 * `180°` = left).
 */
object RadialMenuGeometry {
    const val CENTER_ZONE_RATIO: Float = 0.56f

    /** Average angular gap drawn between adjacent petals. */
    const val SECTOR_GAP_DEG: Float = 3.2f

    /** Outer-ring thickness as a fraction of the inner-ring thickness. */
    const val CUSTOM_OUTER_THICKNESS_RATIO: Float = 2f / 3f

    /** Inset from the canopy edge to the outermost petal edge, in dp. */
    const val OUTER_EDGE_INSET_DP: Float = 8f

    /**
     * Inner-ring sectors of the AI mic, ordered from the far right (`0°`) to the far left
     * (`180°`). Every sector sweeps an equal [SECTOR_SWEEP_DEG] of the semicircle:
     *
     * ```
     * 180° ┌ 取消 ┬ 正式 ┬ 截屏 ┬ 指令 ┬ 反驳 ┐ 0°
     * ```
     */
    val GEMMA_OUTER_SECTORS: List<RadialAction> = listOf(
        RadialAction.GEMMA_SCREENSHOT_REBUTTAL,
        RadialAction.GEMMA_SCREENSHOT_INSTRUCTION,
        RadialAction.GEMMA_SCREENSHOT_CORRECTION,
        RadialAction.GEMMA_POLISH_FORMAL,
        RadialAction.CANCEL,
    )

    /** The four optional outer-ring petals, in display order from right to left. */
    val CUSTOM_POLISH_ACTIONS: List<RadialAction> = listOf(
        RadialAction.CUSTOM_POLISH_1,
        RadialAction.CUSTOM_POLISH_2,
        RadialAction.CUSTOM_POLISH_3,
        RadialAction.CUSTOM_POLISH_4,
    )

    /** Number of equal inner-ring sectors of the AI mic. */
    const val SECTOR_COUNT: Int = 5

    /** Angular width of one inner-ring sector, `180° / [SECTOR_COUNT]`. */
    const val SECTOR_SWEEP_DEG: Float = 180f / SECTOR_COUNT

    /** Angular range reserved for the four base petals + custom ring; the rest is the cancel petal. */
    private const val ACTION_ARC_DEG: Float = SECTOR_SWEEP_DEG * 4f

    /** Action committed when the finger stays in the inner disc (i.e. the AI mic default). */
    fun centerActionFor(source: MicSource): RadialAction = when (source) {
        MicSource.WHISPER -> RadialAction.WHISPER_TRANSCRIBE
        // Plain correction without a screenshot: reuse the raw ASR transcript mode so the
        // default AI-mic gesture never captures the screen.
        MicSource.GEMMA -> RadialAction.WHISPER_TRANSCRIBE
    }

    /**
     * Builds the concentric layout of the AI mic.
     *
     * With no custom petals this is exactly the legacy five 36° sectors. With `1..4` custom
     * petals the original five keep their angles and radial band, a new outer ring holds the
     * custom petals (evenly splitting `0°..144°`), and the cancel petal is extended across both
     * rings (`innerRatio = centerRatio`, `outerRatio = 1`).
     */
    fun gemmaSectorLayout(
        customPolishCount: Int,
        centerRatio: Float = CENTER_ZONE_RATIO,
        baseRingRatio: Float = 1f,
    ): GemmaSectorLayout {
        val count = customPolishCount.coerceIn(0, CUSTOM_POLISH_ACTIONS.size)
        if (count == 0) {
            return GemmaSectorLayout(
                sectors = GEMMA_OUTER_SECTORS.mapIndexed { index, action ->
                    GemmaSector(
                        action = action,
                        startDegrees = SECTOR_SWEEP_DEG * index,
                        sweepDegrees = SECTOR_SWEEP_DEG,
                        innerRatio = centerRatio,
                        outerRatio = baseRingRatio,
                    )
                },
                customSectors = emptyList(),
                centerRatio = centerRatio,
                baseRingRatio = baseRingRatio,
            )
        }

        val baseSectors = GEMMA_OUTER_SECTORS.dropLast(1).mapIndexed { index, action ->
            GemmaSector(
                action = action,
                startDegrees = SECTOR_SWEEP_DEG * index,
                sweepDegrees = SECTOR_SWEEP_DEG,
                innerRatio = centerRatio,
                outerRatio = baseRingRatio,
            )
        } + GemmaSector(
            // Cancel keeps its angular slot but reaches all the way to the new outer radius.
            action = RadialAction.CANCEL,
            startDegrees = ACTION_ARC_DEG,
            sweepDegrees = SECTOR_SWEEP_DEG,
            innerRatio = centerRatio,
            outerRatio = 1f,
        )
        val customSweep = ACTION_ARC_DEG / count
        val customSectors = (0 until count).map { index ->
            GemmaSector(
                action = CUSTOM_POLISH_ACTIONS[index],
                startDegrees = customSweep * index,
                sweepDegrees = customSweep,
                innerRatio = baseRingRatio,
                outerRatio = 1f,
            )
        }
        return GemmaSectorLayout(
            sectors = baseSectors,
            customSectors = customSectors,
            centerRatio = centerRatio,
            baseRingRatio = baseRingRatio,
        )
    }

    fun evaluate(
        anchorX: Float,
        anchorY: Float,
        pointerX: Float,
        pointerY: Float,
        radius: Float,
        source: MicSource,
        bottomGracePx: Float = 12f,
        customPolishCount: Int = 0,
        centerRatio: Float = CENTER_ZONE_RATIO,
        baseRingRatio: Float = 1f,
    ): RadialEvaluation {
        require(radius > 0f) { "radius must be positive" }

        val rawDx = pointerX - anchorX
        // Positive upward distance above the anchor.
        val rawUpDy = anchorY - pointerY
        val clampedUpDy = rawUpDy.coerceAtLeast(-bottomGracePx)
        val rawDist = hypot(rawDx, clampedUpDy)
        val clampedDist = rawDist.coerceAtMost(radius)

        val knobX: Float
        val knobY: Float
        if (rawDist > 0.001f && rawDist > radius) {
            val scale = radius / rawDist
            knobX = anchorX + rawDx * scale
            knobY = anchorY - clampedUpDy * scale
        } else {
            knobX = anchorX + rawDx
            knobY = anchorY - clampedUpDy
        }

        val distanceRatio = (clampedDist / radius).coerceIn(0f, 1f)
        val effectiveUpDy = clampedUpDy.coerceAtLeast(0f)
        val angleRad = atan2(effectiveUpDy, rawDx)
        val angleDeg = (angleRad * 180.0 / PI).toFloat().coerceIn(0f, 180f)

        val action = if (distanceRatio < centerRatio) {
            centerActionFor(source)
        } else {
            outerActionFor(
                source = source,
                angleDegrees = angleDeg,
                customPolishCount = customPolishCount,
                centerRatio = centerRatio,
                baseRingRatio = baseRingRatio,
                distanceRatio = distanceRatio,
            )
        }

        return RadialEvaluation(
            knobX = knobX,
            knobY = knobY,
            action = action,
            distanceRatio = distanceRatio,
            angleDegrees = angleDeg,
        )
    }

    /** Outer-ring action for [angleDegrees], measured from `0°` (right) to `180°` (left). */
    fun outerActionFor(
        source: MicSource,
        angleDegrees: Float,
        customPolishCount: Int = 0,
        centerRatio: Float = CENTER_ZONE_RATIO,
        baseRingRatio: Float = 1f,
        distanceRatio: Float = 1f,
    ): RadialAction {
        if (source == MicSource.WHISPER) return RadialAction.CANCEL
        return gemmaSectorLayout(customPolishCount, centerRatio, baseRingRatio)
            .sectorAt(angleDegrees, distanceRatio)
            ?.action
            ?: RadialAction.CANCEL
    }

    /** Index of [action] in [GEMMA_OUTER_SECTORS], or `-1` when it is not an inner sector. */
    fun sectorIndex(action: RadialAction): Int = GEMMA_OUTER_SECTORS.indexOf(action)

    /** Index of a custom petal action in [CUSTOM_POLISH_ACTIONS], or `-1`. */
    fun customPolishIndex(action: RadialAction): Int = CUSTOM_POLISH_ACTIONS.indexOf(action)

    /** Mid-arc angle of the sector at [index] (`index 0` = far right), used to place its label. */
    fun sectorMidAngle(index: Int): Float = SECTOR_SWEEP_DEG * (index + 0.5f)

    /** Mid-arc angle of an arbitrary sector. */
    fun sectorMidAngle(sector: GemmaSector): Float = sector.startDegrees + sector.sweepDegrees * 0.5f

    /**
     * Canvas `startAngle` for drawing the sector at [index] with `Canvas.drawArc`, where `0°` is
     * 3 o'clock and angles grow clockwise (the Y axis points down).
     */
    fun sectorCanvasStartAngle(index: Int): Float =
        180f + SECTOR_SWEEP_DEG * (SECTOR_COUNT - 1 - index)

    /** Canvas `startAngle` for an arbitrary sector (same convention as [sectorCanvasStartAngle]). */
    fun sectorCanvasStartAngle(sector: GemmaSector): Float =
        360f - (sector.startDegrees + sector.sweepDegrees)

    fun pointOnArc(
        anchorX: Float,
        anchorY: Float,
        radius: Float,
        angleDegrees: Float,
    ): Pair<Float, Float> {
        val rad = angleDegrees * PI / 180.0
        val x = anchorX + (radius * cos(rad)).toFloat()
        val y = anchorY - (radius * sin(rad)).toFloat()
        return x to y
    }

    /**
     * Actions offered when the pressed mic button is dragged below the mic row.
     *
     * Whisper only exposes "unload" and only while it is resident. Gemma exposes "load with GPU"
     * while absent, "reload with GPU" while resident on CPU, and "unload" while resident. The
     * destructive action is always listed last so a downward flick never unloads by accident.
     */
    fun dragAppActions(
        source: MicSource,
        whisperLoaded: Boolean,
        gemmaLoaded: Boolean,
        gemmaLoadedWithGpu: Boolean,
    ): List<DragAppAction> = when (source) {
        MicSource.WHISPER -> if (whisperLoaded) {
            listOf(DragAppAction.UNLOAD_WHISPER)
        } else {
            emptyList()
        }
        MicSource.GEMMA -> buildList {
            if (gemmaLoaded && !gemmaLoadedWithGpu) add(DragAppAction.RELOAD_GEMMA_GPU)
            if (!gemmaLoaded) add(DragAppAction.LOAD_GEMMA_GPU)
            if (gemmaLoaded) add(DragAppAction.UNLOAD_GEMMA)
        }
    }

    /**
     * Resolves the upper canopy center and radius for the streamlined morphing voice button so
     * that pressing anywhere inside the idle mic button starts safely inside [CENTER_ZONE_RATIO]
     * while fitting cleanly inside `[margin, viewWidth - margin]`.
     */
    fun resolveCanopyLayout(
        source: MicSource,
        btnLeft: Float,
        btnTop: Float,
        btnRight: Float,
        viewWidth: Float,
        panelExpandProgress: Float,
        density: Float,
        customPolishCount: Int = 0,
    ): StreamlinedCanopyLayout {
        val dp = { value: Float -> value * density }
        val btnWidth = (btnRight - btnLeft).coerceAtLeast(1f)
        val btnCx = (btnLeft + btnRight) * 0.5f
        val p = panelExpandProgress.coerceIn(0f, 1f)

        val baseRadius = when (source) {
            MicSource.GEMMA -> dp(136f) + (dp(128f) - dp(136f)) * p
            MicSource.WHISPER -> dp(114f) + (dp(104f) - dp(114f)) * p
        }
        val minSafeRadius = (btnWidth * 0.5f + dp(16f)) / CENTER_ZONE_RATIO
        val margin = dp(10f)
        val maxFitRadius = ((viewWidth - margin * 2f) * 0.5f).coerceAtLeast(dp(64f))

        val hasCustomRing = source == MicSource.GEMMA &&
            customPolishCount.coerceIn(0, CUSTOM_POLISH_ACTIONS.size) > 0
        val innerThickness = baseRadius * (1f - CENTER_ZONE_RATIO)
        val outerThickness = innerThickness * CUSTOM_OUTER_THICKNESS_RATIO
        val innerMidRadius = baseRadius * (1f + CENTER_ZONE_RATIO) * 0.5f
        // Match the average arc gap between adjacent inner petals so both gap directions look equal.
        val ringGap = innerMidRadius * (SECTOR_GAP_DEG * PI / 180.0).toFloat()
        val targetRadius = if (hasCustomRing) {
            baseRadius + ringGap + outerThickness + dp(OUTER_EDGE_INSET_DP)
        } else {
            baseRadius
        }
        val canopyRadius = maxOf(targetRadius, minSafeRadius).coerceAtMost(maxFitRadius)

        // Keep the original petals exactly where they were: the new radius only grows outward.
        // When the screen forces a smaller fan, scale the whole two-ring geometry uniformly.
        val scale = (canopyRadius / targetRadius).coerceAtLeast(0f)
        val baseRingRadius = if (hasCustomRing) {
            (baseRadius * scale).coerceAtMost(canopyRadius)
        } else {
            canopyRadius
        }
        val centerRadius = (baseRadius * scale * CENTER_ZONE_RATIO)
            .coerceAtMost(baseRingRadius)
        val ringGapPx = if (hasCustomRing) ringGap * scale else 0f

        val minCx = canopyRadius + margin
        val maxCx = (viewWidth - canopyRadius - margin).coerceAtLeast(minCx)
        val domeCx = btnCx.coerceIn(minCx, maxCx)
        val domeCy = btnTop - (dp(4f) + (dp(20f) - dp(4f)) * p)

        return StreamlinedCanopyLayout(
            domeCx = domeCx,
            domeCy = domeCy,
            canopyRadius = canopyRadius,
            centerRadius = centerRadius,
            baseRingRadius = baseRingRadius,
            ringGapPx = ringGapPx,
        )
    }

    /**
     * Resolves downward model-management pills directly inside an extension matching the pressed
     * mic button's width (`[btnLeft, btnRight]`). Stacks vertically when ample space exists below
     * the mic row (expanded panel), or lays out side-by-side when compact (collapsed bar).
     */
    fun resolveTrayLayout(
        actions: List<DragAppAction>,
        btnLeft: Float,
        btnRight: Float,
        btnBottom: Float,
        maxBottom: Float,
        density: Float,
    ): StreamlinedTrayLayout {
        val dp = { value: Float -> value * density }
        val availableBelow = (maxBottom - btnBottom).coerceAtLeast(0f)
        if (actions.isEmpty() || availableBelow < dp(22f)) {
            return StreamlinedTrayLayout(
                bottomExtensionPx = 0f,
                activationY = btnBottom,
                isVerticalStack = false,
                chips = emptyList(),
            )
        }

        val btnWidth = (btnRight - btnLeft).coerceAtLeast(1f)
        val padH = dp(6f).coerceAtMost((btnWidth * 0.14f).coerceAtLeast(dp(2f)))
        val padTop = dp(2f)
        val padBottom = dp(6f)
        val gap = dp(5f)
        val innerLeft = btnLeft + padH
        val innerRight = (btnRight - padH).coerceAtLeast(innerLeft + dp(12f))
        val useVerticalStack = actions.size > 1 && availableBelow >= dp(78f)

        return if (useVerticalStack) {
            val desiredExt = padTop + dp(32f) * actions.size + gap * (actions.size - 1) + padBottom
            val bottomExt = desiredExt.coerceAtMost(availableBelow)
            val pillH = ((bottomExt - padTop - padBottom - gap * (actions.size - 1)) / actions.size)
                .coerceAtLeast(dp(18f))
            var y = btnBottom + padTop
            val targetBottom = btnBottom + bottomExt - padBottom
            val chips = actions.mapIndexed { index, action ->
                val chipBottom = if (index == actions.lastIndex) {
                    targetBottom.coerceAtLeast(y + dp(14f))
                } else {
                    y + pillH
                }
                val chip = StreamlinedTrayChip(
                    action = action,
                    left = innerLeft,
                    top = y,
                    right = innerRight,
                    bottom = chipBottom,
                )
                y = chipBottom + gap
                chip
            }
            StreamlinedTrayLayout(
                bottomExtensionPx = bottomExt,
                activationY = btnBottom,
                isVerticalStack = true,
                chips = chips,
            )
        } else {
            val bottomExt = dp(44f).coerceAtMost(availableBelow)
            val chipTop = btnBottom + padTop
            val chipBottom = (btnBottom + bottomExt - padBottom).coerceAtLeast(chipTop + dp(16f))
            val availableW = (innerRight - innerLeft).coerceAtLeast(dp(1f))
            val chipW = (availableW - gap * (actions.size - 1)) / actions.size
            var x = innerLeft
            val chips = actions.mapIndexed { index, action ->
                val chipRight = if (index == actions.lastIndex) innerRight else x + chipW
                val chip = StreamlinedTrayChip(
                    action = action,
                    left = x,
                    top = chipTop,
                    right = chipRight,
                    bottom = chipBottom,
                )
                x = chipRight + gap
                chip
            }
            StreamlinedTrayLayout(
                bottomExtensionPx = bottomExt,
                activationY = btnBottom,
                isVerticalStack = false,
                chips = chips,
            )
        }
    }

    /** Selects the downward tray action at pointer `(x, y)`, or `null` when above [StreamlinedTrayLayout.activationY]. */
    fun selectTrayAction(
        layout: StreamlinedTrayLayout,
        x: Float,
        y: Float,
    ): DragAppAction? {
        if (layout.chips.isEmpty() || y < layout.activationY) return null
        return if (layout.isVerticalStack) {
            layout.chips.minByOrNull { abs((it.top + it.bottom) * 0.5f - y) }?.action
        } else {
            layout.chips.minByOrNull { abs((it.left + it.right) * 0.5f - x) }?.action
        }
    }
}
