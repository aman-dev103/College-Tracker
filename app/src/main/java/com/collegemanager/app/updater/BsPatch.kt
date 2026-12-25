package com.collegemanager.app.updater

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Pure-Kotlin/JVM reader for `bsdiff`-format (BSDIFF40) patch files.
 * No NDK or native libraries — bzip2 blocks are decompressed with
 * Apache Commons Compress.
 */
object BsPatch {

    private const val MAGIC = "BSDIFF40"
    private const val HEADER_LEN = 32 // magic(8) + 3 x int64 LE

    class PatchException(message: String) : Exception(message)

    private fun readInt64LE(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 7 downTo 0) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }

    /** Decompresses [len] bytes (or the rest, when [len] < 0) from [input]. */
    private fun decompress(input: InputStream, len: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var remaining = if (len < 0) Long.MAX_VALUE else len
        while (remaining > 0) {
            val want = if (remaining < buf.size) remaining.toInt() else buf.size
            val n = input.read(buf, 0, want)
            if (n < 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }

    /**
     * Applies [patchBytes] (a BSDIFF40 file) to [oldBytes] and returns the
     * reconstructed new file contents.
     */
    fun patch(oldBytes: ByteArray, patchBytes: ByteArray): ByteArray {
        if (patchBytes.size < HEADER_LEN ||
            String(patchBytes, 0, 8, Charsets.US_ASCII) != MAGIC
        ) throw PatchException("Not a BSDIFF40 patch")

        // Header fields are the *compressed* lengths of the ctrl and diff
        // bzip2 blocks; the extra block runs to the end of the file.
        val ctrlCompLen = readInt64LE(patchBytes, 8)
        val diffCompLen = readInt64LE(patchBytes, 16)
        val newSize = readInt64LE(patchBytes, 24)
        if (ctrlCompLen < 0 || diffCompLen < 0 || newSize < 0 ||
            newSize > Int.MAX_VALUE ||
            HEADER_LEN + ctrlCompLen + diffCompLen > patchBytes.size
        ) {
            throw PatchException("Corrupt patch header")
        }

        fun block(offset: Int, len: Long): ByteArray =
            decompress(
                BZip2CompressorInputStream(
                    ByteArrayInputStream(patchBytes, offset, len.toInt())
                ), -1
            )

        val ctrl = block(HEADER_LEN, ctrlCompLen)
        if (ctrl.size % 24 != 0) throw PatchException("Corrupt control block")
        val diff = block(
            HEADER_LEN + ctrlCompLen.toInt(), diffCompLen
        )
        val extra = block(
            HEADER_LEN + ctrlCompLen.toInt() + diffCompLen.toInt(),
            patchBytes.size.toLong() - HEADER_LEN - ctrlCompLen - diffCompLen
        )

        val newBytes = ByteArray(newSize.toInt())
        var scan = 0L          // read offset into oldBytes
        var pos = 0            // write offset into newBytes
        var extraPos = 0
        var ctrlPos = 0

        while (ctrlPos + 24 <= ctrl.size) {
            if (scan < 0) throw PatchException("Negative seek")
            val addLen = readInt64LE(ctrl, ctrlPos)
            val copyLen = readInt64LE(ctrl, ctrlPos + 8)
            val seek = readInt64LE(ctrl, ctrlPos + 16)
            ctrlPos += 24

            // diff block: new[i] = old[scan+i] + diff[pos+i]
            for (i in 0 until addLen) {
                val idx = pos + i.toInt()
                if (idx >= newBytes.size) throw PatchException("Patch overflow")
                val oldIdx = scan + i
                val oldVal = if (oldIdx in oldBytes.indices) oldBytes[oldIdx.toInt()].toInt() and 0xFF else 0
                newBytes[idx] = ((oldVal + (diff[pos + i.toInt()].toInt() and 0xFF)) and 0xFF).toByte()
            }
            pos += addLen.toInt()
            scan += addLen

            // extra block: verbatim copy
            for (i in 0 until copyLen) {
                val idx = pos + i.toInt()
                if (idx >= newBytes.size || extraPos + i.toInt() >= extra.size) {
                    throw PatchException("Patch overflow")
                }
                newBytes[idx] = extra[extraPos + i.toInt()]
            }
            pos += copyLen.toInt()
            extraPos += copyLen.toInt()

            scan += seek
        }
        return newBytes
    }
}
