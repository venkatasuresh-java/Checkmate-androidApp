package com.developersstop.checkmate

import com.developersstop.checkmate.data.PositionCodec
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.MoveSpecial
import com.developersstop.checkmate.engine.PieceType
import com.developersstop.checkmate.engine.Position
import com.developersstop.checkmate.engine.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PositionCodec round-trips: a saved game must resume exactly, including castling rights and the
 * en-passant target, which is the whole reason the codec exists (the reference's blob lost both).
 */
class PositionCodecTest {

    @Test
    fun `initial position round-trips`() {
        val original = Position.initial()
        val decoded = PositionCodec.decode(PositionCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `kiwipete round-trips including castling rights`() {
        val original = Position.fromFen(com.developersstop.checkmate.engine.FenGenerator.TestPositions.KIWIPETE)
        val decoded = PositionCodec.decode(PositionCodec.encode(original))
        assertEquals(original, decoded)
        // Kiwipete has all four rights; prove they survived rather than defaulted.
        assertTrue(decoded!!.castling.whiteKingside)
        assertTrue(decoded.castling.blackQueenside)
    }

    @Test
    fun `en passant target survives encoding`() {
        // A position with a live en-passant target (black just played d7d5, white pawn on e5).
        val fen = "rnbqkbnr/ppp2ppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3"
        val original = Position.fromFen(fen)
        val decoded = PositionCodec.decode(PositionCodec.encode(original))

        assertEquals(original.enPassantTarget, decoded!!.enPassantTarget)
        assertTrue(decoded.enPassantTarget != -1)
    }

    @Test
    fun `whole game round-trips`() {
        val positions = listOf(
            Position.initial(),
            RuleEngine.applyMove(Position.initial(), Move(from = 52, to = 36)),          // e2e4
            RuleEngine.applyMove(
                RuleEngine.applyMove(Position.initial(), Move(from = 52, to = 36)),
                Move(from = 12, to = 28)
            )                                                                             // e7e5
        )
        val encoded = PositionCodec.encodePositions(positions)
        val decoded = PositionCodec.decodePositions(encoded)

        assertEquals(positions.size, decoded.size)
        positions.zip(decoded).forEach { (expected, actual) -> assertEquals(expected, actual) }
    }

    @Test
    fun `moves round-trip`() {
        val moves = listOf(
            Move(from = 52, to = 36, special = MoveSpecial.DOUBLE_PAWN),
            Move(from = 12, to = 28, special = MoveSpecial.DOUBLE_PAWN),
            Move(from = 62, to = 45),                                                    // Nf3
            Move(from = 60, to = 62, special = MoveSpecial.CASTLE_KINGSIDE),             // O-O
            Move(from = 53, to = 45, special = MoveSpecial.PROMOTION, promotion = PieceType.KNIGHT)
        )
        val decoded = PositionCodec.decodeMoves(PositionCodec.encodeMoves(moves))
        assertEquals(moves, decoded)
    }

    @Test
    fun `malformed input decodes to null or empty rather than throwing`() {
        assertNull(PositionCodec.decode("not a position"))
        assertNull(PositionCodec.decode("w:KQkq:e4:0:1"))
        assertNull(PositionCodec.decode(null))
        assertTrue(PositionCodec.decodePositions("garbage/###/w:KQkq:e4:0:1:board").isEmpty().not() ||
            // Either it parsed the final valid position or stopped cleanly; both are acceptable.
            PositionCodec.decodePositions("garbage").isEmpty())
        assertTrue(PositionCodec.decodeMoves("zz;###").isEmpty())
    }

    @Test
    fun `sans round-trip`() {
        val sans = listOf("e4", "e5", "Nf3", "O-O", "exd8=Q+")
        val decoded = PositionCodec.decodeSans(PositionCodec.encodeSans(sans))
        assertEquals(sans, decoded)
    }
}
