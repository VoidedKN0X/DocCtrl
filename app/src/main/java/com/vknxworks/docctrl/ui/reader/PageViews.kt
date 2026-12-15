package com.vknxworks.docctrl.ui.reader

import android.graphics.Bitmap
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vknxworks.docctrl.data.doc.PageRect
import com.vknxworks.docctrl.data.doc.PagedDoc
import com.vknxworks.docctrl.data.settings.PageColours
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Pages already drawn, by document, page and width; at most an eighth of the app's memory. */
object PageCache {
    private val max = (Runtime.getRuntime().maxMemory() / 8).toInt()
    private val cache = object : LruCache<String, Bitmap>(max) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, b: Bitmap) { cache.put(key, b) }
    fun clear() = cache.evictAll()

    /** The widest picture of a page drawn whole; beyond this only the part on screen is drawn sharp. */
    const val MAX_BASE = 2048
}

/** The page colours as a filter over the page: night (inverted with hues kept) or sepia. */
fun pageFilter(c: PageColours, appDark: Boolean): ColorFilter? = when {
    c == PageColours.NIGHT || (c == PageColours.AUTO && appDark) -> NIGHT
    c == PageColours.SEPIA -> SEPIA
    else -> null
}

private val NIGHT: ColorFilter by lazy {
    // Inverted, then turned half way round the colour wheel: black text on white becomes light on dark, but a red
    // stays red. Pure white becomes a deep grey instead of black, easier on the eyes.
    val invert = ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))
    val hue = ColorMatrix().apply {
        // Hue rotation by 180 degrees (luminance kept).
        val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
        val cos = -1f
        set(0, 0, lr + cos * (1 - lr)); set(0, 1, lg + cos * (-lg)); set(0, 2, lb + cos * (-lb))
        set(1, 0, lr + cos * (-lr)); set(1, 1, lg + cos * (1 - lg)); set(1, 2, lb + cos * (-lb))
        set(2, 0, lr + cos * (-lr)); set(2, 1, lg + cos * (-lg)); set(2, 2, lb + cos * (1 - lb))
    }
    val dim = ColorMatrix(floatArrayOf(0.82f, 0f, 0f, 0f, 30f, 0f, 0.82f, 0f, 0f, 30f, 0f, 0f, 0.82f, 0f, 33f, 0f, 0f, 0f, 1f, 0f))
    hue.timesAssign(invert)
    dim.timesAssign(hue)
    ColorFilter.colorMatrix(dim)
}

private val SEPIA: ColorFilter by lazy {
    // Brightness mapped from dark brown ink (#5B4636) to warm paper (#F4ECD8).
    val ink = floatArrayOf(0x5B.toFloat(), 0x46.toFloat(), 0x36.toFloat())
    val paper = floatArrayOf(0xF4.toFloat(), 0xEC.toFloat(), 0xD8.toFloat())
    val m = FloatArray(20)
    for (c in 0 until 3) {
        val k = (paper[c] - ink[c]) / 255f
        m[c * 5] = 0.299f * k; m[c * 5 + 1] = 0.587f * k; m[c * 5 + 2] = 0.114f * k; m[c * 5 + 4] = ink[c]
    }
    m[18] = 1f
    ColorFilter.colorMatrix(ColorMatrix(m))
}

/** The paper behind a page while it's being drawn, in the page colours. */
fun paperColor(filter: ColorFilter?): Color = when (filter) {
    null -> Color.White
    SEPIA -> Color(0xFFF4ECD8)
    else -> Color(0xFF1E1E21)
}

/** Highlights on a page: search matches, the current match and the selection. */
data class Marks(val hits: List<PageRect> = emptyList(), val current: List<PageRect> = emptyList(), val selection: List<PageRect> = emptyList())

/**
 * One page at [w] x [h] pixels on screen (after rotation by [quarter] turns). The whole page is drawn at up to
 * [PageCache.MAX_BASE] pixels wide; when zoomed in further, the part of the page on screen ([viewport], in root
 * coordinates) is drawn again sharp on top. [content] draws over the page in unrotated page pixels.
 */
