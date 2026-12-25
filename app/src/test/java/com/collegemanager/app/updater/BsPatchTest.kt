package com.collegemanager.app.updater

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BsPatchTest {

    private fun res(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream(name)!!.readBytes()

    @Test
    fun `applies real bsdiff patch`() {
        val old = res("old.bin")
        val expected = res("new.bin")
        val patch = res("test.bsdiff")
        val result = BsPatch.patch(old, patch)
        assertArrayEquals(expected, result)
    }

    @Test
    fun `rejects non-bsdiff data`() {
        assertThrows(BsPatch.PatchException::class.java) {
            BsPatch.patch(ByteArray(10), "not a patch".toByteArray())
        }
    }

    @Test
    fun `empty patch header rejected`() {
        assertThrows(BsPatch.PatchException::class.java) {
            BsPatch.patch(ByteArray(0), ByteArray(0))
        }
    }
}
