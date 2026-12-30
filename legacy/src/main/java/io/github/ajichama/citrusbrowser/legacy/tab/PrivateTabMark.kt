/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
 * CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */

package io.github.ajichama.citrusbrowser.legacy.tab

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import io.github.ajichama.citrusbrowser.legacy.R
import kotlin.math.roundToInt

/**
 * プライベートタブの題・URL の前に付ける印（#15）。
 * 絵文字は文字の色に従わず、暗いテーマで背景に沈むので、同じ幅のアイコンを文字の色で描く（#68）。
 * 中身の文字は絵文字のままなので、読み上げは変わらない。
 */
object PrivateTabMark {
    private const val MARK = "🕶"

    @JvmStatic
    fun prepend(context: Context, text: CharSequence): CharSequence {
        val icon = context.getDrawable(R.drawable.ic_private_tab_white_24dp)?.mutate() ?: return "$MARK $text"
        return SpannableString("$MARK $text").apply {
            setSpan(TextColorIconSpan(icon), 0, MARK.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** 置き換える文字と同じ幅で、アイコンをそのときの文字の色で描く。 */
    private class TextColorIconSpan(private val icon: Drawable) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int =
            paint.measureText(text.toString(), start, end).roundToInt()

        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val size = getSize(paint, text, start, end, null)
            val metrics = paint.fontMetrics
            val left = x.roundToInt()
            val upper = (y + (metrics.ascent + metrics.descent) / 2 - size / 2f).roundToInt()
            icon.setBounds(left, upper, left + size, upper + size)
            icon.setTint(paint.color)
            icon.draw(canvas)
        }
    }
}
