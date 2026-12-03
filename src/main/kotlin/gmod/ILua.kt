package gmod

/** Read arguments starting at stack index 1 and return the number of result values at the top. */
typealias LuaCallback = ILua.() -> Int

/**
 * Use this Lua stack on the engine thread for the current load, unload, or callback.
 * Positive stack indexes start at 1. Negative indexes count from the top, where `-1` is the top value.
 */
interface ILua {
    /** Current stack size. An invocation can grow the stack by at most 128 slots. */
    val top: Int

    /** Copies the value at [index] to the top. Tables and userdata keep their identity. */
    fun push(index: Int)

    /** Discards [count] values from the top without removing protected slots that predate load or unload. */
    fun pop(count: Int = 1)

    /** Moves the top value to [index] and shifts the intervening values up. */
    fun insert(index: Int)

    /** Removes the value at [index] and shifts higher values down. */
    fun remove(index: Int)

    /** Resizes the stack, filling new slots with nil. A negative [index] keeps values through that slot. */
    fun setTop(index: Int)

    /** Returns the SDK type ID. An absent value has type [LuaType.NONE]. */
    fun getType(index: Int = -1): Int

    /** Returns the SDK name for a built-in type, or null for an unknown or custom ID. */
    fun getTypeName(type: Int): String?

    fun isType(index: Int, type: Int): Boolean = getType(index) == type
    fun isType(index: Int, type: LuaType): Boolean = isType(index, type.id)

    /** Throws [LuaException] when the value's type ID differs from [type]. */
    fun checkType(index: Int, type: Int)

    /** Throws [LuaException] when the value has a different [LuaType]. */
    fun checkType(index: Int, type: LuaType) = checkType(index, type.id)

    fun pushNil()
    fun pushBool(value: Boolean)

    /** Requires a Lua boolean. Other types raise an error instead of being treated as truthy or falsy. */
    fun getBool(index: Int = -1): Boolean

    fun pushNumber(value: Double)

    /** Requires a Lua number. Use [getType] to check a value of unknown type. */
    fun getNumber(index: Int = -1): Double

    /** Same strict read as [getNumber]. Numeric strings raise a type error. */
    fun checkNumber(index: Int = -1): Double = getNumber(index)

    /** Encodes [value] as UTF-8 before pushing it as a Lua string. */
    fun pushString(value: String)

    /** Decodes a Lua string as UTF-8. Use [getBytes] to preserve arbitrary bytes. */
    fun getString(index: Int = -1): String

    /** Same UTF-8 read as [getString]. Numbers raise a type error. */
    fun checkString(index: Int = -1): String = getString(index)

    /** Pushes a Lua string with the exact bytes in [value], including embedded zero bytes. */
    fun pushBytes(value: ByteArray)

    /** Copies the raw bytes of a Lua string. Embedded zero bytes are preserved. */
    fun getBytes(index: Int = -1): ByteArray

    fun pushVector(value: LuaVector)
    fun getVector(index: Int = -1): LuaVector
    fun pushAngle(value: LuaAngle)
    fun getAngle(index: Int = -1): LuaAngle

    /** Returns the length from the SDK. For a Lua string this is its byte count. */
    fun objLen(index: Int = -1): Int

    /** Pushes a new empty table onto the stack. */
    fun createTable()

    /** Replaces the key at the top with the lookup result, honoring `__index`. */
    fun getTable(index: Int)

    /** Assigns the key and value from the top two slots, then consumes them. Honors `__newindex`. */
    fun setTable(index: Int)

    /** Pushes the value for the UTF-8 key [name], honoring `__index`. */
    fun getField(index: Int, name: String)

    /** Consumes the value at the top and assigns it to the UTF-8 key [name], honoring `__newindex`. */
    fun setField(index: Int, name: String)

    /** Replaces the key at the top with the table value, bypassing `__index`. */
    fun rawGet(index: Int)

    /** Consumes a key and value from the top and writes them directly to the table. */
    fun rawSet(index: Int)

    /**
     * Start with nil on top. Each call consumes the previous key and pushes the next key and value if present.
     * Pop the value before advancing. When this returns false, the previous key is gone and nothing is pushed.
     */
    fun next(index: Int): Boolean

    /** Compares two stack values with Lua's equality rules, including `__eq`. */
    fun equal(a: Int, b: Int): Boolean

