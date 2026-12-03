package gmod.util

import gmod.ILua
import gmod.LuaType
import gmod.Special

/**
 * Runs [block] and restores the entry stack height, even if it throws.
 * The block must preserve existing stack slots. Copy results to Kotlin before returning.
 */
fun <T> ILua.withStack(block: ILua.() -> T): T {
    val initialTop = top
    try {
        return block()
    } finally {
        setTop(initialTop)
    }
}

/**
 * Calls a function in a global Lua library table. [pushArguments] must push exactly [args] values.
 * [readResults] receives the first result's absolute index, or the next free index for zero results.
 * Both blocks must preserve existing stack slots. [results] can be [ILua.MULTRET].
 */
fun <T> ILua.callLibrary(
    library: String,
    function: String,
    args: Int,
    results: Int,
    pushArguments: ILua.() -> Unit = {},
    readResults: ILua.(firstResult: Int) -> T,
): T = withStack {
    require(args >= 0) { "Invalid Lua argument count" }
    val firstResult = top + 1
    pushSpecial(Special.GLOB)
    getField(-1, library)
    checkType(-1, LuaType.TABLE)
    remove(-2)
    getField(-1, function)
    checkType(-1, LuaType.FUNCTION)
    remove(-2)
    pushArguments()
    check(top - firstResult == args) { "Expected $args Lua arguments" }
    call(args, results)
    readResults(firstResult)
}

/** Attempts every cleanup step while retaining the original exception, if any. */
internal class LuaCleanup(private var failure: Throwable? = null) {
    fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (error: Throwable) {
            val first = failure
            if (first == null) failure = error
            else if (first !== error) first.addSuppressed(error)
        }
    }

    fun finish() {
        failure?.let { throw it }
    }
}
