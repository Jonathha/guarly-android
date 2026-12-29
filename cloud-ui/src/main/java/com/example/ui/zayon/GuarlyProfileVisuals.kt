package com.example.ui.zayon

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The decorative vectors of Identidade Guarly; drawn in the Android hardware canvas.
 * No bitmap or WebView required. Paths are immutable and shared between instances.
 */
internal object GuarlyProfileVisuals {
    private data class Element(val path: Path, val fill: Boolean = false)
    private data class Glyph(val viewport: Float, val elements: List<Element>)
    private fun shape(fill: Boolean = false, draw: Path.() -> Unit) =
        Element(Path().apply(draw), fill)
    private fun circle(x: Float, y: Float, radius: Float, fill: Boolean = false) =
        Element(Path().apply { addCircle(x, y, radius, Path.Direction.CW) }, fill)
    private fun rect(x: Float, y: Float, w: Float, h: Float, radius: Float) =
        Element(Path().apply { addRoundRect(RectF(x, y, x+w, y+h), radius, radius, Path.Direction.CW) })
    private fun glyph(vararg elements: Element) = Glyph(24f, elements.toList())
    private val glyphs by lazy {
        mapOf(
            "g" to Glyph(56f, listOf(shape(true) {
                moveTo(28.0f, 4.0f)
                arcTo(4.059095f, 3.999927f, 52.059095f, 51.999927f, -90.141078f, 45.379063f, false)
                lineTo(38.1f, 18.1f)
                arcTo(13.907688f, 13.907688f, 42.192312f, 42.192312f, -44.713523f, -180.0f, false)
                lineTo(10.9f, 45.0f)
                arcTo(3.840543f, 3.99947f, 51.840543f, 51.99947f, 134.898736f, 135.481943f, false)
                close()
                moveTo(29.0f, 28.0f)
                lineTo(52.0f, 28.0f)
                cubicTo(52.0f, 41.2f, 41.3f, 52.0f, 28.0f, 52.0f)
                cubicTo(22.6f, 52.0f, 17.6f, 50.3f, 13.7f, 47.3f)
                lineTo(20.9f, 40.1f)
                cubicTo(23.0f, 41.3f, 25.4f, 42.0f, 28.0f, 42.0f)
                cubicTo(33.4f, 42.0f, 38.2f, 38.9f, 40.5f, 34.5f)
                lineTo(29.0f, 34.5f)
                lineTo(29.0f, 28.0f)
                close()
            })),
            "orbit" to glyph(circle(12f, 12f, 8f), Element(Path().apply {
                addOval(RectF(1f, 7.5f, 23f, 16.5f), Path.Direction.CW)
                transform(Matrix().apply { setRotate(-35f, 12f, 12f) })
            }), circle(17.5f, 5.4f, 1.7f, true)),
            "signalmark" to glyph(shape { moveTo(3.0f, 19.0f); lineTo(12.0f, 3.0f); lineTo(21.0f, 19.0f); lineTo(16.8f, 19.0f); lineTo(12.0f, 10.0f); lineTo(7.2f, 19.0f); lineTo(3.0f, 19.0f); close() }, shape(true) { moveTo(10.1f, 17.5f); lineTo(13.9f, 17.5f); lineTo(12.0f, 21.0f); lineTo(10.1f, 17.5f); close() }),
            "settings" to glyph(shape {
                moveTo(10.0f, 3.0f)
                lineTo(14.0f, 3.0f)
                lineTo(14.7f, 5.6f)
                lineTo(16.7f, 6.5f)
                lineTo(19.1f, 5.3f)
                lineTo(21.1f, 8.8f)
                lineTo(19.4f, 10.7f)
                lineTo(19.4f, 13.3f)
                lineTo(21.1f, 15.2f)
                lineTo(19.1f, 18.7f)
                lineTo(16.7f, 17.5f)
                lineTo(14.7f, 18.4f)
                lineTo(14.0f, 21.0f)
                lineTo(10.0f, 21.0f)
                lineTo(9.3f, 18.4f)
                lineTo(7.3f, 17.5f)
                lineTo(4.9f, 18.7f)
                lineTo(2.9f, 15.2f)
                lineTo(4.6f, 13.3f)
                lineTo(4.6f, 10.7f)
                lineTo(2.9f, 8.8f)
                lineTo(4.9f, 5.3f)
                lineTo(7.3f, 6.5f)
                lineTo(9.3f, 5.6f)
                lineTo(10.0f, 3.0f)
                close()
            }, circle(12f,12f,3.1f)),
            "pen" to glyph(shape {
                moveTo(13.5f, 6.5f)
                lineTo(17.5f, 10.5f)
                moveTo(4.0f, 20.0f)
                lineTo(5.0f, 16.0f)
                lineTo(17.0f, 4.0f)
                lineTo(20.0f, 7.0f)
                lineTo(8.0f, 19.0f)
                lineTo(4.0f, 20.0f)
                close()
            }, shape { moveTo(13.0f, 20.0f); lineTo(20.0f, 20.0f) }),
            "copy" to glyph(rect(8f,8f,12f,12f,2f), shape {
                moveTo(16.0f, 8.0f)
                lineTo(16.0f, 6.0f)
                arcTo(12.0f, 4.0f, 16.0f, 8.0f, 0.0f, -90.0f, false)
                lineTo(6.0f, 4.0f)
                arcTo(4.0f, 4.0f, 8.0f, 8.0f, -90.0f, -90.0f, false)
                lineTo(4.0f, 14.0f)
                arcTo(4.0f, 12.0f, 8.0f, 16.0f, 180.0f, -90.0f, false)
                lineTo(8.0f, 16.0f)
            }),
            "spark" to glyph(shape {
                moveTo(12.0f, 2.5f)
                lineTo(14.5f, 9.0f)
                lineTo(21.5f, 12.0f)
                lineTo(14.5f, 14.7f)
                lineTo(12.0f, 21.5f)
                lineTo(9.5f, 14.7f)
                lineTo(2.5f, 12.0f)
                lineTo(9.5f, 9.0f)
                lineTo(12.0f, 2.5f)
                close()
            }, shape {
                moveTo(19.0f, 2.0f)
                lineTo(19.5f, 4.0f)
                lineTo(22.0f, 5.0f)
                lineTo(19.5f, 5.8f)
                lineTo(19.0f, 8.0f)
                lineTo(18.2f, 5.8f)
                lineTo(16.0f, 5.0f)
                lineTo(18.2f, 4.0f)
                lineTo(19.0f, 2.0f)
                close()
            }),
            "target" to glyph(circle(12f,12f,9f), circle(12f,12f,5f), shape {
                moveTo(12.0f, 3.0f)
                lineTo(12.0f, 6.0f)
                moveTo(12.0f, 18.0f)
                lineTo(12.0f, 21.0f)
                moveTo(3.0f, 12.0f)
                lineTo(6.0f, 12.0f)
                moveTo(18.0f, 12.0f)
                lineTo(21.0f, 12.0f)
            }, circle(12f,12f,1f)),
            "flag" to glyph(shape {
                moveTo(5.0f, 22.0f)
                lineTo(5.0f, 3.0f)
                moveTo(5.0f, 4.0f)
                cubicTo(10.0f, 0.0f, 14.0f, 8.0f, 19.0f, 4.0f)
                lineTo(19.0f, 15.0f)
                cubicTo(14.0f, 19.0f, 10.0f, 11.0f, 5.0f, 15.0f)
            }),
            "chev" to glyph(shape { moveTo(9.0f, 6.0f); lineTo(15.0f, 12.0f); lineTo(9.0f, 18.0f) }),
            "phone" to glyph(rect(6f,2f,12f,20f,2.5f), shape { moveTo(10.0f, 5.0f); lineTo(14.0f, 5.0f); moveTo(11.0f, 19.0f); lineTo(13.0f, 19.0f) }),
            "shield" to glyph(shape {
                moveTo(12.0f, 3.0f)
                lineTo(4.0f, 6.0f)
                lineTo(4.0f, 12.0f)
                cubicTo(4.0f, 16.5f, 7.5f, 19.4f, 12.0f, 21.0f)
                cubicTo(16.5f, 19.4f, 20.0f, 16.5f, 20.0f, 12.0f)
                lineTo(20.0f, 6.0f)
                lineTo(12.0f, 3.0f)
                close()
            }, shape { moveTo(9.0f, 12.0f); lineTo(11.0f, 14.0f); lineTo(15.0f, 10.0f) }),
            "support" to glyph(shape {
                moveTo(4.0f, 13.0f)
                arcTo(4.0f, 5.0f, 20.0f, 21.0f, 180.0f, 180.0f, false)
                lineTo(20.0f, 16.0f)
                arcTo(16.0f, 14.0f, 20.0f, 18.0f, 0.0f, 90.0f, false)
                lineTo(16.0f, 18.0f)
                lineTo(16.0f, 12.0f)
                lineTo(20.0f, 12.0f)
                moveTo(4.0f, 12.0f)
                lineTo(8.0f, 12.0f)
                lineTo(8.0f, 18.0f)
                lineTo(6.0f, 18.0f)
                arcTo(4.0f, 14.0f, 8.0f, 18.0f, 90.0f, 90.0f, false)
                lineTo(4.0f, 12.0f)
                close()
            }, shape { moveTo(16.0f, 18.0f); lineTo(16.0f, 19.5f); cubicTo(16.0f, 20.5f, 14.8f, 21.0f, 14.0f, 21.0f); lineTo(12.0f, 21.0f) }),
            "check" to glyph(shape { moveTo(5.0f, 12.0f); lineTo(9.0f, 16.0f); lineTo(19.0f, 6.0f) }),
            "close" to glyph(shape { moveTo(6.0f, 6.0f); lineTo(18.0f, 18.0f); moveTo(18.0f, 6.0f); lineTo(6.0f, 18.0f) }),
        )
    }

