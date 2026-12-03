package com.dishanhai.gt_shanhai.common.easteregg

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtIo
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class EasterEggSaveTest {
    @Test
    fun `stable discoveries survive NBT round trip and unknown schema remains read only`(@TempDir directory: Path) {
        val key = "4/e9f59c65e5f795a0"
        val original = EasterEggServerEvents.Records(CompoundTag())
        original.record(key, 3)
        original.coolDown(key, 1234)
        assertTrue(original.isDirty)
        val file = directory.resolve("eecc.dat").toFile()
        NbtIo.writeCompressed(original.save(CompoundTag()), file)
        val tag = NbtIo.readCompressed(file)
        val reloaded = EasterEggServerEvents.Records(tag)
        assertEquals(3, reloaded.count(key))
        assertEquals(1234L, reloaded.until(key))
        assertEquals(0, reloaded.count("4/e9f59c65e5f795a1"))
        assertTrue(reloaded.writable)
        tag.putInt("version", 99)
        val newer = EasterEggServerEvents.Records(tag)
        assertFalse(newer.writable)
        newer.record(key, 5)
        assertEquals(3, newer.count(key))
        assertFalse(newer.isDirty)
    }
}
