package com.madhumangal.assist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View

/**
 * Native Android View rendering a smooth mirrored cloudy waveform matching [AudioWaveformVisualizer],
 * driven strictly by real microphone amplitude and dropping cleanly to idle when muted or stopped.
 */
internal class AssistantWaveformView(context: Context) : View(context) {

    private val sampleCount = 40
    private val samples = FloatArray(sampleCount) { IDLE_LEVEL }
    private var isActive = false
    private var isMuted = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * resources.displayMetrics.density
    }
    private val wavePath = Path()

    fun updateAudioState(amplitude: Float, isActive: Boolean, isMuted: Boolean) {
        this.isActive = isActive
        this.isMuted = isMuted
        val target = if (isActive && !isMuted) amplitude.coerceIn(IDLE_LEVEL, 1.0f) else IDLE_LEVEL
        for (i in 0 until sampleCount - 1) {
            samples[i] = samples[i + 1]
        }
        samples[sampleCount - 1] = if (isActive && !isMuted) {
            target
        } else {
            IDLE_LEVEL
        }
        if (!isActive || isMuted) {
            for (i in 0 until sampleCount) {
                samples[i] = IDLE_LEVEL
            }
        }
        invalidate()
    }

    internal fun currentPeakAmplitude(): Float = samples.maxOrNull() ?: IDLE_LEVEL

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val centerY = h / 2f
        val maxPeak = h * 0.44f
        val stepX = w / (sampleCount - 1).coerceAtLeast(1)

        wavePath.reset()
        wavePath.moveTo(0f, centerY - (samples[0] * maxPeak).coerceAtLeast(2f))
        for (i in 1 until sampleCount) {
            val prevX = (i - 1) * stepX
            val prevY = centerY - (samples[i - 1] * maxPeak).coerceAtLeast(2f)
            val currX = i * stepX
            val currY = centerY - (samples[i] * maxPeak).coerceAtLeast(2f)
            val midX = (prevX + currX) / 2f
            wavePath.quadTo(prevX, prevY, midX, (prevY + currY) / 2f)
        }
        val lastX = (sampleCount - 1) * stepX
        wavePath.lineTo(lastX, centerY + (samples[sampleCount - 1] * maxPeak).coerceAtLeast(2f))
        for (i in sampleCount - 2 downTo 0) {
            val nextX = (i + 1) * stepX
            val nextY = centerY + (samples[i + 1] * maxPeak).coerceAtLeast(2f)
            val currX = i * stepX
            val currY = centerY + (samples[i] * maxPeak).coerceAtLeast(2f)
            val midX = (nextX + currX) / 2f
            wavePath.quadTo(nextX, nextY, midX, (nextY + currY) / 2f)
        }
        wavePath.close()

        val activeLive = isActive && !isMuted
        fillPaint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                if (activeLive) Color.parseColor("#CC3B82F6") else if (isMuted) Color.parseColor("#44EF4444") else Color.parseColor("#33475569"),
                if (activeLive) Color.parseColor("#DD38BDF8") else if (isMuted) Color.parseColor("#44F59E0B") else Color.parseColor("#3364748B"),
                if (activeLive) Color.parseColor("#CC8B5CF6") else if (isMuted) Color.parseColor("#44EF4444") else Color.parseColor("#33475569")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(wavePath, fillPaint)

        strokePaint.color = when {
            activeLive -> Color.parseColor("#99FFFFFF")
            isMuted -> Color.parseColor("#88F59E0B")
            else -> Color.parseColor("#4494A3B8")
        }
        canvas.drawPath(wavePath, strokePaint)

        axisPaint.color = if (activeLive) Color.parseColor("#38FFFFFF") else Color.parseColor("#1FFFFFFF")
        canvas.drawLine(0f, centerY, w, centerY, axisPaint)
    }

    companion object {
        internal const val IDLE_LEVEL = 0.03f
    }
}
