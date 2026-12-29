package com.example.license

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class RustKeyFrameValidatorTest {
    private fun frame(flags: Int = 0, draw: OpWriter.() -> Unit = { rectFill() }): ByteArray {
        val writer = OpWriter()
        writer.buf.position(RustKeyFrameValidator.HEADER_LEN)
        writer.draw()
        val end = writer.buf.position()
        writer.buf.position(0)
        writer.buf.put(0xA7.toByte()).put(1).put(flags.toByte()).put(0)
        repeat(2) {
            // Legitimately animated coordinates can be negative/outside the
            // viewport. Enabled flag without visible controls is also valid.
            writer.buf.putFloat(-8f).putFloat(92f).putFloat(320f).putFloat(48f)
                .putFloat(-24f).putFloat(0.5f)
        }
        writer.buf.putShort(writer.count.toShort()).putShort(0)
        return writer.buf.array().copyOf(end)
    }

    private class OpWriter {
        val buf = ByteBuffer.allocate(100_000).order(ByteOrder.LITTLE_ENDIAN)
        var count = 0
        fun op(code: Int) { count++; buf.put(code.toByte()) }
        fun floats(vararg values: Float) { values.forEach { buf.putFloat(it) } }
        fun color() { buf.putInt(0xff102030.toInt()) }
        fun rectFill() { op(1); floats(0f,0f,360f,780f); color() }
        fun text(s: ByteArray = "Ativação".toByteArray()) {
            op(8); floats(180f,40f,28f,0f); buf.put(2).put(1)
            color(); buf.putShort(s.size.toShort()); buf.put(s)
        }
        fun box(s: ByteArray = "Mensagem".toByteArray()) {
            op(9); floats(8f, 20f, 1f, 14f, 12f, 14f, 10f)
            color(); color(); buf.putShort(s.size.toShort()); buf.put(s)
        }
        fun all() {
            rectFill()
            op(2); floats(0f,2f,320f,56f,14f); color()
            op(3); floats(0f,2f,320f,56f,14f,1.5f); color()
            op(4); floats(10f,10f,5f); color()
            op(5); floats(10f,10f,5f,2f); color()
            op(6); floats(10f,10f,5f,360000f,110f,2f); color()
            op(7); floats(-12f,5f,12f,8f,2f); color()
            text()
            box()
        }
    }

    private fun valid(frame: ByteArray?) = RustKeyFrameValidator.valid(frame,360f,780f,24f,3f)
    private fun ByteArray.edit(offset: Int, action: ByteBuffer.() -> Unit): ByteArray =
        copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).apply { position(offset);action() } }

    @Test fun acceptsEveryVersionOneCommandAndCrossfadeFlag() {
        val packet = frame(flags = 8) { all() }
        assertTrue(valid(packet))
        assertTrue(valid(frame()))
    }

    @Test fun acceptsExistingTinyWindowLayoutThatClampsInnerTextWidth() {
        val packet = frame { box() }
        assertTrue(RustKeyFrameValidator.valid(packet,1f,1f,24f,3f))
    }

    @Test fun acceptsUnsignedSixteenBitTextLengthAndTruncatedUtf8WireBehavior() {
        val bytes = ByteArray(65535) { 'a'.code.toByte() }.apply { this[lastIndex] = 0xc3.toByte() }
        assertTrue(valid(frame { text(bytes) }))
    }

    @Test fun rejectsMissingOrBrokenHeaderAndReservedBits() {
        val packet = frame()
        assertFalse(valid(null))
        assertFalse(valid(byteArrayOf(0xA7.toByte(),1,0)))
        assertFalse(valid(packet.edit(0) { put(0) }))
        assertFalse(valid(packet.edit(1) { put(2) }))
        assertFalse(valid(packet.edit(2) { put(16) }))
        assertFalse(valid(packet.edit(3) { put(1) }))
        assertFalse(valid(packet.edit(54) { putShort(1) }))
    }

    @Test fun rejectsCountTruncationAndTrailingData() {
        val packet = frame { all() }
        assertFalse(valid(packet.edit(52) { putShort(0) }))
        assertFalse(valid(packet.edit(52) { putShort(65535.toShort()) }))
        assertFalse(valid(packet.copyOf(packet.size - 1)))
        assertFalse(valid(packet + byteArrayOf(0)))
    }

    @Test fun rejectsUnknownOpcodeAndClaimedStringOverrun() {
        val textPacket = frame { text() }
        assertFalse(valid(textPacket.edit(56) { put(99) }))
        // op + 4f + weight + align + color ; len field follows.
        assertFalse(valid(textPacket.edit(56 + 1 + 16 + 2 + 4) { putShort(65535.toShort()) }))
        assertFalse(valid(textPacket.edit(56 + 1 + 16) { put(3) }))
        assertFalse(valid(textPacket.edit(56 + 1 + 17) { put(2) }))
    }

    @Test fun rejectsNanInfinityAndLayoutOverflowBeforeAnyDrawing() {
        val packet = frame()
        assertFalse(valid(packet.edit(4) { putFloat(Float.NaN) }))
        assertFalse(valid(packet.edit(20) { putFloat(Float.POSITIVE_INFINITY) }))
        assertFalse(valid(packet.edit(12) { putFloat(Float.MAX_VALUE) }))
        assertFalse(valid(packet.edit(16) { putFloat(-1f) }))
        assertFalse(valid(packet.edit(24) { putFloat(1.1f) }))
        assertFalse(valid(packet.edit(57) { putFloat(Float.NaN) }))
    }

    @Test fun rejectsNegativeStrokeAndNonFiniteAngle() {
        val line = frame { op(7); floats(0f,0f,10f,10f,-1f); color() }
        val arc = frame { op(6); floats(10f,10f,5f,Float.NaN,110f,2f); color() }
        assertFalse(valid(line))
        assertFalse(valid(arc))
    }

    @Test fun rejectsTextBoxThatWouldOverflowAndroidLayoutArithmetic() {
        val packet = frame {
            op(9); floats(8f,20f,1f,4096f,12f,14f,10f)
            color(); color()
            val bytes = ByteArray(65535) { 'a'.code.toByte() }
            buf.putShort(bytes.size.toShort()).put(bytes)
        }
        assertFalse(valid(packet))
        assertFalse(valid(ByteArray(4 * 1024 * 1024 + 1)))
    }
}
