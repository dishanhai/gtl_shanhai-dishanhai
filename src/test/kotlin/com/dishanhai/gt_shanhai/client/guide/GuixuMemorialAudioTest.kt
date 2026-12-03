// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import net.minecraft.client.sounds.AudioStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import javax.sound.sampled.AudioFormat

class GuixuMemorialAudioTest {
    @Test
    fun closingBeforeAttachmentLeavesTheQueuedCallbackSilent() {
        val decoder = Decoder()
        val stream = GuixuMemorialScore.PendingStream(decoder)

        assertEquals(32, stream.read(32)?.remaining())
        stream.close()

        assertSame(decoder.format, stream.format)
        assertNull(stream.read(32))
        assertEquals(1, decoder.reads)
    }

    @Test
    fun cancellingWhileTheAudioChannelReleasesClosesTheDecoderOnce() {
        val decoder = Decoder()
        val stream = GuixuMemorialScore.PendingStream(decoder)
        val closeTogether = CountDownLatch(1)
        Executors.newFixedThreadPool(2).use { threads ->
            val closing = List(2) {
                threads.submit {
                    check(closeTogether.await(5, SECONDS))
                    stream.close()
                }
            }
            closeTogether.countDown()
            closing.forEach { it.get(5, SECONDS) }
        }

        assertNull(stream.read(32))
        assertEquals(1, decoder.closes)
    }

    @Test
    fun aFailedDecoderCloseStillPreventsFurtherReads() {
        val decoder = Decoder(failOnClose = true)
        val stream = GuixuMemorialScore.PendingStream(decoder)

        assertThrows(IOException::class.java, stream::close)
        stream.close()

        assertNull(stream.read(32))
        assertEquals(1, decoder.closes)
    }

    private class Decoder(private val failOnClose: Boolean = false) : AudioStream {
        var reads = 0
        var closes = 0
        private val audioFormat = AudioFormat(44100f, 16, 1, true, false)

        override fun getFormat() = audioFormat

        override fun read(size: Int): ByteBuffer {
            reads++
            return ByteBuffer.allocate(size)
        }

        override fun close() {
            closes++
            if (failOnClose) throw IOException("fixture close failure")
        }
    }
}
