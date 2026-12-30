package com.trackly.app.core.capture

import kotlin.math.abs
import kotlin.math.min

/**
 * 把零散的文字片段整理成从上到下的行：竖直中心相近的片段算同一行，行内从左到右用空格连接。
 * 例如左边的“支付时间”和右边的“2026年12月9日 12:30:21”合成“支付时间 2026年12月9日 12:30:21”。
 * 无障碍读到的节点和截图识别出的文字行都用它整理，后面的解析只需要处理一种输入。
 */
object ScreenLines {

    fun build(pieces: List<TextPiece>): List<ScreenLine> {
        val clean = pieces
            // 文字识别偶尔会在行首行尾多认出一根竖线（“|收款方 滴滴出行”），会让标签对不上
            .map { it.copy(text = it.text.replace('\n', ' ').trim { c -> c.isWhitespace() || c in EDGE_JUNK }) }
            .filter { it.text.isNotEmpty() && it.height > 0 }
            // 同一位置的重复文字（例如父节点的描述和子节点的文字）只留一份
            .distinctBy { listOf(it.text, it.left, it.top) }
            .sortedWith(compareBy({ it.centerY }, { it.left }))

        val rows = mutableListOf<MutableList<TextPiece>>()
        for (piece in clean) {
            val row = rows.lastOrNull()
            if (row != null && belongsTo(row, piece)) row += piece else rows += mutableListOf(piece)
        }
        return rows.map { row ->
            ScreenLine(
                text = row.sortedBy { it.left }.joinToString(" ") { it.text },
                height = row.maxOf { it.height },
                left = row.minOf { it.left },
                right = row.maxOf { it.right },
                pieces = row.size,
            )
        }
    }

    private fun belongsTo(row: List<TextPiece>, piece: TextPiece): Boolean {
        val rowCenter = row.map { it.centerY }.average()
        val tolerance = min(piece.height, row.minOf { it.height }) * 0.6
        return abs(piece.centerY - rowCenter) < tolerance
    }

    private const val EDGE_JUNK = "|｜丨│┃¦"
}
