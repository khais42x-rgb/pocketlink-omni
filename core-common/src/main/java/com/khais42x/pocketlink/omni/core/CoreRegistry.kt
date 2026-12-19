package com.khais42x.pocketlink.omni.core

import java.util.ServiceLoader

/** Finds the cores that are built into this APK. */
object CoreRegistry {
    val cores: List<EmulatorCore> by lazy {
        ServiceLoader.load(EmulatorCore::class.java, EmulatorCore::class.java.classLoader)
            .toList()
            .sortedBy { it.id.ordinal }
    }

    fun find(id: CoreId): EmulatorCore? = cores.firstOrNull { it.id == id }

    fun isInstalled(id: CoreId): Boolean = find(id) != null
}
