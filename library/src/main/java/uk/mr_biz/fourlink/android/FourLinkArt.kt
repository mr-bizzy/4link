// SPDX-License-Identifier: Apache-2.0
package uk.mr_biz.fourlink.android

import android.os.SharedMemory
import android.system.OsConstants
import org.json.JSONObject
import uk.mr_biz.fourlink.Cards
import uk.mr_biz.fourlink.ErrorCode
import uk.mr_biz.fourlink.InvokeResult
import uk.mr_biz.fourlink.Outcome

/**
 * `art.get` (§16c) on Android: the frame of §4a made from pixels, and read back into pixels. No
 * transport of its own: the frame goes and comes by [FourLinkProvider] and [FourLinkClient] like any
 * other, and [Cards] decides everything but the memory itself.
 */
object FourLinkArt {

    /** What [read] found: the pixels, or the call's own failure (or `failed` for a frame that is not as described). */
    sealed interface Read {
        class Got(val art: Cards.ArtPixels) : Read
        data class Failed(val result: InvokeResult) : Read
    }

    /** The provider's `art.get`, for its `perform`: [pixels] gives the picture with an id, or null. */
    fun handle(arguments: JSONObject, pixels: (String) -> Cards.ArtPixels?): Outcome = Cards.handleArt(arguments, pixels, ::frameOf)

    /** [bytes] in a SharedMemory no one can map writable again: read-only is set after our own mapping is gone (§4a). */
    fun frameOf(bytes: ByteArray): SharedMemory {
        val memory = SharedMemory.create("4link-art", bytes.size)
        try {
            val buffer = memory.mapReadWrite()
            try { buffer.put(bytes) } finally { SharedMemory.unmap(buffer) }
            check(memory.setProtect(OsConstants.PROT_READ)) { "the frame could not be made read-only" }
            return memory
        } catch (e: Exception) {
            memory.close()
            throw e
        }
    }

    /**
     * The caller's reading of an `art.get` answer: checks the description against the cap and against
     * the frame's own size before mapping it, copies the pixels out with their rows packed, and closes
     * the frame, whatever happened. A frame that is missing, too large or not as described is `failed`.
     */
    fun read(result: InvokeResult): Read {
        val ok = result as? InvokeResult.Ok ?: return Read.Failed(result)
        val frame = ok.frame as? SharedMemory ?: return failed("it carried no frame")
        return frame.use {
            var why = ""
            val layout = Cards.artLayout(ok.json, frame.size) { why = it } ?: return@use failed(why)
            runCatching {
                val buffer = frame.mapReadOnly()
                try {
                    val row = layout.width * 4
                    val out = ByteArray(row * layout.height)
                    for (y in 0 until layout.height) {
                        buffer.position(y * layout.stride)
                        buffer.get(out, y * row, row)
                    }
                    Read.Got(Cards.ArtPixels(layout.width, layout.height, out))
                } finally {
                    SharedMemory.unmap(buffer)
                }
            }.getOrElse { failed("it could not be mapped") }
        }
    }

    private fun failed(why: String) = Read.Failed(InvokeResult.Error(ErrorCode.FAILED, "The picture could not be read: $why."))
}
