package br.com.redesurftank.havalshisuku.navigation

/**
 * Wire format between the in-process CarPlay helper (scripts/carplay-cluster-helper, running in
 * com.ts.carplay) and Impulse: a local socket, 12-byte big-endian header (magic, type, length) plus
 * payload. Impulse answers with single-byte commands. Pure.
 */
object CarPlayClusterStreamProtocol {
    const val SOCKET_NAME = "impulse_cp_cluster"
    const val MAGIC = 0x4943504D // "ICPM"
    const val HEADER_SIZE = 12
    /** width, height (u32 each), avcC box. */
    const val TYPE_CONFIG = 1
    /** timestamp in ns (u64), AVCC frame (length-prefixed NAL units). */
    const val TYPE_FRAME = 2
    const val TYPE_STOP = 3
    const val COMMAND_KEY_FRAME = 'K'.code
    private const val MAX_PAYLOAD = 4 * 1024 * 1024

    data class Header(val type: Int, val length: Int)

    /** Decoder setup: csd-0/csd-1 in Annex B, and the size of the NAL length prefix. */
    class Config(val width: Int, val height: Int, val sps: ByteArray, val pps: ByteArray, val nalLength: Int) {
        /** The phone repeats its setup with every key frame; only a different one restarts the decoder. */
        fun sameAs(other: Config?): Boolean = other != null && width == other.width && height == other.height &&
            nalLength == other.nalLength && sps.contentEquals(other.sps) && pps.contentEquals(other.pps)
    }

    fun int32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xff shl 24) or (b[at + 1].toInt() and 0xff shl 16) or
            (b[at + 2].toInt() and 0xff shl 8) or (b[at + 3].toInt() and 0xff)

    fun int64(b: ByteArray, at: Int): Long =
        (int32(b, at).toLong() shl 32) or (int32(b, at + 4).toLong() and 0xffffffffL)

    /** Null = not our stream (the connection must be dropped). */
    fun header(b: ByteArray): Header? {
        if (b.size < HEADER_SIZE || int32(b, 0) != MAGIC) return null
        val type = int32(b, 4)
        val length = int32(b, 8)
        if (type !in TYPE_CONFIG..TYPE_STOP || length < 0 || length > MAX_PAYLOAD) return null
        return Header(type, length)
    }

    fun config(payload: ByteArray, length: Int): Config? {
        if (length < 8 + 7) return null
        val width = int32(payload, 0)
        val height = int32(payload, 4)
        if (width !in 16..4096 || height !in 16..4096) return null
        val nalLength = (payload[8 + 4].toInt() and 3) + 1
        var pos = 8 + 5
        fun sets(count: Int): ByteArray? {
            val out = java.io.ByteArrayOutputStream()
            repeat(count) {
                if (pos + 2 > length) return null
                val size = (payload[pos].toInt() and 0xff shl 8) or (payload[pos + 1].toInt() and 0xff)
                pos += 2
                if (size == 0 || pos + size > length) return null
                out.write(START_CODE)
                out.write(payload, pos, size)
                pos += size
            }
            return out.toByteArray().takeIf { it.isNotEmpty() }
        }
        val sps = sets(payload[pos++].toInt() and 0x1f) ?: return null
        if (pos >= length) return null
        val pps = sets(payload[pos++].toInt() and 0xff) ?: return null
        return Config(width, height, sps, pps, nalLength)
    }

    /**
     * Rewrites length prefixes as Annex B start codes in place, [from, from+size). Only 4-byte prefixes
     * (what the phone sends) can be rewritten in place. Returns whether the frame is well formed;
     * [onNal] gets each NAL type.
     */
    inline fun toAnnexB(b: ByteArray, from: Int, size: Int, nalLength: Int, onNal: (Int) -> Unit = {}): Boolean {
        if (nalLength != 4) return false
        var pos = from
        val end = from + size
        while (pos < end) {
            if (pos + 5 > end) return false
            val nal = int32(b, pos)
            if (nal <= 0 || nal > end - pos - 4) return false
            b[pos] = 0
            b[pos + 1] = 0
            b[pos + 2] = 0
            b[pos + 3] = 1
            onNal(b[pos + 4].toInt() and 0x1f)
            pos += 4 + nal
        }
        return true
    }

    private val START_CODE = byteArrayOf(0, 0, 0, 1)
}