    /** Draw without allocating a path or a Paint per element on every animation frame. */
    internal fun drawIcon(canvas: Canvas, name: String, color: Int, left: Float, top: Float,
                          size: Float, paint: Paint, stroke: Float = 1.8f,
                          colorFilter: ColorFilter? = null, glowPx: Float = 0f) {
        if (size <= 0f) return
        val glyph = glyphs[name] ?: return
        val save = canvas.save()
        canvas.translate(left, top)
        canvas.scale(size / glyph.viewport, size / glyph.viewport)
        paint.shader = null
        paint.color = color
        paint.colorFilter = colorFilter
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = stroke
        // Since API 28 Android also supports hardware shadows for non-text geometry.
        if (glowPx > 0f && Build.VERSION.SDK_INT >= 28) {
            paint.setShadowLayer(glowPx * glyph.viewport / size, 0f, 0f, alpha(color,.25f))
        }
        glyph.elements.forEach {
            paint.style = if (it.fill) Paint.Style.FILL else Paint.Style.STROKE
            canvas.drawPath(it.path, paint)
        }
        paint.style = Paint.Style.FILL
        paint.clearShadowLayer()
        paint.colorFilter = null
        canvas.restoreToCount(save)
    }

    fun icon(context: Context, name: String, color: Int, sizeDp: Int = 22): ImageView =
        ImageView(context).apply {
            layoutParams = ViewGroup.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(iconDrawable(name, color))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    fun iconDrawable(name: String, color: Int): Drawable = object : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var opacity = 255
        private var filter: ColorFilter? = null
        override fun draw(canvas: Canvas) {
            val size = min(bounds.width(), bounds.height()).toFloat()
            val a = Color.alpha(color) * opacity / 255
            drawIcon(canvas, name, (color and 0xFFFFFF) or (a shl 24),
                bounds.exactCenterX() - size / 2, bounds.exactCenterY() - size / 2, size, paint,
                colorFilter = filter)
        }
        override fun getIntrinsicWidth() = if (name == "g") 56 else 24
        override fun getIntrinsicHeight() = intrinsicWidth
        override fun setAlpha(alpha: Int) { opacity = alpha; invalidateSelf() }
        override fun getAlpha() = opacity
        override fun setColorFilter(colorFilter: ColorFilter?) { filter = colorFilter; invalidateSelf() }
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    fun avatar(context: Context, accent: Int, symbol: String, frame: String,
               medal: String?, sizeDp: Int = 84): GuarlyProfileAvatar =
        GuarlyProfileAvatar(context, sizeDp).apply { update(accent, symbol, frame, medal) }

    fun avatar(context: Context, style: GuarlyIdentityStyle, sizeDp: Int = 84): GuarlyProfileAvatar =
        GuarlyProfileAvatar(context, sizeDp).apply { update(style) }

    fun emblem(context: Context, name: String, accent: Int): View =
        EmblemView(context, name, accent)

    fun emblem(context: Context, medal: IdentityMedal, accent: Int): View =
        emblem(context, medalKey(medal), accent)

    fun frameSymbol(context: Context, frame: String, color: Int): View =
        FrameSymbolView(context, frame, color)

    fun frameSymbol(context: Context, frame: IdentityFrame, color: Int): View =
        frameSymbol(context, frameKey(frame), color)

    fun identityBackground(accent: Int, density: Float, light: Boolean = false): Drawable =
        IdentityBackground(accent, density, light)

    internal fun symbolKey(symbol: IdentityAvatar): String = symbol.glyph
    internal fun frameKey(frame: IdentityFrame): String = frame.glyph
    internal fun medalKey(medal: IdentityMedal): String = medal.glyph
    internal fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()
    internal fun alpha(color: Int, opacity: Float): Int =
        (color and 0xFFFFFF) or ((Color.alpha(color) * opacity).roundToInt() shl 24)

    private class EmblemView(context: Context, private val name: String, private val accent: Int) :
        View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val density = resources.displayMetrics.density
        init {
            val size = dp(context, 46)
            layoutParams = ViewGroup.LayoutParams(size, size)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        override fun onMeasure(w: Int, h: Int) =
            setMeasuredDimension(resolveSize(dp(context, 46), w), resolveSize(dp(context, 46), h))
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            path.reset()
            path.moveTo(w * .22f, 0f)
            path.lineTo(w * .78f, 0f)
            path.lineTo(w.toFloat(), h * .25f)
            path.lineTo(w.toFloat(), h * .75f)
            path.lineTo(w * .78f, h.toFloat())
            path.lineTo(w * .22f, h.toFloat())
            path.lineTo(0f, h * .75f)
            path.lineTo(0f, h * .25f)
            path.close()
        }
        override fun onDraw(canvas: Canvas) {
            paint.color = when (name) {
                "target" -> 0xFF30283F.toInt()
                "flag" -> 0xFF40342A.toInt()
                else -> 0xFF243540.toInt()
            }
            canvas.drawPath(path, paint)
            val color = when (name) {
                "target" -> 0xFFC7B5ED.toInt()
                "flag" -> 0xFFE1BD86.toInt()
                else -> accent
            }
            val size = min(28f * density, min(width,height).toFloat())
            drawIcon(canvas, name, color, (width-size)/2, (height-size)/2, size, paint, 1.7f)
        }
    }

