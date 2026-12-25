package com.khais42x.pocketlink.omni.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RomRouterTest {

    @Test
    fun testCoreForExtensionMatching() {
        assertEquals(CoreId.GBA, RomRouter.coreFor("gba"))
        assertEquals(CoreId.GBA, RomRouter.coreFor("AGB"))
        assertEquals(CoreId.GBA, RomRouter.coreFor("GBC"))
        assertEquals(CoreId.GBA, RomRouter.coreFor("gb"))

        assertEquals(CoreId.DS, RomRouter.coreFor("nds"))
        assertEquals(CoreId.DS, RomRouter.coreFor("NDZ"))

        assertEquals(CoreId.GC, RomRouter.coreFor("iso"))
        assertEquals(CoreId.GC, RomRouter.coreFor("rvz"))

        assertNull(RomRouter.coreFor("txt"))
        assertNull(RomRouter.coreFor("exe"))
    }

    @Test
    fun testExtensionAndBaseNameHelper() {
        assertEquals("gba", RomRouter.extensionOf("Pokemon Emerald.GBA"))
        assertEquals("Pokemon Emerald", RomRouter.baseNameOf("Pokemon Emerald.GBA"))
        assertTrue(RomRouter.isArchive("archive.zip"))
        assertFalse(RomRouter.isArchive("rom.gba"))
    }

    @Test
    fun testZipSniffing() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("game/Pokemon Ruby.gba"))
            zos.write(ByteArray(100))
            zos.closeEntry()
        }

        val detectedExtension = RomRouter.sniffZip(baos.toByteArray().inputStream())
        assertEquals("gba", detectedExtension)
    }
}
