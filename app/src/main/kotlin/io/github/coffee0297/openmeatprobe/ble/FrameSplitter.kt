package io.github.coffee0297.openmeatprobe.ble

/** A notification may hold several 10-byte frames (concatenated) or a fraction of one. */
object FrameSplitter {
    const val FRAME_SIZE = 10

    /** The frames in [bytes], or null when the length is not a multiple of 10 (nothing is decoded then). */
    fun split(bytes: ByteArray): List<ByteArray>? {
        if (bytes.isEmpty() || bytes.size % FRAME_SIZE != 0) return null
        return List(bytes.size / FRAME_SIZE) { bytes.copyOfRange(it * FRAME_SIZE, (it + 1) * FRAME_SIZE) }
    }
}
