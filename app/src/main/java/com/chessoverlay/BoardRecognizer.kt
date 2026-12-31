package com.chessoverlay

import android.graphics.Bitmap
import kotlin.math.abs

data class BoardRect(val left: Int, val top: Int, val size: Int)
data class RecognizedBoard(val rect: BoardRect, val fen: String, val linesX: Int, val linesY: Int)

object BoardRecognizer {

    fun recognize(bitmap: Bitmap): RecognizedBoard? {
        val rect = findBoardRect(bitmap) ?: return null
        val cellSize = rect.size / 8
        val board = Array(8) { Array(8) { ' ' } }

        for (r in 0..7) {
            for (c in 0..7) {
                val cx = (rect.left + c * cellSize).coerceIn(0, bitmap.width - 1)
                val cy = (rect.top + r * cellSize).coerceIn(0, bitmap.height - 1)
                val w = cellSize.coerceAtMost(bitmap.width - cx).coerceAtLeast(1)
                val h = cellSize.coerceAtMost(bitmap.height - cy).coerceAtLeast(1)
                val cell = Bitmap.createBitmap(bitmap, cx, cy, w, h)
                board[r][c] = classifyCell(cell)
            }
        }
        return RecognizedBoard(rect, buildFen(board), 9, 9)
    }

    private fun findBoardRect(bmp: Bitmap): BoardRect? {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        fun lum(x: Int, y: Int): Int {
            val p = px[y * w + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            return (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        }
        val xp = FloatArray(w); val yp = FloatArray(h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            xp[x] = xp[x] + abs(lum(x + 1, y) - lum(x - 1, y))
            yp[y] = yp[y] + abs(lum(x, y + 1) - lum(x, y - 1))
        }
        val xg = filterGrid(findPeaks(xp))
        val yg = filterGrid(findPeaks(yp))
        return if (xg.size >= 9 && yg.size >= 9) {
            BoardRect(xg[0], yg[0], minOf(xg[8] - xg[0], yg[8] - yg[0]))
        } else {
            val size = (minOf(w, h) * 0.85).toInt()
            BoardRect((w - size) / 2, (h - size) / 2, size)
        }
    }

    private fun findPeaks(a: FloatArray): List<Int> {
        val mx = a.maxOrNull() ?: 1f
        val th = mx * 0.3f
        val p = mutableListOf<Int>()
        for (i in 2 until a.size - 2) {
            if (a[i] > th && a[i] > a[i-1] && a[i] > a[i+1] &&
                a[i] >= a[i-2] && a[i] >= a[i+2]) p.add(i)
        }
        val m = mutableListOf<Int>()
        for (x in p) {
            if (m.isNotEmpty() && x - m.last() < 10)
                m[m.size - 1] = (m.last() + x) / 2
            else m.add(x)
        }
        return m
    }

    private fun filterGrid(p: List<Int>): List<Int> {
        if (p.size < 6) return emptyList()
        val g = p.zipWithNext { a, b -> b - a }.sorted()
        val med = g[g.size / 2]
        val good = mutableListOf(p[0])
        for (i in 1 until p.size) {
            val gap = p[i] - good.last()
            if (gap > med * 0.6 && gap < med * 1.5) good.add(p[i])
        }
        return good
    }

    private fun classifyCell(cell: Bitmap): Char {
        val s = 32
        val sc = Bitmap.createScaledBitmap(cell, s, s, true)
        val px = IntArray(s * s)
        sc.getPixels(px, 0, s, 0, 0, s, s)
        fun lum(i: Int): Int {
            val p = px[i]
            return (0.299 * ((p shr 16) and 0xFF) +
                    0.587 * ((p shr 8) and 0xFF) +
                    0.114 * (p and 0xFF)).toInt()
        }
        val corners = listOf(lum(0), lum(s-1), lum((s-1)*s), lum(s*s-1))
        val bg = corners.average().toInt()
        var pieceCnt = 0
        var pieceSum = 0
        val x0 = s/5; val x1 = s*4/5
        for (y in x0 until x1) for (x in x0 until x1) {
            val l = lum(y*s + x)
            if (abs(l - bg) > 40){ pieceCnt++; pieceSum += l }
        }
        val area = pieceCnt.toFloat() / ((x1-x0)*(x1-x0))
        if (area < 0.15f) return ' '
        val avg = pieceSum / maxOf(1, pieceCnt)
        val color = if (bg < 128) (if (avg > bg) 'w' else 'b')
                    else (if (avg < bg) 'b' else 'w')
        var minY = s; var maxY = 0; var minX = s; var maxX = 0
        for (y in 0 until s) for (x in 0 until s) {
            val l = lum(y*s + x)
            if (abs(l - bg) > 40) {
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x < minX) minX = x
                if (x > maxX) maxX = x
            }
        }
        val h = (maxY - minY).toFloat() / s
        val w = (maxX - minX).toFloat() / s
        val type = when {
            h > 0.8f && w > 0.6f -> 'k'
            h > 0.75f && w > 0.55f -> 'q'
            h > 0.7f && w > 0.65f -> 'r'
            h > 0.65f && w < 0.55f -> 'b'
            h > 0.55f && w < 0.55f -> 'n'
            else -> 'p'
        }
        return if (color == 'w') type.uppercaseChar() else type
    }

    private fun buildFen(b: Array<Array<Char>>): String {
        val sb = StringBuilder()
        for (r in 0..7) {
            var e = 0
            for (c in 0..7) {
                if (b[r][c] == ' ') e++
                else { if (e > 0){ sb.append(e); e = 0 }; sb.append(b[r][c]) }
            }
            if (e > 0) sb.append(e)
            if (r < 7) sb.append('/')
        }
        return "$sb w KQkq - 0 1"
    }
}
