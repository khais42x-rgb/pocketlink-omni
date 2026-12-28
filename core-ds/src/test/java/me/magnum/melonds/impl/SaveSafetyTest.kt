package me.magnum.melonds.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SaveSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `first launch save copy rule preserves original and copies to target`() {
        val romFolder = tempFolder.newFolder("roms")
        val appSaveFolder = tempFolder.newFolder("app_saves")

        val originalSave = File(romFolder, "Game.sav")
        val saveContent = "SAVED_GAME_DATA_V1".toByteArray()
        originalSave.writeBytes(saveContent)

        val internalSave = File(appSaveFolder, "Game.sav")

        // First launch copy rule simulation
        if (!internalSave.exists() && originalSave.exists()) {
            originalSave.inputStream().use { input ->
                internalSave.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }

        // Verify copy was created
        assertTrue("Internal save must exist", internalSave.exists())
        assertEquals("Internal save content must match original", "SAVED_GAME_DATA_V1", internalSave.readText())

        // Verify original file was untouched
        assertTrue("Original save must still exist", originalSave.exists())
        assertEquals("Original save content must remain intact", "SAVED_GAME_DATA_V1", originalSave.readText())

        // Modify internal save (emulating gameplay)
        internalSave.writeText("SAVED_GAME_DATA_V2")

        // Verify original save was NOT modified
        assertEquals("Original save must NOT be modified", "SAVED_GAME_DATA_V1", originalSave.readText())
        assertEquals("Internal save holds updated state", "SAVED_GAME_DATA_V2", internalSave.readText())
    }

    @Test
    fun `existing internal save is never overwritten by external save`() {
        val romFolder = tempFolder.newFolder("roms_2")
        val appSaveFolder = tempFolder.newFolder("app_saves_2")

        val originalSave = File(romFolder, "Game.sav")
        originalSave.writeText("OLD_EXTERNAL_SAVE")

        val internalSave = File(appSaveFolder, "Game.sav")
        internalSave.writeText("CURRENT_OMNI_SAVE")

        // Simulated first-launch check: internalSave already exists
        if (!internalSave.exists() && originalSave.exists()) {
            originalSave.copyTo(internalSave, overwrite = false)
        }

        assertEquals("Omni save must NOT be overwritten", "CURRENT_OMNI_SAVE", internalSave.readText())
        assertEquals("Original external save remains intact", "OLD_EXTERNAL_SAVE", originalSave.readText())
    }
}
