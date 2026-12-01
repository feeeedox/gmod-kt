package gmod.util

import gmod.*
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.collections.ArrayDeque
import kotlin.collections.forEach
import kotlin.collections.toList

private const val MAX_PENDING_CALLBACKS = 256
private const val CALLBACKS_PER_TICK = 32

/**
 * Runs work in submission order on one background thread and delivers results on the game thread.
 * Create one instance per module load. Only the result encoder and Lua callback may access Lua.
 */
class LuaAsync(private val workerName: String = "gmod-kt-async") {
    private val worker = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon().name(workerName).factory(),
    )
    private val pending = ArrayDeque<PendingCallback<*>>()
    private val timerName = "gmod-kt.async.${UUID.randomUUID()}"
    private var owner: Thread? = null
    private var timerTable: LuaReference? = null
    private var timerCallback: LuaFunction? = null
    private var timerRunning = false

    fun install(lua: ILua) {
        check(owner == null && !worker.isShutdown) { "LuaAsync can only be installed once" }
        val initialTop = lua.top
        owner = Thread.currentThread()
        try {
            lua.pushSpecial(Special.GLOB)
            lua.getField(-1, "timer")
            lua.checkType(-1, LuaType.TABLE)
            timerTable = lua.referenceCreate()

            lua.callTimer("Create", 3) {
                pushNumber(0.0)
                pushNumber(0.0)
                timerCallback = pushCFunction {
                    deliverCompleted(this)
                    0
                }
            }
            timerRunning = true
            setTimerRunning(lua, false)
        } finally {
            lua.setTop(initialTop)
        }
    }

    /**
     * Copies the Lua function at [callbackIndex] and queues [work].
     * [pushValue] pushes exactly one Lua value on success. Lua receives (value, nil) on success
     * or (nil, errorMessage) on failure. Read any Lua arguments before submitting the work.
     */
    fun <T> submit(lua: ILua, callbackIndex: Int, work: () -> T, pushValue: ILua.(T) -> Unit) {
        checkInstalled()
        lua.checkType(callbackIndex, LuaType.FUNCTION)
        check(pending.size < MAX_PENDING_CALLBACKS) { "Too many pending Lua callbacks" }

        lua.push(callbackIndex)
        val callback = lua.referenceCreate()
        try {
            setTimerRunning(lua, true)
            pending.addLast(PendingCallback(worker.submit<T> { work() }, callback, pushValue))
        } catch (error: RuntimeException) {
            lua.referenceFree(callback)
            if (pending.isEmpty()) setTimerRunning(lua, false)
            throw error
        }
    }

    /** Queues work without a Lua callback, such as closing a connection after its pending commands. */
    fun execute(work: () -> Unit) {
        checkInstalled()
        worker.execute { work() }
    }

    /**
     * Removes the timer and discards outstanding Lua callbacks during unload. Work that has
     * already started and callback-free jobs can finish on the worker after this call returns.
     */
    fun close(lua: ILua) {
        if (worker.isShutdown) return
        check(owner == null || owner === Thread.currentThread()) { "LuaAsync must close on the game thread" }
        val initialTop = lua.top
        val callbacks = pending.toList()
        pending.clear()
        callbacks.forEach { it.future.cancel(false) }
        worker.shutdown()
        timerRunning = false

        try {
            if (timerTable != null) lua.callTimer("Remove")
        } finally {
            try {
                timerCallback?.let(lua::releaseFunction)
                timerTable?.let(lua::referenceFree)
                callbacks.forEach { lua.referenceFree(it.function) }
            } finally {
                timerCallback = null
                timerTable = null
                lua.setTop(initialTop)
            }
        }
    }

    private fun checkInstalled() {
        check(owner === Thread.currentThread() && timerTable != null && !worker.isShutdown) {
            "LuaAsync must be installed and used on the game thread"
        }
    }

    private fun ILua.callTimer(
        method: String,
        extraArguments: Int = 0,
        pushArguments: ILua.() -> Unit = {},
    ) {
        referencePush(checkNotNull(timerTable))
        getField(-1, method)
        remove(-2)
        pushString(timerName)
        pushArguments()
        call(1 + extraArguments)
    }

    private fun setTimerRunning(lua: ILua, running: Boolean) {
        if (timerRunning == running) return
        lua.callTimer(if (running) "UnPause" else "Pause")
        timerRunning = running
    }

    private fun deliverCompleted(lua: ILua) {
        for (index in 0 until CALLBACKS_PER_TICK) {
            val callback = pending.firstOrNull() ?: break
            if (!callback.future.isDone) break
            pending.removeFirst()
            try {
                callback.deliver(lua)
            } catch (error: RuntimeException) {
                System.err.println("[gmod-kt-utils] Lua callback failed (${workerName}): ${error.message}")
            }
        }
        if (pending.isEmpty()) setTimerRunning(lua, false)
    }

    private class PendingCallback<T>(
        val future: Future<T>,
        val function: LuaReference,
        private val pushValue: ILua.(T) -> Unit,
    ) {
        fun deliver(lua: ILua) {
            val initialTop = lua.top
            try {
                lua.referencePush(function)
                lua.referenceFree(function)
                if (future.state() == Future.State.SUCCESS) {
                    lua.pushValue(future.resultNow())
                    check(lua.top == initialTop + 2) { "Expected one Lua callback result" }
                    lua.pushNil()
                } else {
                    val error = future.exceptionNow()
                    lua.pushNil()
                    lua.pushString(error.message ?: error.javaClass.simpleName)
                }
                lua.call(2)
            } finally {
                lua.setTop(initialTop)
            }
        }
    }
}