    /** Compares two stack values without calling `__eq`. */
    fun rawEqual(a: Int, b: Int): Boolean

    /** Pushes the metatable if present and returns whether one was pushed. */
    fun getMetaTable(index: Int): Boolean

    /** Consumes the metatable at the top. Pass nil on the stack to clear it. */
    fun setMetaTable(index: Int)

    /** Pushes a metatable named `gmod.kt.<module-id>.<name>` and returns its type ID. */
    fun createMetaTable(name: String): Int

    /** Pushes a built-in or module-owned metatable if available and returns whether one was pushed. */
    fun pushMetaTable(type: Int): Boolean

    fun pushSpecial(special: Special)

    /** Protected call with the stack layout of [pCall]. On failure, pops the Lua error and throws [LuaException]. */
    fun call(args: Int, results: Int = 0)

    /**
     * Place the function below [args] arguments. The call replaces them with [results] values, or all for [MULTRET].
     * Use [errorFunction] 0 or a slot below the function. Status 0 means success. Other statuses leave the error on top.
     */
    fun pCall(args: Int, results: Int = 0, errorFunction: Int = 0): Int

    /** Registers an unused Lua global during [IModule.load]. The callback becomes callable after load succeeds. */
    fun register(name: String, callback: LuaCallback)

    /** Pushes a managed C closure with no upvalues. Use [releaseFunction] to disable it before unload. */
    fun pushCFunction(callback: LuaCallback): LuaFunction

    /** Pushes a managed callback with a name to use in error diagnostics. */
    fun pushCFunction(name: String, callback: LuaCallback): LuaFunction = pushCClosure(0, name, callback)

    /** Consumes up to 59 values from the top as upvalues, then pushes the managed closure. */
    fun pushCClosure(upvalues: Int, callback: LuaCallback): LuaFunction

    /** Pushes a managed closure with a name to use in error diagnostics. */
    fun pushCClosure(upvalues: Int, name: String, callback: LuaCallback): LuaFunction =
        pushCClosure(upvalues, callback)

    /** Copies an upvalue of the current managed callback to the top. The first upvalue has index 1. */
    fun pushUpvalue(index: Int)

    /** Releases a closure owned by this module. Any surviving Lua copies can no longer invoke its callback. */
    fun releaseFunction(function: LuaFunction)

    fun isCFunction(index: Int = -1): Boolean

    /**
     * Captures the C closure, including its existing upvalues, as a reference.
     * Returns null for a value of another kind. The original value stays on the stack.
     */
    fun getCFunction(index: Int = -1): LuaReference?

    /** Pushes the referenced closure. Throws [LuaException] if the reference holds another kind of value. */
    fun pushCFunction(reference: LuaReference)

    /** Consumes the non-nil value at the top and retains it until [referenceFree] or module unload. */
    fun referenceCreate(): LuaReference

    /** Pushes the value from a live reference owned by this module and Lua session. */
    fun referencePush(reference: LuaReference)

    /** Invalidates this module's reference. Lua values already copied from it remain on the stack. */
    fun referenceFree(reference: LuaReference)

    /** Pushes managed userdata with a custom [type] created by this module through [createMetaTable]. */
    fun pushUserType(value: Any, type: Int)

    /** Reads the Kotlin object for matching, live userdata owned by this module. Returns null otherwise. */
    fun getUserType(index: Int, type: Int): Any?

    /** Changes the stored object for this module's userdata. Passing null invalidates all Lua copies. */
    fun setUserType(index: Int, type: Int, value: Any?)

    /** Throws [LuaException] through Kotlin. If uncaught in a Lua callback, Lua receives `nil, error`. */
    fun throwError(message: String): Nothing

    /** Raises a Kotlin [LuaException] for a 1-based argument without a native Lua long jump. */
    fun argError(argument: Int, message: String): Nothing

    /** Raises an argument error with a name from the callback's Lua API. */
    fun argError(argument: Int, name: String, message: String): Nothing =
        argError(argument, "$name: $message")

    /**
     * Attaches a caller label to diagnostics for the current callback. Pass a label from the
     * calling context, such as a server-side player ID, or null to clear it.
     */
    fun setCallbackActor(actor: String?) {}

    companion object {
        /** Pass as the result count to [call] or [pCall] to keep all Lua return values. */
        const val MULTRET = -1
    }
}
