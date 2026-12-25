package com.malickabdullah.tessera.designs.light

import android.graphics.Path
import android.graphics.RectF

/** Line icons about 28 units high around (x, y), drawn with the kit's own stroke. */
enum class Icon {
    PHONE, EARBUDS, WATCH, KEYBOARD, PEN, GAMEPAD, MOUSE, OTHER, WIFI, BLUETOOTH, TORCH, BELL;

    fun LightKit.draw(x: Float, y: Float, color: Int) {
        fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float = 2.4f) = line(x + x0, y + y0, x + x1, y + y1, width, color)
        fun box(l: Float, t: Float, r: Float, b: Float, radius: Float, width: Float = 2.4f) =
            stroke(rounded(RectF(x + l, y + t, x + r, y + b), radius), width, color)
        fun path(build: Path.() -> Unit, width: Float = 3f) = stroke(Path().apply(build), width, color)
        when (this@Icon) {
            PHONE -> {
                box(-8f, -13f, 8f, 13f, 4f)
                line(-2f, 8f, 2f, 8f, 2f)
            }
            EARBUDS -> {
                stroke(circle(x - 7, y - 6, 5f), 2.4f, color)
                stroke(circle(x + 7, y - 6, 5f), 2.4f, color)
                line(-7f, -1f, -7f, 11f)
                line(7f, -1f, 7f, 11f)
            }
            WATCH -> {
                box(-9f, -9f, 9f, 9f, 5f)
                line(-5f, -13f, 5f, -13f)
                line(-5f, 13f, 5f, 13f)
            }
            KEYBOARD -> {
                box(-14f, -9f, 14f, 9f, 3f)
                for (i in -1..1) line(i * 7f, -3f, i * 7f, -3f, 2.8f)
                line(-6f, 4f, 6f, 4f)
            }
            PEN -> {
                line(-9f, 9f, 7f, -7f, 5f)
                line(-12f, 12f, -10f, 10f)
                line(10f, -10f, 11f, -11f, 5f)
            }
            GAMEPAD -> {
                box(-15f, -8f, 15f, 9f, 8f)
                line(-9f, 0.5f, -3f, 0.5f)
                line(-6f, -2.5f, -6f, 3.5f)
                line(7f, 0.5f, 7f, 0.5f, 3.6f)
            }
            MOUSE -> {
                box(-8f, -13f, 8f, 13f, 8f)
                line(0f, -8f, 0f, -3f)
            }
            OTHER -> {
                box(-10f, -10f, 10f, 10f, 4f)
                line(0f, 0f, 0f, 0f, 4f)
            }
            WIFI -> {
                for (r in floatArrayOf(24f, 15.5f, 7f)) {
                    path({ addArc(RectF(x - r, y + 11 - r, x + r, y + 11 + r), -140f, 100f) })
                }
                dot(x, y + 10, 2.6f, color)
            }
            BLUETOOTH -> path({
                moveTo(x - 8, y - 7); lineTo(x + 8, y + 7); lineTo(x, y + 15); lineTo(x, y - 15); lineTo(x + 8, y - 7); lineTo(x - 8, y + 7)
            })
            TORCH -> path({
                moveTo(x - 9, y - 14); lineTo(x + 9, y - 14); lineTo(x + 5, y - 2); lineTo(x + 5, y + 14)
                lineTo(x - 5, y + 14); lineTo(x - 5, y - 2); close()
            })
            BELL -> {
                path({
                    moveTo(x - 12, y + 7); quadTo(x - 8, y + 3, x - 8, y - 4)
                    arcTo(RectF(x - 8, y - 13, x + 8, y + 3), 180f, 180f)
                    quadTo(x + 8, y + 3, x + 12, y + 7); close()
                })
                line(-3f, 13f, 3f, 13f, 3f)
            }
        }
    }
}

fun LightKit.icon(icon: Icon, x: Float, y: Float, color: Int = ink) = with(icon) { draw(x, y, color) }
