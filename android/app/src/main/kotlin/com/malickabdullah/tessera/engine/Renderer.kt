package com.malickabdullah.tessera.engine

import android.app.PendingIntent
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import com.malickabdullah.tessera.R
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.PhotoMath
import com.malickabdullah.tessera.designs.instrument.InstrumentPalette
import com.malickabdullah.tessera.designs.light.LightPalette
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object Renderer {
    /**
     * RemoteViews bitmaps cross a binder transaction and count against the
     * host's bitmap budget, so the backing bitmap is capped at this many
     * pixels; above it the ImageView upscales (fitXY) by a small factor.
     */
    const val MAX_PIXELS = 900_000

    /**
     * Bitmap pixels per dp for a widget of wDp x hDp on a screen of [density].
     * The main bitmap takes at most half of [budget] bytes, leaving the rest
     * for overlay frames.
     */
    fun bitmapScale(wDp: Float, hDp: Float, density: Float, budget: Long = Long.MAX_VALUE): Float =
        min(density, sqrt(min(MAX_PIXELS.toLong(), budget / 2 / 4).toFloat() / (wDp * hDp)))

    /** Bitmap bytes one widget update may carry on this device's screen. */
    fun budget(context: Context): Long =
        context.resources.displayMetrics.let { PhotoMath.remoteViewsBudget(it.widthPixels, it.heightPixels) }

    fun build(
        context: Context,
        design: WidgetDesign,
        style: Style,
        wDp: Float,
        hDp: Float,
        click: PendingIntent?,
        now: ZonedDateTime = ZonedDateTime.now(),
        data: Data = Data(context),
        budget: Long = budget(context),
        /** False draws only the phone's present theme, for a widget that is redrawn anyway before the theme can matter. */
        bothThemes: Boolean = true,
    ): RemoteViews {
        val density = context.resources.displayMetrics.density
        val views = RemoteViews(context.packageName, R.layout.widget_frame)
        val paired = bothThemes && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SceneInputs(context, design, style, data, now).followsTheme
        val scene = if (paired) {
            val share = budget / 2
            val scale = bitmapScale(wDp, hDp, density, share)
            // The launcher shows the one for its own theme, so a theme change needs no redraw.
            val (light, _) = draw(context, design, style, wDp, hDp, scale, now, data, share, night = false)
            val (dark, scene) = draw(context, design, style, wDp, hDp, scale, now, data, share, night = true)
            views.setIcon(R.id.bg, "setImageIcon", Icon.createWithBitmap(light), Icon.createWithBitmap(dark))
            scene
        } else {
            val (bitmap, scene) = draw(context, design, style, wDp, hDp, bitmapScale(wDp, hDp, density, budget), now, data, budget)
            views.setImageViewBitmap(R.id.bg, bitmap)
            scene
        }
        views.setContentDescription(R.id.bg, (listOf(design.name) + scene.texts.map { it.text }).joinToString(", "))
        views.removeAllViews(R.id.overlay)
        scene.overlays.forEachIndexed { i, it -> views.addInPlace(R.id.overlay, overlay(context, it, wDp, hDp, density, click), i) }
        scene.taps.forEachIndexed { i, tap -> views.addInPlace(R.id.overlay, zone(context, tap, wDp, hDp, density), scene.overlays.size + i) }
        if (click != null) views.setOnClickPendingIntent(R.id.root, click)
        return views
    }

    /** The widget's bitmap at [scale] px per dp, and the scene holding the overlays it declared. */
    fun draw(
        context: Context,
        design: WidgetDesign,
        style: Style,
        wDp: Float,
        hDp: Float,
        scale: Float,
        now: ZonedDateTime,
        data: Data,
        budget: Long,
        night: Boolean = context.night,
    ): Pair<Bitmap, Scene> {
        val bitmap = Bitmap.createBitmap(ceil(wDp * scale).toInt(), ceil(hDp * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        val inputs = SceneInputs(context, design, style, data, now, night)
        val themed = when (design.collection) {
            WidgetCollection.LIGHT -> LightPalette.of(inputs.night).applyTo(style)
            WidgetCollection.INSTRUMENT -> InstrumentPalette.of(inputs.night).applyTo(style)
            WidgetCollection.CLASSIC -> style
        }
        val scene = Scene(SceneInputs(context, design, themed, data, now, night), canvas, wDp, hDp, scale, budget)
        drawSurface(scene)
        design.draw(scene)
        return bitmap to scene
    }

    /**
     * Overlays fill the frame and are inset by padding. Each carries the
     * widget's click as well: a launcher dispatches a tap to the deepest view
     * under it, and the overlay views cover the root.
     */
    private fun overlay(context: Context, o: Overlay, wDp: Float, hDp: Float, density: Float, click: PendingIntent?): RemoteViews {
        // Rounded down, also when negative, so a view is never smaller than the box it was laid out for.
        val l = floor(o.rect.left * density).toInt()
        val t = floor(o.rect.top * density).toInt()
        val r = floor((wDp - o.rect.right) * density).toInt()
        val b = floor((hDp - o.rect.bottom) * density).toInt()
        val views = when (o) {
            is Overlay.Clock -> RemoteViews(context.packageName, if (o.caps) o.face.capsClockLayout else o.face.clockLayout).apply {
                setCharSequence(R.id.tc, "setFormat12Hour", o.format12)
                setCharSequence(R.id.tc, "setFormat24Hour", o.format24)
                if (o.zone != null) setString(R.id.tc, "setTimeZone", o.zone)
                setTextViewTextSize(R.id.tc, TypedValue.COMPLEX_UNIT_DIP, o.size)
                setTextColor(R.id.tc, o.color)
                setInt(R.id.tc, "setGravity", o.gravity)
                setViewPadding(R.id.tc, l, t, r, b)
            }
            is Overlay.Analog -> {
                // Hand tint is remotable from API 31; earlier hosts get the
                // prebuilt light or dark hands that best match the colour.
                val tintable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val layout = when {
                    tintable || luminance(o.hour) > 0.5f -> R.layout.ov_analog_light
                    else -> R.layout.ov_analog_dark
                }
                RemoteViews(context.packageName, layout).apply {
                    setViewPadding(R.id.analog_box, l, t, r, b)
                    if (tintable) {
                        setColorStateList(R.id.analog, "setHourHandTintList", ColorStateList.valueOf(o.hour))
                        setColorStateList(R.id.analog, "setMinuteHandTintList", ColorStateList.valueOf(o.minute))
                    }
                }
            }
            is Overlay.Flipper -> RemoteViews(context.packageName, R.layout.ov_flipper).apply {
                setViewPadding(R.id.flipper, l, t, r, b)
                setInt(R.id.flipper, "setFlipInterval", o.intervalMs)
                removeAllViews(R.id.flipper)
                o.frames.forEachIndexed { i, frame ->
                    addInPlace(R.id.flipper, RemoteViews(context.packageName, R.layout.ov_frame).apply { setImageViewBitmap(R.id.frame, frame) }, i)
                }
            }
        }
        val root = when (o) {
            is Overlay.Clock -> R.id.tc
            is Overlay.Analog -> R.id.analog_box
            is Overlay.Flipper -> R.id.flipper
        }
        if (click != null) views.setOnClickPendingIntent(root, click)
        return views
    }

    private fun zone(context: Context, tap: TapZone, wDp: Float, hDp: Float, density: Float) =
        RemoteViews(context.packageName, R.layout.ov_tap).apply {
            setViewPadding(
                R.id.tap_box,
                floor(tap.rect.left * density).toInt(), floor(tap.rect.top * density).toInt(),
                floor((wDp - tap.rect.right) * density).toInt(), floor((hDp - tap.rect.bottom) * density).toInt(),
            )
            setContentDescription(R.id.tap, tap.label)
            setOnClickPendingIntent(R.id.tap, tap.action)
        }

    /** Paints the style's surface, then clips so designs never draw outside the rounded corners. */
    private fun drawSurface(s: Scene) {
        val style = s.style
        val rect = RectF(0f, 0f, s.w, s.h)
        val path = s.card
        val bg = style.bg
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(bg.color, style.opacity) }
        when (bg.kind) {
            BgKind.TRANSPARENT -> Unit
            BgKind.SOLID, BgKind.DOTS, BgKind.GRAIN -> s.canvas.drawPath(path, paint)
            BgKind.GRADIENT -> {
                val a = Math.toRadians(bg.angle.toDouble())
                val dx = cos(a).toFloat() * s.w / 2f
                val dy = sin(a).toFloat() * s.h / 2f
                paint.shader = LinearGradient(
                    s.w / 2f - dx, s.h / 2f - dy, s.w / 2f + dx, s.h / 2f + dy,
                    withAlpha(bg.color, style.opacity), withAlpha(bg.color2, style.opacity), Shader.TileMode.CLAMP,
                )
                s.canvas.drawPath(path, paint)
            }
            BgKind.PHOTO -> {
                val id = checkNotNull(bg.photo) { "Photo background without a photo" }
                val jpeg = s.data.background(id)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
                val sample = BitmapFactory.Options().apply {
                    inSampleSize = PhotoMath.sampleSize(
                        bounds.outWidth, bounds.outHeight, ceil(s.w * s.bitmapScale).toInt(), ceil(s.h * s.bitmapScale).toInt(),
                    )
                }
                val photo = checkNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, sample)) { "Photo background $id is unreadable" }
                s.canvas.save()
                s.canvas.clipPath(path)
                val fit = maxOf(s.w / photo.width, s.h / photo.height)
                val m = Matrix().apply {
                    setScale(fit, fit)
                    postTranslate((s.w - photo.width * fit) / 2f, (s.h - photo.height * fit) / 2f)
                }
                s.canvas.drawBitmap(photo, m, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (style.opacity * 255).toInt() })
                // A fixed scrim keeps text legible on any photo.
                s.canvas.drawPath(path, Paint().apply { color = 0x33000000 })
                s.canvas.restore()
                photo.recycle()
            }
        }
        s.canvas.clipPath(path)
        when (bg.kind) {
            BgKind.DOTS -> s.dotGrid(rect, 7f, 0.8f, s.ink(0.09f))
            BgKind.GRAIN -> {
                val rng = Random(7)
                val speck = Paint()
                repeat((s.w * s.h / 9f).toInt()) {
                    speck.color = if (rng.nextBoolean()) s.ink(0.05f) else 0x0D000000
                    val x = rng.nextFloat() * s.w
                    val y = rng.nextFloat() * s.h
                    s.canvas.drawRect(x, y, x + 0.6f, y + 0.6f, speck)
                }
            }
            else -> Unit
        }
    }

    /**
     * Adds [child] as the [position]th view of [parent], which the caller has
     * emptied. From Android 12 the stable id lets the launcher keep the view it
     * already shows, so a running ViewFlipper stays on its frame across
     * redraws; earlier versions have no way to say so and restart it.
     */
    private fun RemoteViews.addInPlace(parent: Int, child: RemoteViews, position: Int) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) addStableView(parent, child, position) else addView(parent, child)
}
