package com.example.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.core.engine.GameId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ShareCardData(
    val gameId: GameId,
    val gameTitle: String,
    val headline: String,
    val winReason: String,
    val playersLine: String,
    val scoreLine: String,
    val seriesLine: String? = null,
    val primaryColorArgb: Int = 0xFFE2BE78.toInt(),
)

/**
 * Offscreen 1080×1350 PNG Shareable Match Result card generator & FileProvider share launcher.
 * Zero storage or internet permissions required.
 */
object ResultShareCardRenderer {
    const val CARD_WIDTH = 1080
    const val CARD_HEIGHT = 1350
    private const val DEVELOPER_CREDIT = "Developed by AHAMMED ULLAH NASIM"

    suspend fun renderAndShare(context: Context, data: ShareCardData): Boolean =
        withContext(Dispatchers.Default) {
            runCatching {
                val bitmap = renderCardBitmap(data)
                val outDir = File(context.cacheDir, "results").apply { mkdirs() }
                val outFile = File(outDir, "boardnest_result.png")
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                bitmap.recycle()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile,
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "${data.gameTitle} — ${data.headline}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, "Share result").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(chooser)
                }
                true
            }.getOrDefault(false)
        }

    fun renderCardBitmap(data: ShareCardData): Bitmap {
        val bmp = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        // Deep navy gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, CARD_HEIGHT.toFloat(),
                intArrayOf(0xFF131D27.toInt(), 0xFF0E151C.toInt(), 0xFF090E14.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // Outer gold hairline frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2BE78.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
            alpha = 170
        }
        c.drawRoundRect(RectF(48f, 48f, CARD_WIDTH - 48f, CARD_HEIGHT - 48f), 40f, 40f, framePaint)

        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF26323E.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        c.drawRoundRect(RectF(66f, 66f, CARD_WIDTH - 66f, CARD_HEIGHT - 66f), 32f, 32f, innerPaint)

        val centerX = CARD_WIDTH / 2f

        // Brand mark
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2BE78.toInt()
            textSize = 44f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        c.drawText("BOARDNEST", centerX, 168f, brandPaint)

        // Game title pill
        val pillRect = RectF(centerX - 220f, 206f, centerX + 220f, 268f)
        val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A2530.toInt() }
        c.drawRoundRect(pillRect, 31f, 31f, pillFill)
        c.drawRoundRect(pillRect, 31f, 31f, innerPaint)

        val gamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE6ECF2.toInt()
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(data.gameTitle, centerX, 248f, gamePaint)

        // Decorative geometric mini board emblem
        drawMiniBoardEmblem(c, data.gameId, centerX, 500f, 240f)

        // Headline
        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = data.primaryColorArgb
            textSize = 68f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(data.headline, centerX, 745f, headlinePaint)

        // Win reason
        if (data.winReason.isNotBlank()) {
            val reasonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF9BA7B4.toInt()
                textSize = 36f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            c.drawText(data.winReason, centerX, 815f, reasonPaint)
        }

        // Result detail card
        val cardRect = RectF(120f, 880f, CARD_WIDTH - 120f, 1135f)
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF141D26.toInt() }
        c.drawRoundRect(cardRect, 28f, 28f, cardBg)
        c.drawRoundRect(cardRect, 28f, 28f, innerPaint)

        val playersPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE6ECF2.toInt()
            textSize = 38f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(data.playersLine, centerX, 968f, playersPaint)

        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2BE78.toInt()
            textSize = 44f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(data.scoreLine, centerX, 1042f, scorePaint)

        if (!data.seriesLine.isNullOrBlank()) {
            val seriesPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF9BA7B4.toInt()
                textSize = 30f
                textAlign = Paint.Align.CENTER
            }
            c.drawText(data.seriesLine, centerX, 1098f, seriesPaint)
        }

        // Mandatory developer credit footer (no extra emails/links)
        val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6E7B88.toInt()
            textSize = 26f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
        }
        c.drawText(DEVELOPER_CREDIT, centerX, CARD_HEIGHT - 110f, creditPaint)

        return bmp
    }

    private fun drawMiniBoardEmblem(c: Canvas, gameId: GameId, cx: Float, cy: Float, size: Float) {
        val half = size / 2f
        val rect = RectF(cx - half, cy - half, cx + half, cy + half)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF141D26.toInt() }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2BE78.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 4f
            alpha = 180
        }
        c.drawRoundRect(rect, 32f, 32f, bg)
        c.drawRoundRect(rect, 32f, 32f, stroke)

        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        when (gameId) {
            GameId.LUDO -> {
                val colors = intArrayOf(0xFFE06C65.toInt(), 0xFF56B4E9.toInt(), 0xFF3CC17B.toInt(), 0xFFE2BE78.toInt())
                val pad = 28f
                val box = (size - pad * 3f) / 2f
                for (i in 0..3) {
                    val col = i % 2
                    val row = i / 2
                    val x = rect.left + pad + col * (box + pad)
                    val y = rect.top + pad + row * (box + pad)
                    p.color = colors[i]
                    c.drawRoundRect(RectF(x, y, x + box, y + box), 14f, 14f, p)
                }
            }
            GameId.CHESS -> {
                val sq = (size - 40f) / 4f
                for (r in 0..3) for (col in 0..3) {
                    p.color = if ((r + col) % 2 == 0) 0xFFD9C3A3.toInt() else 0xFF7B5738.toInt()
                    val x = rect.left + 20f + col * sq
                    val y = rect.top + 20f + r * sq
                    c.drawRect(x, y, x + sq, y + sq, p)
                }
            }
            GameId.SHOLO_GUTI -> {
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9C784E.toInt(); strokeWidth = 4f }
                val g = size - 56f
                val x0 = cx - g / 2f
                val y0 = cy - g / 2f
                c.drawLine(x0, y0, x0 + g, y0 + g, line)
                c.drawLine(x0 + g, y0, x0, y0 + g, line)
                c.drawLine(cx, y0, cx, y0 + g, line)
                c.drawLine(x0, cy, x0 + g, cy, line)
                p.color = 0xFFE2BE78.toInt()
                c.drawCircle(cx, y0 + g, 14f, p)
                c.drawCircle(cx, cy + 40f, 14f, p)
                p.color = 0xFFE06C65.toInt()
                c.drawCircle(cx, y0, 14f, p)
                c.drawCircle(cx, cy - 40f, 14f, p)
            }
            GameId.CARROM -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 6f
                p.color = 0xFFE2BE78.toInt()
                c.drawCircle(cx, cy, size * 0.28f, p)
                p.style = Paint.Style.FILL
                p.color = 0xFFE06C65.toInt()
                c.drawCircle(cx, cy, 20f, p)
                p.color = 0xFFF2ECE1.toInt()
                c.drawCircle(cx - 32f, cy + 32f, 14f, p)
            }
            GameId.DOTS_AND_BOXES -> {
                val step = (size - 80f) / 2f
                val x0 = rect.left + 40f
                val y0 = rect.top + 40f
                p.color = 0xFF56B4E9.toInt()
                c.drawRect(x0, y0, x0 + step, y0 + step, p)
                p.color = 0xFFE06C65.toInt()
                c.drawRect(x0 + step, y0 + step, x0 + step * 2, y0 + step * 2, p)
                p.color = 0xFFF2ECE1.toInt()
                for (r in 0..2) for (col in 0..2) {
                    c.drawCircle(x0 + col * step, y0 + r * step, 7f, p)
                }
            }
            GameId.TIC_TAC_TOE -> {
                val cell = (size - 56f) / 3f
                val x0 = rect.left + 28f
                val y0 = rect.top + 28f
                val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF455566.toInt(); strokeWidth = 5f }
                for (i in 1..2) {
                    c.drawLine(x0 + i * cell, y0, x0 + i * cell, y0 + cell * 3, grid)
                    c.drawLine(x0, y0 + i * cell, x0 + cell * 3, y0 + i * cell, grid)
                }
                val xp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE06C65.toInt(); strokeWidth = 8f; strokeCap = Paint.Cap.ROUND }
                c.drawLine(x0 + 14f, y0 + 14f, x0 + cell - 14f, y0 + cell - 14f, xp)
                c.drawLine(x0 + cell - 14f, y0 + 14f, x0 + 14f, y0 + cell - 14f, xp)
                val op = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF56B4E9.toInt(); style = Paint.Style.STROKE; strokeWidth = 8f }
                c.drawCircle(cx, cy, cell * 0.28f, op)
            }
        }
    }
}
