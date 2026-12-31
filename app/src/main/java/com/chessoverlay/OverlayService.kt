package com.chessoverlay

import android.app.Service
import android.content.Intent
import android.graphics.*
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.widget.FrameLayout
import android.widget.TextView

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var arrow: ArrowView
    private lateinit var text: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var running = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        root = FrameLayout(this)
        arrow = ArrowView(this)
        text = TextView(this).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#CC000000"))
            setPadding(24, 12, 24, 12)
            textSize = 14f
            text = "Анализ... (ждём кадр)"
        }
        root.addView(arrow)
        root.addView(text, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = 60 })

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(root, params)
        startLoop()
    }

    private fun startLoop() {
        Thread {
            var lastFen = ""
            var lastUpdate = 0L
            while (running) {
                try {
                    val frame = ScreenCaptureService.latestFrame
                    if (frame == null) {
                        if (System.currentTimeMillis() - lastUpdate > 2000) {
                            lastUpdate = System.currentTimeMillis()
                            handler.post { text.text = "Нет кадров. Разреши захват экрана." }
                        }
                    } else {
                        val rb = BoardRecognizer.recognize(frame)
                        if (rb != null) {
                            if (rb.fen != lastFen) {
                                lastFen = rb.fen
                                val best = SimpleEngine.findBestMove(rb.fen)
                                handler.post {
                                    text.text = if (best != null)
                                        "Ход: $best | FEN: ${rb.fen.take(24)}..."
                                    else
                                        "Ходов нет | FEN: ${rb.fen.take(24)}..."
                                    if (best != null) arrow.setMove(rb.rect, best)
                                }
                            } else {
                                handler.post {
                                    text.text = "Позиция не меняется: ${rb.fen.take(24)}..."
                                }
                            }
                        } else {
                            handler.post { text.text = "Доска не распознана" }
                        }
                    }
                } catch (e: Exception) {
                    handler.post { text.text = "Ошибка: ${e.message?.take(40)}" }
                }
                Thread.sleep(300)
            }
        }.start()
    }

    override fun onDestroy() {
        running = false
        try { wm.removeView(root) } catch (_: Exception) {}
        super.onDestroy()
    }

    class ArrowView(ctx: android.content.Context) : View(ctx) {
        private var fromX = 0f; private var fromY = 0f
        private var toX = 0f; private var toY = 0f
        private var show = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF00FF00")
            strokeWidth = 12f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        fun setMove(rect: BoardRect, uci: String) {
            if (uci.length < 4) return
            val cw = rect.size / 8f
            val f1 = uci[0] - 'a'; val r1 = uci[1] - '1'
            val f2 = uci[2] - 'a'; val r2 = uci[3] - '1'
            fromX = rect.left + f1 * cw + cw / 2
            fromY = rect.top + (7 - r1) * cw + cw / 2
            toX = rect.left + f2 * cw + cw / 2
            toY = rect.top + (7 - r2) * cw + cw / 2
            show = true
            postInvalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (!show) return
            canvas.drawLine(fromX, fromY, toX, toY, paint)
            val angle = Math.toDegrees(Math.atan2((toY - fromY).toDouble(), (toX - fromX).toDouble())).toFloat()
            val head = 36f
            val p = Path()
            p.moveTo(toX, toY)
            p.lineTo(
                toX - head * Math.cos(Math.toRadians((angle - 25).toDouble())).toFloat(),
                toY - head * Math.sin(Math.toRadians((angle - 25).toDouble())).toFloat()
            )
            p.lineTo(
                toX - head * Math.cos(Math.toRadians((angle + 25).toDouble())).toFloat(),
                toY - head * Math.sin(Math.toRadians((angle + 25).toDouble())).toFloat()
            )
            p.close()
            val fill = Paint(paint).apply { style = Paint.Style.FILL }
            canvas.drawPath(p, fill)
        }
    }
}
