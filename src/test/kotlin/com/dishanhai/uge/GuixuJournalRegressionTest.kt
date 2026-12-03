package com.dishanhai.uge

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Kind
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Link
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Supply
import io.netty.buffer.Unpooled
import net.minecraft.network.FriendlyByteBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GuixuJournalRegressionTest {
    @Test
    fun `initial sample and countdown do not generate events while state changes stay bounded`() {
        val journal = GuixuEngineeringJournal()
        val idle = GuixuArStatus.capture(0, 0, true, 0, null, 0, 0, 0, 0, 0)
        fun sample(tick: Int, snapshot: GuixuArStatus, link: Link = Link.UNBOUND) =
            journal.sample(tick.toLong(), true, snapshot, link, Supply.UNKNOWN, 1)
        sample(10, idle)
        sample(20, idle)
        assertEquals(0, journal.revision)
        sample(30, GuixuArStatus.capture(0, 0, true, 60, null, 0, 0, 0, 0, 0))
        sample(40, GuixuArStatus.capture(0, 0, true, 59, null, 0, 0, 0, 0, 0))
        sample(50, idle)
        assertEquals(2, journal.revision)
        fun events(): List<GuixuEngineeringJournal.Event> {
            val buffer = FriendlyByteBuf(Unpooled.buffer())
            try {
                journal.write(buffer)
                return GuixuEngineeringJournal.read(buffer)
            } finally {
                buffer.release()
            }
        }
        assertEquals(listOf(Kind.RECOVERY, Kind.COLLAPSE), events().map { it.kind })
        for (i in 1..48) sample(50 + i * 10, idle, if (i % 2 == 0) Link.UNLOADED else Link.READY)
        val history = events()
        assertEquals(32, history.size)
        assertEquals(530L, history.first().tick)
        assertEquals(Link.UNLOADED.ordinal.toLong(), history.first().value)
        assertEquals(220L, history.last().tick)
    }
}
