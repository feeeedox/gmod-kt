package gmod.util

import gmod.ILua
import gmod.LuaCallback
import gmod.LuaFunction
import java.util.*
import kotlin.time.Duration
import kotlin.time.DurationUnit

/**
 * Owns hooks and timers for one module load. Use the current game-thread [ILua] for each call
 * and call [close] during unload, including after a partial load failure.
 */
class LuaRegistrations(private val namespace: String) {
    private data class Key(val event: String?, val name: String) {
        val library: String get() = if (event == null) "timer" else "hook"

        fun diagnosticName(namespace: String): String =
            if (event == null) "timer $namespace.$name" else "hook $event ($namespace.$name)"
    }

    private data class Registration(val id: String, val function: LuaFunction)

    private val active = linkedMapOf<Key, Registration>()
    private var closed = false

    /** Registers a hook with the normal Lua arguments and return values for [event]. */
    fun hook(lua: ILua, event: String, name: String, callback: LuaCallback) {
        register(lua, Key(event, name), "Add", 3, { callback }) { id ->
            pushString(event)
            pushString(id)
        }
    }

    /** Schedules one callback and releases its closure after it fires. */
    fun after(lua: ILua, name: String, delay: Duration, callback: ILua.() -> Unit) {
        timer(lua, name, delay, repetitions = 1, callback)
    }

    /** Schedules a callback that repeats until [close]. */
    fun every(lua: ILua, name: String, interval: Duration, callback: ILua.() -> Unit) {
        timer(lua, name, interval, repetitions = 0, callback)
    }

    /** Removes every active registration and disables its callback. */
    fun close(lua: ILua) {
        if (closed) return
        closed = true
        val cleanup = LuaCleanup()
        val registrations = active.toMap()
        active.clear()
        for ((key, registration) in registrations) {
            remove(lua, key, registration, cleanup)
        }
        cleanup.finish()
    }

    private fun timer(lua: ILua, name: String, delay: Duration, repetitions: Int, callback: ILua.() -> Unit) {
        require(delay.isFinite() && !delay.isNegative()) { "Expected a finite, non-negative Lua timer delay" }
        val key = Key(null, name)
        register(lua, key, "Create", 4, { id ->
            {
                try {
                    callback()
                    0
                } finally {
                    if (repetitions == 1) {
                        val registration = active[key]
                        if (registration?.id == id) {
                            active.remove(key)
                            releaseFunction(registration.function)
                        }
                    }
                }
            }
        }) { id ->
            pushString(id)
            pushNumber(delay.toDouble(DurationUnit.SECONDS))
            pushNumber(repetitions.toDouble())
        }
    }

    private fun register(
        lua: ILua,
        key: Key,
        method: String,
        args: Int,
        callback: (id: String) -> LuaCallback,
        pushArguments: ILua.(id: String) -> Unit,
    ) {
        check(!closed) { "Lua registrations are closed" }
        check(key !in active) { "Duplicate Lua registration '${key.name}'" }
        val id = "gmod-kt.$namespace.${key.name}.${UUID.randomUUID()}"
        try {
            lua.callLibrary(key.library, method, args, results = 0, pushArguments = {
                pushArguments(id)
                active[key] = Registration(id, pushCFunction(key.diagnosticName(namespace), callback(id)))
            }) {}
        } catch (error: Throwable) {
            val registration = active[key]
            if (registration?.id == id) {
                active.remove(key)
                val cleanup = LuaCleanup(error)
                remove(lua, key, registration, cleanup)
                cleanup.finish()
            }
            throw error
        }
    }

    private fun remove(lua: ILua, key: Key, registration: Registration, cleanup: LuaCleanup) {
        cleanup.attempt {
            val event = key.event
            lua.callLibrary(key.library, "Remove", if (event == null) 1 else 2, results = 0, pushArguments = {
                if (event != null) pushString(event)
                pushString(registration.id)
            }) {}
        }
        cleanup.attempt { lua.releaseFunction(registration.function) }
    }
}