@Composable
fun PageView(
    doc: PagedDoc,
    docKey: String,
    index: Int,
    w: Int,
    h: Int,
    quarter: Int,
    filter: ColorFilter?,
    version: Int,
    viewport: Rect?,
    settled: Boolean,
    marks: Marks,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable (scale: Float) -> Unit = {},
) {
    val density = LocalDensity.current
    val (pw, ph) = doc.pageSize(index)
    // Unrotated size on screen.
    val sideways = quarter % 2 == 1
    val uw = if (sideways) h else w
    val uh = if (sideways) w else h
    val scale = uw / pw
    // The whole page at most MAX_BASE wide, in steps of 128 pixels so small zoom changes don't draw again.
    val baseW = (minOf(uw, PageCache.MAX_BASE) + 127) / 128 * 128
    val baseH = (baseW * ph / pw).roundToInt().coerceAtLeast(1)
    val key = "$docKey:$index:$baseW:$version"
    var base by remember(docKey, index) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(key, settled) {
        PageCache.get(key)?.let { base = it; return@LaunchedEffect }
        if (base != null && !settled) return@LaunchedEffect
        // While zooming, the old picture stretches; it's drawn again once the fingers stop.
        if (base != null) delay(60)
        val b = doc.render(index, baseW, baseH) ?: return@LaunchedEffect
        PageCache.put(key, b)
        base = b
    }
    // The sharp part on screen when the page is shown bigger than its whole picture.
    var detail by remember(docKey, index) { mutableStateOf<Pair<android.graphics.Rect, Bitmap>?>(null) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val wantDetail = settled && quarter == 0 && uw > baseW * 1.25f && viewport != null
    val visible = if (wantDetail) bounds?.let { b -> viewport.let { v -> b.intersect(v).takeIf { it.width > 0 && it.height > 0 }?.translate(-b.left, -b.top) } } else null
    val vis = visible?.let { android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
    LaunchedEffect(vis, uw, version) {
        if (vis == null || vis.isEmpty) { detail = null; return@LaunchedEffect }
        delay(120)
        val region = RectF(vis.left / scale, vis.top / scale, vis.right / scale, vis.bottom / scale)
        val b = doc.render(index, vis.width(), vis.height(), region) ?: return@LaunchedEffect
        detail = vis to b
    }
    Box(
        modifier
            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
            // Only pages zoomed past their whole picture need to know where they are (for the sharp part).
            .then(if (quarter == 0 && uw > baseW * 1.25f) Modifier.onGloballyPositioned { bounds = it.boundsInRoot() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .requiredSize(with(density) { uw.toDp() }, with(density) { uh.toDp() })
                .rotate(quarter * 90f)
                .background(paperColor(filter)),
        ) {
            base?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = filter) }
            detail?.let { (r, b) ->
                if (r == vis) {
                    Image(
                        b.asImageBitmap(), null,
                        Modifier.offset { IntOffset(r.left, r.top) }.size(with(density) { r.width().toDp() }, with(density) { r.height().toDp() }),
                        contentScale = ContentScale.FillBounds, colorFilter = filter,
                    )
                }
            }
            if (marks.hits.isNotEmpty() || marks.current.isNotEmpty() || marks.selection.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) {
                    fun draw(r: PageRect, c: Color, stroke: Boolean = false) {
                        val tl = Offset(r.left * scale, r.top * scale)
                        val sz = Size((r.right - r.left) * scale, (r.bottom - r.top) * scale)
                        if (stroke) drawRect(c, tl, sz, style = Stroke(2.dp.toPx())) else drawRect(c, tl, sz)
                    }
                    marks.hits.forEach { draw(it, Color(0x66FFD54F)) }
                    marks.current.forEach { draw(it, accent.copy(alpha = 0.45f)); draw(it, accent, stroke = true) }
                    marks.selection.forEach { draw(it, accent.copy(alpha = 0.35f)) }
                }
            }
            content(scale)
        }
    }
}

/** A point in a page's box on screen (unrotated pixels) as a point on the page, in points. */
fun toPagePoint(x: Float, y: Float, scale: Float): Pair<Float, Float> = (x / scale) to (y / scale)