    private class FrameSymbolView(context: Context, private val frame: String, private val color: Int) :
        View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val d = resources.displayMetrics.density
        private val rect = RectF()
        init {
            val size = dp(context, 25)
            layoutParams = ViewGroup.LayoutParams(size, size)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        override fun onMeasure(w: Int, h: Int) =
            setMeasuredDimension(resolveSize(dp(context, 25), w), resolveSize(dp(context, 25), h))
        override fun onDraw(canvas: Canvas) {
            paint.color = color
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f * d
            val inset = paint.strokeWidth / 2
            rect.set(inset,inset,width-inset,height-inset)
            val radius = when (frame) {
                "circle" -> min(rect.width(),rect.height())/2
                "minimal" -> 3f*d
                else -> 8f*d
            }
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }

    private class IdentityBackground(private val accent: Int, private val d: Float, private val light: Boolean) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val clip = Path()
        private var base: Shader? = null
        private var glow: Shader? = null
        private var stripes: Shader? = null
        private var opacity = 255
        private var filter: ColorFilter? = null
        override fun onBoundsChange(b: android.graphics.Rect) {
            super.onBoundsChange(b)
            rect.set(b)
            if (rect.isEmpty) return
            clip.reset()
            clip.addRoundRect(rect, 23*d,23*d, Path.Direction.CW)
            // CSS linear-gradient(140deg) uses projected line length, not rectangle diagonal.
            val vx = .6427876f
            val vy = .76604444f
            val half = (rect.width()*vx + rect.height()*vy)/2
            base = LinearGradient(rect.centerX()-vx*half,rect.centerY()-vy*half,
                rect.centerX()+vx*half,rect.centerY()+vy*half,
                if (light) intArrayOf(0xFFF5F9FB.toInt(),0xFFE5EEF3.toInt(),0xFFE5EEF3.toInt())
                else intArrayOf(0xFF17252F.toInt(), 0xFF101820.toInt(), 0xFF101820.toInt()),
                floatArrayOf(0f,.72f,1f), Shader.TileMode.CLAMP)
            glow = RadialGradient(0f,0f,1f,
                intArrayOf(alpha(accent,.14f),alpha(accent,0f)),null,Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(max(1f, rect.width() * .85f), max(1f, rect.height() * .85f))
                    postTranslate(rect.right, rect.top)
                })
            }
            // Thin diagonal accents as in the reference, increasingly visible towards the bottom-right.
            val maskHalf = (rect.width()+rect.height())*.35355339f
            val maskProjection = .70710678f*maskHalf
            stripes = LinearGradient(rect.centerX()-maskProjection,rect.centerY()-maskProjection,
                rect.centerX()+maskProjection,rect.centerY()+maskProjection,
                intArrayOf(Color.TRANSPARENT,alpha(accent,.027f)), null, Shader.TileMode.CLAMP)
        }
        override fun draw(canvas: Canvas) {
            if (rect.isEmpty) return
            paint.color = Color.WHITE
            paint.colorFilter = filter
            paint.style = Paint.Style.FILL
            paint.alpha = opacity
            paint.shader = base
            canvas.drawRoundRect(rect, 23*d,23*d,paint)
            paint.shader = glow
            canvas.drawRoundRect(rect,23*d,23*d,paint)
            val count = canvas.save()
            canvas.clipPath(clip)
            paint.shader = stripes
            paint.strokeWidth = 1.6f*d
            val slant = .7002075f * rect.height()
            val step = 73.24649f*d
            var x = rect.left - slant + 38.4544f*d
            while (x < rect.right+slant) {
                canvas.drawLine(x+slant,rect.top,x,rect.bottom,paint)
                x += step
            }
            canvas.restoreToCount(count)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = d
            paint.color = alpha(accent, .28f * opacity/255f)
            rect.inset(d/2,d/2)
            canvas.drawRoundRect(rect,22.5f*d,22.5f*d,paint)
            rect.inset(-d/2,-d/2)
            paint.style = Paint.Style.FILL
            paint.colorFilter = null
        }
        override fun setAlpha(alpha: Int) { opacity = alpha; invalidateSelf() }
        override fun getAlpha() = opacity
        override fun setColorFilter(colorFilter: ColorFilter?) { filter = colorFilter; invalidateSelf() }
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}

