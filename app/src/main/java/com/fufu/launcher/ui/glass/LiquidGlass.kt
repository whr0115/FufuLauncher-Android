/*
 * 实时液态玻璃（参考 MonetSU / ShizukuX 的 Kyant0 AndroidLiquidGlass 栈，Apache-2.0）。
 * 底栏/侧栏与卡片实时采样页面背景，做 vibrancy + blur + lens 折射、色散与按压形变；
 * API < 33 或用户开启「液态玻璃兼容模式」时退回经典高对比磨砂玻璃，避免个别机型闪黑/灰边。
 *
 * 关键布局约束（Android 16 / API 36 闪退根因）：
 * layerBackdrop 录制层内绝不能包含任何玻璃元素，否则采样时自引用递归，
 * RenderThread 栈溢出直接闪退；玻璃修饰符也只能挂在空 Box 上，内容作为兄弟层。
 */
package com.fufu.launcher.ui.glass

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.roundToInt

/** 页面背景录制层；所有玻璃组件采样这一层，绝不采样自身。 */
val LocalLiquidBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/** 是否启用 API 33+ 真折射（由 API 级别与兼容模式开关共同决定）。 */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/** 在页面根部创建背景录制层并提供给后代玻璃组件。 */
@Composable
fun ProvideLiquidBackdrop(
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    val active = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    CompositionLocalProvider(
        LocalLiquidBackdrop provides backdrop,
        LocalLiquidGlassEnabled provides active
    ) {
        content()
    }
}

/** 页面背景挂到录制层：玻璃才能折射到渐变与光晕。只能包纯背景，不能包玻璃。 */
@Composable
fun Modifier.asLiquidBackground(): Modifier {
    val backdrop = LocalLiquidBackdrop.current ?: return this
    return layerBackdrop(backdrop)
}

private fun DrawScope.drawPane(color: Color) {
    drawRect(color)
}

/**
 * 玻璃卡片表面：供 FufuCard 复用。
 * 真折射时保留低透明白面，确保深色文字高对比；兼容模式退化为经典渐变 + 细描边。
 */
@Composable
fun Modifier.liquidCardSurface(
    shape: Shape,
    fallbackBackground: Modifier,
    tintAlpha: Float = 0.10f
): Modifier {
    val backdrop = LocalLiquidBackdrop.current
    val enabled = LocalLiquidGlassEnabled.current
    return if (enabled && backdrop != null) {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(2f.dp.toPx())
                lens(12f.dp.toPx(), 24f.dp.toPx())
            },
            highlight = { Highlight.Default },
            shadow = { null },
            onDrawSurface = { drawPane(Color.White.copy(alpha = tintAlpha)) }
        )
    } else {
        this.then(fallbackBackground)
    }
}

/**
 * 横屏左侧液态玻璃导航栏：
 * 胶囊玻璃托盘（vibrancy + blur(8dp) + lens(24dp,24dp)）+
 * 随选中项上下滑动的 56dp 折射透镜（按压色散、放大到 78/56、边缘高光与内阴影）。
 * 支持点击与竖向拖动切换。
 */
@Composable
fun LiquidSideRail(
    backdrop: Backdrop,
    enabled: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    tabCount: Int,
    modifier: Modifier = Modifier,
    header: @Composable ColumnScope.() -> Unit,
    tabItem: @Composable ColumnScope.(Int) -> Unit
) {
    val anim = remember { Animatable(selectedIndex.toFloat()) }
    var pressed by remember { mutableStateOf(false) }
    val pressProgress = remember { Animatable(0f) }

    LaunchedEffect(selectedIndex) {
        anim.animateTo(selectedIndex.toFloat(), spring(Spring.DampingRatioNoBouncy, 380f))
    }
    LaunchedEffect(pressed) {
        pressProgress.animateTo(
            if (pressed) 1f else 0f,
            spring(dampingRatio = 0.5f, stiffness = 300f)
        )
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val density = LocalDensity.current
        val headerPx = with(density) { 78.dp.toPx() }
        val bottomInsetPx = with(density) { 10.dp.toPx() }
        val slotPx = (constraints.maxHeight - headerPx - bottomInsetPx) / tabCount.coerceAtLeast(1)
        val lensPx = with(density) { 56.dp.toPx() }
        val lensCenterPx = headerPx + (anim.value + 0.5f) * slotPx

        // ① 玻璃托盘：空 Box 承载玻璃修饰符，不包裹任何内容（避免裁剪与自引用）
        if (enabled) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { ContinuousCapsule },
                        effects = {
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx(), 24f.dp.toPx())
                        },
                        layerBlock = {
                            val scale = 1f + with(density) { 10.dp.toPx() } / size.width.coerceAtLeast(1f) * pressProgress.value
                            scaleX = scale
                            scaleY = scale
                        },
                        highlight = { Highlight.Default },
                        shadow = { Shadow(alpha = 0.22f) },
                        onDrawSurface = { drawPane(Color.White.copy(alpha = 0.10f)) }
                    )
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xD9FFFFFF), Color(0xB8FFFFFF))
                        )
                    )
            )
        }

        // ② 内容：托盘的兄弟节点，点击与竖向拖动切换
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tabCount, slotPx) {
                    var startY = 0f
                    var startIndex = selectedIndex
                    detectDragGestures(
                        onDragStart = { startY = it.y; startIndex = selectedIndex; pressed = true },
                        onDrag = { change, _ ->
                            change.consume()
                            val delta = (change.position.y - startY) / slotPx.coerceAtLeast(1f)
                            val target = (startIndex + delta.roundToInt()).coerceIn(0, tabCount - 1)
                            if (target != selectedIndex) onSelect(target)
                        },
                        onDragEnd = { pressed = false },
                        onDragCancel = { pressed = false }
                    )
                }
        ) {
            val col = this
            header()
            for (i in 0 until tabCount) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) { col.tabItem(i) }
            }
        }

        // ③ 滑动折射透镜：直接采样页面背景（不录制自身或托盘），杜绝自引用
        if (enabled) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(56.dp)
                    .graphicsLayer {
                        translationY = lensCenterPx - lensPx / 2f - with(density) { 4.dp.toPx() }
                        val p = pressProgress.value
                        val base = 1f + (78f / 56f - 1f) * p
                        scaleX = base
                        scaleY = base
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { ContinuousCapsule },
                        effects = {
                            val p = pressProgress.value
                            lens(
                                10f.dp.toPx() * p,
                                14f.dp.toPx() * p,
                                chromaticAberration = true
                            )
                        },
                        highlight = { Highlight.Default.copy(alpha = pressProgress.value) },
                        shadow = { Shadow(alpha = pressProgress.value) },
                        innerShadow = {
                            InnerShadow(radius = 8.dp * pressProgress.value, alpha = pressProgress.value)
                        },
                        onDrawSurface = {
                            val p = pressProgress.value
                            drawPane(Color(0x22EE6FB4).copy(alpha = 1f - p))
                            drawPane(Color.Black.copy(alpha = 0.03f * p))
                        }
                    )
            )
        }
    }
}

/** 兼容模式下的经典选中胶囊（真折射未启用时给出清晰选中态）。 */
@Composable
fun BoxScope.ClassicSelectionPill(selected: Boolean) {
    if (selected) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x33EE6FB4), Color(0x1FC86AD8))
                    )
                )
        )
    }
}
