package io.github.z1d0v.kawahari.dash.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/**
 * Zero-allocation, high-contrast top-down vector silhouette of a Kawasaki Ninja H2 SX SE
 * tuned for 6.1 px/mm JPEG clarity on both bright Day and dark Night TFT maps.
 * Drawn centered at (cx, cy), facing straight UP (heading-up navigation).
 */
internal class MiniH2SxIcon {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66000000
        style = Paint.Style.FILL
    }
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF14181E.toInt()
        style = Paint.Style.FILL
    }
    private val fairingDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0E151C.toInt()
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F8FC.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val limePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF79F247.toInt()
        style = Paint.Style.FILL
    }
    private val kawaDeepGreenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2FA82E.toInt()
        style = Paint.Style.FILL
    }
    private val screenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF283A4B.toInt()
        style = Paint.Style.FILL
    }
    private val headlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val tailLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF3B24.toInt()
        style = Paint.Style.FILL
    }
    private val helmetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A242E.toInt()
        style = Paint.Style.FILL
    }
    private val helmetAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF79F247.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
        strokeCap = Paint.Cap.ROUND
    }

    private val bodyPath = Path()
    private val beamPath = Path()
    private val accentPath = Path()
    private val rect = RectF()
    private var cachedBeamCy = Float.NaN

    fun draw(canvas: Canvas, cx: Float, cy: Float, scale: Float = 1.0f) {
        canvas.save()
        canvas.translate(cx, cy)
        if (scale != 1.0f) canvas.scale(scale, scale)

        // 1. Subtle forward LED headlamp glow cone
        if (cachedBeamCy != 0f) {
            beamPaint.shader = LinearGradient(
                0f, -24f, 0f, -54f,
                0x55E8FFE0, 0x00E8FFE0,
                Shader.TileMode.CLAMP,
            )
            cachedBeamCy = 0f
        }
        beamPath.reset()
        beamPath.moveTo(-6f, -24f)
        beamPath.lineTo(-18f, -54f)
        beamPath.lineTo(18f, -54f)
        beamPath.lineTo(6f, -24f)
        beamPath.close()
        canvas.drawPath(beamPath, beamPaint)

        // 2. Ground drop shadow (separates bike cleanly from day white & night dark roads)
        rect.set(-16f, -25f, 16f, 29f)
        canvas.drawOval(rect, shadowPaint)

        // 3. Front & rear wide sport-touring tires
        rect.set(-4.2f, -31f, 4.2f, -18f)
        canvas.drawRoundRect(rect, 3.5f, 3.5f, tirePaint)
        rect.set(-5.8f, 15f, 5.8f, 29f)
        canvas.drawRoundRect(rect, 4f, 4f, tirePaint)

        // 4. Swept-back H2 SX mirrors / aerodynamic winglets (left & right)
        accentPath.reset()
        // Left mirror stalk + pod
        accentPath.moveTo(-10f, -14f)
        accentPath.lineTo(-19.5f, -18.5f)
        accentPath.lineTo(-18.5f, -14.5f)
        accentPath.lineTo(-11f, -10.5f)
        accentPath.close()
        // Right mirror stalk + pod
        accentPath.moveTo(10f, -14f)
        accentPath.lineTo(19.5f, -18.5f)
        accentPath.lineTo(18.5f, -14.5f)
        accentPath.lineTo(11f, -10.5f)
        accentPath.close()
        canvas.drawPath(accentPath, rimPaint)
        canvas.drawPath(accentPath, fairingDarkPaint)

        // 5. Main sculpted Ninja H2 SX SE body silhouette (pointed ram-air nose -> wide fairing -> narrow waist -> sharp tail)
        bodyPath.reset()
        bodyPath.moveTo(0f, -29f)         // Sharp supercharged nose tip
        bodyPath.lineTo(7.5f, -22f)       // Right nose fairing
        bodyPath.lineTo(13.5f, -10f)      // Right fairing shoulder
        bodyPath.lineTo(11.5f, 1f)        // Sculpted tank edge
        bodyPath.lineTo(7.5f, 9f)         // Rider waist
        bodyPath.lineTo(8.5f, 17f)        // Sport-touring rear cowl hip
        bodyPath.lineTo(4.2f, 24.5f)      // Tail tip right
        bodyPath.lineTo(0f, 26f)          // Tail apex
        bodyPath.lineTo(-4.2f, 24.5f)     // Tail tip left
        bodyPath.lineTo(-8.5f, 17f)
        bodyPath.lineTo(-7.5f, 9f)
        bodyPath.lineTo(-11.5f, 1f)
        bodyPath.lineTo(-13.5f, -10f)
        bodyPath.lineTo(-7.5f, -22f)
        bodyPath.close()

        // High-contrast outer white rim first, then obsidian carbon fairing fill
        canvas.drawPath(bodyPath, rimPaint)
        canvas.drawPath(bodyPath, fairingDarkPaint)

        // 6. Signature Kawasaki Lime Green H2 SX SE nose & side fairing stripes
        accentPath.reset()
        // Left fairing lime blade
        accentPath.moveTo(-2.2f, -25.5f)
        accentPath.lineTo(-6.8f, -20.5f)
        accentPath.lineTo(-11.8f, -9.5f)
        accentPath.lineTo(-9.2f, -2.5f)
        accentPath.lineTo(-7.2f, -10f)
        accentPath.close()
        // Right fairing lime blade
        accentPath.moveTo(2.2f, -25.5f)
        accentPath.lineTo(6.8f, -20.5f)
        accentPath.lineTo(11.8f, -9.5f)
        accentPath.lineTo(9.2f, -2.5f)
        accentPath.lineTo(7.2f, -10f)
        accentPath.close()
        canvas.drawPath(accentPath, limePaint)

        // Deep Kawasaki green sculpted tank spine
        accentPath.reset()
        accentPath.moveTo(0f, -11f)
        accentPath.lineTo(6.5f, -5f)
        accentPath.lineTo(5.2f, 5f)
        accentPath.lineTo(-5.2f, 5f)
        accentPath.lineTo(-6.5f, -5f)
        accentPath.close()
        canvas.drawPath(accentPath, kawaDeepGreenPaint)

        // Tinted tall sport-touring windscreen
        accentPath.reset()
        accentPath.moveTo(0f, -22.5f)
        accentPath.lineTo(5.5f, -14.5f)
        accentPath.lineTo(0f, -11.5f)
        accentPath.lineTo(-5.5f, -14.5f)
        accentPath.close()
        canvas.drawPath(accentPath, screenPaint)

        // Twin LED headlights at the nose
        canvas.drawCircle(-3.2f, -24.5f, 1.8f, headlightPaint)
        canvas.drawCircle(3.2f, -24.5f, 1.8f, headlightPaint)

        // Tail lime blades + crisp red LED taillight
        accentPath.reset()
        accentPath.moveTo(-6.5f, 15.5f)
        accentPath.lineTo(-3.2f, 22.8f)
        accentPath.lineTo(-2.0f, 16.5f)
        accentPath.close()
        accentPath.moveTo(6.5f, 15.5f)
        accentPath.lineTo(3.2f, 22.8f)
        accentPath.lineTo(2.0f, 16.5f)
        accentPath.close()
        canvas.drawPath(accentPath, limePaint)

        rect.set(-3.2f, 22.5f, 3.2f, 25.0f)
        canvas.drawRoundRect(rect, 1.2f, 1.2f, tailLightPaint)

        // 7. Compact tucked rider helmet silhouette with subtle lime visor stripe
        canvas.drawCircle(0f, 5.5f, 5.6f, helmetPaint)
        canvas.drawArc(-4.2f, 1.3f, 4.2f, 9.7f, 215f, 110f, false, helmetAccentPaint)

        canvas.restore()
    }
}
