package com.trackly.app.core.capture

import org.junit.Assert.assertEquals
import org.junit.Test

/** 读法取自同一张深色截图反色后、三种处理方式的真实识别结果。 */
class OcrVoteTest {

    @Test
    fun twoMatchingReadingsWin() {
        assertEquals("杭州深度求索", OcrVote.vote(listOf("杭州深度求索", "杭州深度求索", "杭州深食求索")))
        assertEquals("杭州深度求索", OcrVote.vote(listOf("杭州深食求索", "杭州深度求索", "杭州深度求索")))
    }

    @Test
    fun charactersAreVotedOneByOneWhenNoReadingRepeats() {
        assertEquals("杭州深度求索", OcrVote.vote(listOf("抗州深度求索", "杭州深食求索", "杭州深度求素")))
    }

    @Test
    fun theBaseReadingIsKeptWhenThereIsNoMajority() {
        assertEquals("零钱通", OcrVote.vote(listOf("零钱通", "零钱线通", "零钱通O")))
        assertEquals("一", OcrVote.vote(listOf("一", "二")))
    }

    @Test
    fun linesAreMatchedByPosition() {
        val base = listOf(
            TextPiece("杭州深食求索", 346, 392, 566, 432),
            TextPiece("-30.00", 356, 488, 556, 552),
        )
        val contrasted = listOf(
            TextPiece("杭州深度求索", 344, 390, 568, 434),
            TextPiece("-30.00", 356, 488, 556, 552),
        )
        val enlarged = listOf(
            // 别的位置上的字不参与投票
            TextPiece("杭州深食求索", 20, 2000, 240, 2040),
            TextPiece("杭州深度求索", 348, 393, 565, 431),
        )
        val merged = OcrVote.merge(listOf(base, contrasted, enlarged))
        assertEquals(listOf("杭州深度求索", "-30.00"), merged.map { it.text })
        assertEquals(base.map { it.left }, merged.map { it.left })
    }

    @Test
    fun aMissingPassChangesNothing() {
        val base = listOf(TextPiece("饿了么", 414, 880, 500, 912))
        assertEquals(base, OcrVote.merge(listOf(base, emptyList(), emptyList())))
    }
}
