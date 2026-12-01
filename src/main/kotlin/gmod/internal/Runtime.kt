package gmod.internal

import java.nio.file.Path

/**
 * The runtime engine for the native Lua access.
 */
object Runtime {
    private val engine = RuntimeEngine(NativeBridge) { Path.of(System.getProperty("gmod.kotlin.home")) }

    @JvmStatic
    fun open(address: Long): Int = engine.open(address)

    @JvmStatic
    fun callback(address: Long, id: Int): Int = engine.callback(address, id)

    @JvmStatic
    fun close(address: Long): Int = engine.close(address)
}
