package com.chessoverlay

object SimpleEngine {

    private val VALUES = mapOf(
        'p' to 100, 'n' to 320, 'b' to 330,
        'r' to 500, 'q' to 900, 'k' to 20000
    )

    fun findBestMove(fen: String): String? {
        val st = parseFen(fen) ?: return null
        val moves = genMoves(st)
        if (moves.isEmpty()) return null
        var best: Move? = null
        var bestScore = Int.MIN_VALUE
        for (m in moves) {
            val ns = applyMove(st, m)
            val score = -negamax(ns, 3)
            if (score > bestScore){ bestScore = score; best = m }
        }
        return best?.let { uci(it) }
    }

    private data class State(
        val board: Array<CharArray>,
        var turn: Char
    )
    private data class Move(
        val fr: Int, val fc: Int, val tr: Int, val tc: Int,
        val capture: Boolean = false
    )

    private fun parseFen(fen: String): State? {
        val rows = fen.split(" ")[0].split("/")
        if (rows.size != 8) return null
        val b = Array(8) { CharArray(8) { ' ' } }
        for (r in 0..7) {
            var c = 0
            for (ch in rows[r]) {
                if (ch.isDigit()) c += ch.digitToInt()
                else if (c < 8) b[r][c++] = ch
            }
        }
        val turn = fen.split(" ").getOrNull(1)?.get(0) ?: 'w'
        return State(b, turn)
    }

    private fun genMoves(st: State): List<Move> {
        val ms = mutableListOf<Move>()
        val b = st.board
        val turn = st.turn
        fun isOwn(p: Char) = p != ' ' && (p.isUpperCase() == (turn == 'w'))
        fun isEnemy(p: Char) = p != ' ' && !isOwn(p)
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c]
            if (!isOwn(p)) continue
            val t = p.lowercaseChar()
            if (t == 'p'){
                val dir = if (turn == 'w') -1 else 1
                val nr = r + dir
                if (nr in 0..7 && b[nr][c] == ' ')
                    ms.add(Move(r,c,nr,c))
                for (dc in listOf(-1,1)){
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7 && isEnemy(b[nr][nc]))
                        ms.add(Move(r,c,nr,nc,true))
                }
            } else if (t == 'n'){
                for ((dr,dc) in listOf(-2 to -1,-2 to 1,-1 to -2,-1 to 2,1 to -2,1 to 2,2 to -1,2 to 1)){
                    val nr = r+dr; val nc = c+dc
                    if (nr in 0..7 && nc in 0..7 && (b[nr][nc]==' ' || isEnemy(b[nr][nc])))
                        ms.add(Move(r,c,nr,nc,b[nr][nc]!=' '))
                }
            } else if (t == 'b' || t == 'r' || t == 'q'){
                val ds = when(t){
                    'b' -> listOf(-1 to -1,-1 to 1,1 to -1,1 to 1)
                    'r' -> listOf(-1 to 0,1 to 0,0 to -1,0 to 1)
                    else -> listOf(-1 to -1,-1 to 1,1 to -1,1 to 1,-1 to 0,1 to 0,0 to -1,0 to 1)
                }
                for ((dr,dc) in ds){
                    var nr = r+dr; var nc = c+dc
                    while (nr in 0..7 && nc in 0..7){
                        if (b[nr][nc] == ' '){
                            ms.add(Move(r,c,nr,nc))
                        } else {
                            if (isEnemy(b[nr][nc])) ms.add(Move(r,c,nr,nc,true))
                            break
                        }
                        nr += dr; nc += dc
                    }
                }
            } else if (t == 'k'){
                for (dr in -1..1) for (dc in -1..1){
                    if (dr==0 && dc==0) continue
                    val nr = r+dr; val nc = c+dc
                    if (nr in 0..7 && nc in 0..7 && (b[nr][nc]==' ' || isEnemy(b[nr][nc])))
                        ms.add(Move(r,c,nr,nc,b[nr][nc]!=' '))
                }
            }
        }
        return ms
    }

    private fun applyMove(st: State, m: Move): State {
        val nb = Array(8) { st.board[it].copyOf() }
        var p = nb[m.fr][m.fc]
        nb[m.fr][m.fc] = ' '
        if (p.lowercaseChar() == 'p' && (m.tr == 0 || m.tr == 7))
            p = if (st.turn == 'w') 'Q' else 'q'
        nb[m.tr][m.tc] = p
        return State(nb, if (st.turn == 'w') 'b' else 'w')
    }

    private fun evaluate(st: State): Int {
        var s = 0
        for (r in 0..7) for (c in 0..7){
            val p = st.board[r][c]
            if (p == ' ') continue
            val v = VALUES[p.lowercaseChar()] ?: 0
            val centerBonus = ((7 - (abs(r - 3.5) + abs(c - 3.5))) * 5).toInt()
            s += if (p.isUpperCase()) (v + centerBonus) else -(v + centerBonus)
        }
        return if (st.turn == 'w') s else -s
    }

    private fun negamax(st: State, depth: Int): Int {
        if (depth == 0) return evaluate(st)
        val ms = genMoves(st)
        if (ms.isEmpty()) return -100000 + (10 - depth) * 100
        var best = Int.MIN_VALUE
        ms.sortByDescending { it.capture }
        for (m in ms){
            val sc = -negamax(applyMove(st, m), depth - 1)
            if (sc > best) best = sc
        }
        return best
    }

    private fun uci(m: Move): String {
        val files = "abcdefgh"
        return "${files[m.fc]}${8 - m.fr}${files[m.tc]}${8 - m.tr}"
    }
}
