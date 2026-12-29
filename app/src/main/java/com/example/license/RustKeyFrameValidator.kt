package com.example.license

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Installed draw.rs v1 wire contract. A signed native correction can render
 * differently, but cannot pass an incompatible/truncated command stream to
 * Android's layout or Canvas. No clipping or visual-policy decisions here.
 */
internal object RustKeyFrameValidator {
    const val HEADER_LEN = 56
    private const val MAGIC = 0xA7
    private const val VERSION = 1
    private const val FLAG_MASK = 0x0f
    // A u16 count can describe at most 65,535 commands; 4 MiB covers even
    // that many fixed-size commands. Bound aggregate text packets to avoid
    // pathological per-frame work, while retaining the full u16 text length.
    private const val MAX_PACKET_BYTES = 4 * 1024 * 1024
    // Margin below the Android 30-bit MeasureSpec size field; coordinate
    // addition, dp conversion and child layout must remain representable.
    private const val MAX_COORD_PIXELS = Int.MAX_VALUE / 8.0

    fun valid(bytes: ByteArray?, widthDp: Float, heightDp: Float,
              topInsetDp: Float, density: Float): Boolean {
        if (bytes == null || bytes.size !in HEADER_LEN..MAX_PACKET_BYTES ||
            !widthDp.isFinite() || widthDp <= 0f || !heightDp.isFinite() || heightDp <= 0f ||
            !topInsetDp.isFinite() || topInsetDp < 0f || !density.isFinite() || density <= 0f)
            return false
        // Layout and drawing may legitimately extend off the visible window
        // (IME, animation, tiny layouts). Use a generous safety envelope based
        // on the actual window, including room for fixed-size compact controls.
        val maxDp = minOf(4.0 * maxOf(1024.0, widthDp.toDouble(), heightDp.toDouble() + topInsetDp),
            MAX_COORD_PIXELS / density)
        return try {
            val packet = Packet(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN), maxDp, density)
            packet.validate()
        } catch (_: java.nio.BufferUnderflowException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private class Packet(private val buf: ByteBuffer, private val maxDp: Double, private val density: Float) {
        private fun u8() = buf.get().toInt() and 0xff
        private fun u16() = buf.short.toInt() and 0xffff
        private fun finite(): Float = buf.float.also { require(it.isFinite()) }
        private fun coord(): Float = finite().also { require(abs(it.toDouble()) <= maxDp) }
        private fun extent(): Float = coord().also { require(it >= 0f) }
        private fun textSize(): Float = extent().also { require(it > 0f) }
        private fun alpha() { require(finite() in 0f..1f) }
        private fun color() { buf.int } // all ARGB bit patterns are valid
        private fun rect() { coord(); coord(); extent(); extent() }
        private fun point() { coord(); coord() }
        private fun slot() { rect(); coord(); alpha() }
        private fun textBytes(): Int {
            val len = u16()
            require(len <= buf.remaining())
            // The Rust v1 writer truncates UTF-8 at u16::MAX bytes; Android
            // already decodes replacement chars. Preserve that wire behavior.
            buf.position(buf.position() + len)
            return len
        }

        fun validate(): Boolean {
            if (u8() != MAGIC || u8() != VERSION || u8() and FLAG_MASK.inv() != 0 || u8() != 0)
                return false
            slot(); slot()
            val count = u16()
            if (count == 0 || u16() != 0 || count > buf.remaining() / 17) return false
            repeat(count) {
                when (u8()) {
                    1 -> { rect(); color() }
                    2 -> { rect(); extent(); color() }
                    3 -> { rect(); extent(); extent(); color() }
                    4 -> { point(); extent(); color() }
                    5 -> { point(); extent(); extent(); color() }
                    // Angles may grow normally with the animation clock;
                    // unlike geometry, they are only required to be finite.
                    6 -> { point(); extent(); finite(); finite(); extent(); color() }
                    7 -> { point(); point(); extent(); color() }
                    8 -> {
                        point()
                        val size = textSize()
                        val spacing = finite()
                        require(abs(spacing.toDouble() * size) <= maxDp)
                        require(u8() in 0..2 && u8() in 0..1)
                        color(); textBytes()
                    }
                    9 -> {
                        point()
                        extent()
                        val size = textSize()
                        extent(); extent(); extent()
                        color(); color()
                        val len = textBytes()
                        // StaticLayout may wrap one glyph per line in narrow
                        // windows. Guard its pixel-height arithmetic without
                        // rejecting legitimate narrow layout/negative inner
                        // width, which the existing renderer clamps to 1px.
                        require((len.toDouble() + 1.0) * size * density * 2.0 <= MAX_COORD_PIXELS)
                    }
                    else -> return false
                }
            }
            return !buf.hasRemaining()
        }
    }
}