/** One native, hardware-accelerated surface for the avatar, frame and optional pinned emblem. */
internal class GuarlyProfileAvatar(context: Context, private val sizeDp: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val outerRect = RectF()
    private val overflowDp = 4
    private var accent = 0xFF80DAEF.toInt()
    private var targetAccent = accent
    private var symbol = "g"
    private var frame = "default"
    private var medal: String? = null
    private var radiusDp = defaultRadius()
    private var glow: Shader? = null
    private var outside: Shader? = null
    private var animator: ValueAnimator? = null
    private var initialized = false

    init {
        val size = GuarlyProfileVisuals.dp(context, sizeDp + overflowDp * 2)
        layoutParams = ViewGroup.LayoutParams(size, size)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private fun defaultRadius() = if (sizeDp <= 64) 17f else 22f
    private fun targetRadius(frame: String) = when(frame) {
        "circle" -> sizeDp / 2f
        "minimal" -> 13f
        else -> defaultRadius()
    }
    fun update(style: GuarlyIdentityStyle) = update(style.accent,
        GuarlyProfileVisuals.symbolKey(style.avatar), GuarlyProfileVisuals.frameKey(style.frame),
        style.medal?.let(GuarlyProfileVisuals::medalKey))

    fun update(accent: Int, symbol: String, frame: String, medal: String?) {
        if (initialized && targetAccent == accent && this.symbol == symbol &&
            this.frame == frame && this.medal == medal) return
        val target = targetRadius(frame)
        val animate = initialized && isShown && isAttachedToWindow &&
            (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())
        initialized = true
        animator?.cancel()
        this.targetAccent = accent
        this.symbol = symbol
        this.frame = frame
        this.medal = medal
        if (animate && (this.accent != accent || radiusDp != target)) {
            val startAccent = this.accent
            val startRadius = radiusDp
            val colorEvaluator = ArgbEvaluator()
            animator = ValueAnimator.ofFloat(0f,1f).apply {
                duration = 250L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val f = (it.animatedValue as Float)
                    this@GuarlyProfileAvatar.accent = colorEvaluator.evaluate(f,startAccent,accent) as Int
                    radiusDp = startRadius + (target-startRadius)*f
                    rebuildShaders()
                    invalidate()
                }
                start()
            }
        } else {
            this.accent = accent
            radiusDp = target
            rebuildShaders()
            invalidate()
        }
    }
    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        accent = targetAccent
        radiusDp = targetRadius(frame)
        rebuildShaders()
        super.onDetachedFromWindow()
    }
    override fun onMeasure(w: Int, h: Int) {
        val size = GuarlyProfileVisuals.dp(context, sizeDp + overflowDp * 2)
        setMeasuredDimension(resolveSize(size,w),resolveSize(size,h))
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { rebuildShaders() }
    private fun rebuildShaders() {
        if (width <= 0 || height <= 0) return
        val side = min(min(width,height).toFloat()-overflowDp*2*d,sizeDp*d)
        if (side <= 0f) return
        val x = (width-side)/2
        val y = (height-side)/2
        outside = LinearGradient(x,y,x+side,y+side,
            intArrayOf(GuarlyProfileVisuals.alpha(accent,.23f),0xFF101923.toInt()),null,Shader.TileMode.CLAMP)
        glow = RadialGradient(x+side*.5f,y+side*.35f,max(1f,(side-12*d)*.57f),
            intArrayOf(GuarlyProfileVisuals.alpha(accent,.15f),Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
    }
    override fun onDraw(canvas: Canvas) {
        val side = min(min(width,height).toFloat()-overflowDp*2*d,sizeDp*d)
        if (side <= 0f) return
        val x = (width-side)/2
        val y = (height-side)/2
        val r = radiusDp*d
        rect.set(x+d/2,y+d/2,x+side-d/2,y+side-d/2)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF101923.toInt()
        paint.shader = null
        canvas.drawRoundRect(rect,r,r,paint)
        paint.shader = outside
        canvas.drawRoundRect(rect,r,r,paint)
        paint.shader = null
        if (frame != "minimal") {
            paint.color = 0xFF14212C.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3*d
            rect.inset(1.5f*d,1.5f*d)
            canvas.drawRoundRect(rect,max(0f,r-1.5f*d),max(0f,r-1.5f*d),paint)
            rect.inset(-1.5f*d,-1.5f*d)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d
        paint.color = GuarlyProfileVisuals.alpha(accent,.6f)
        canvas.drawRoundRect(rect,r,r,paint)
        rect.inset(5.5f*d,5.5f*d)
        val innerRadius = max(0f,r-5*d)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF0C151E.toInt()
        canvas.drawRoundRect(rect,innerRadius,innerRadius,paint)
        paint.shader = glow
        canvas.drawRoundRect(rect,innerRadius,innerRadius,paint)
        paint.shader = null
        val glyphSize = if (sizeDp <= 64) {
            if (symbol == "g") 44f else 35f
        } else {
            if (symbol == "g") 55f else 44f
        }
        val s = min(glyphSize*d, rect.width())
        GuarlyProfileVisuals.drawIcon(canvas,symbol,accent,x+(side-s)/2,y+(side-s)/2,s,paint,glowPx=7*d)

        if (frame == "default") {
            // The CSS 12dp pseudo-element plus 2dp border forms the small corner arc.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2*d
            paint.strokeCap = Paint.Cap.BUTT
            paint.color = accent
            outerRect.set(x+d,y+d,x+27*d,y+27*d)
            canvas.drawArc(outerRect,180f,90f,false,paint)
            outerRect.set(x+side-27*d,y+side-27*d,x+side-d,y+side-d)
            canvas.drawArc(outerRect,0f,90f,false,paint)
            paint.strokeCap = Paint.Cap.ROUND
        }
        medal?.let { badge ->
            paint.style = Paint.Style.FILL
            val bs = (if(sizeDp <= 64)24f else 27f)*d
            rect.set(x+side-bs+4*d,y+side-bs+4*d,x+side+4*d,y+side+4*d)
            paint.color = 0xFF15232C.toInt()
            canvas.drawRoundRect(rect,9*d,9*d,paint)
            rect.inset(3*d,3*d)
            paint.color = accent
            canvas.drawRoundRect(rect,6*d,6*d,paint)
            val bi = 14*d
            GuarlyProfileVisuals.drawIcon(canvas,badge,0xFF12212B.toInt(),
                rect.centerX()-bi/2,rect.centerY()-bi/2,bi,paint,2.2f)
        }
    }
}
