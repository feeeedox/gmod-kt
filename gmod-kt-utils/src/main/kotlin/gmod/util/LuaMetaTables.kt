package gmod.util

import gmod.ILua
import gmod.LuaFunction
import gmod.LuaReference
import gmod.LuaType

/** Collects methods for a managed userdata type. */
class LuaMetaTableBuilder<T : Any> internal constructor() {
    internal val methods = linkedMapOf<String, ILua.(T) -> Int>()

    /**
     * Registers a method with a typed self argument. Lua's self stays at index 1,
     * so the remaining arguments start at index 2.
     */
    fun method(name: String, callback: ILua.(T) -> Int) {
        require(name.isNotEmpty()) { "Empty Lua method name" }
        require(name != "__index") { "__index is managed by exportMetaTable" }
        require(name !in methods) { "Duplicate Lua method '$name'" }

        methods[name] = callback
    }
}

/**
 * Exports a module-owned metatable for Kotlin objects of type [T].
 * The returned handle owns its methods for one module load in one Lua realm.
 */
inline fun <reified T : Any> ILua.exportMetaTable(
    name: String,
    noinline build: LuaMetaTableBuilder<T>.() -> Unit,
): LuaMetaExport = exportMetaTable(name, T::class.javaObjectType, build)

/**
 * Explicit class overload for callers that cannot use a reified type parameter.
 * The metatable's method slots must be unused. An existing self-referencing
 * __index is accepted, but a different __index is never overwritten.
 */
fun <T : Any> ILua.exportMetaTable(
    name: String,
    valueClass: Class<T>,
    build: LuaMetaTableBuilder<T>.() -> Unit,
): LuaMetaExport = withStack {
    val builder = LuaMetaTableBuilder<T>().apply(build)
    val type = createMetaTable(name)
    val table = top

    pushString("__index")
    rawGet(table)
    val needsIndex = isType(-1, LuaType.NIL)
    check(needsIndex || rawEqual(table, -1)) {
        "Lua metatable '$name' already has a different __index"
    }
    pop()

    for (key in builder.methods.keys) {
        pushString(key)
        rawGet(table)
        check(isType(-1, LuaType.NIL)) { "Lua method '$name.$key' already exists" }
        pop()
    }

    val methods = mutableListOf<RegisteredMetaMethod>()
    var tableReference: LuaReference? = null

    try {
        push(table)
        val reference = referenceCreate()
        tableReference = reference

        for ((key, callback) in builder.methods) {
            pushString(key)
            val function = pushCFunction("$name.$key") {
                val value = getUserType(1, type)

                if (!valueClass.isInstance(value)) {
                    argError(1, "self", "expected $name")
                }

                callback(valueClass.cast(value))
            }

            val method = RegisteredMetaMethod(key, function)
            methods += method

            push(-1)
            method.reference = referenceCreate()
            rawSet(table)
        }

        val export = LuaMetaExport(type, reference, methods)

        if (needsIndex) {
            pushString("__index")
            push(table)
            rawSet(table)
        }

        export
    } catch (error: Throwable) {
        val cleanup = LuaCleanup(error)
        releaseMetaMethods(this, tableReference, methods, cleanup)
        cleanup.finish()
        throw error
    }
}

internal class RegisteredMetaMethod(
    val name: String,
    val function: LuaFunction,
    var reference: LuaReference? = null,
)

/**
 * Owns the exported methods, not the SDK's metatable registry entry.
 * Close with the current game-thread ILua during unload. The self-referencing
 * __index remains available for the next export of the same metatable.
 */
class LuaMetaExport internal constructor(
    val type: Int,
    private val table: LuaReference,
    private val methods: List<RegisteredMetaMethod>,
) {
    private var closed = false

    fun close(lua: ILua) {
        if (closed) return
        closed = true

        val cleanup = LuaCleanup()
        releaseMetaMethods(lua, table, methods, cleanup)
        cleanup.finish()
    }
}

private fun releaseMetaMethods(
    lua: ILua,
    table: LuaReference?,
    methods: List<RegisteredMetaMethod>,
    cleanup: LuaCleanup,
) {
    for (method in methods.asReversed()) {
        val reference = method.reference

        if (table != null && reference != null) {
            cleanup.attempt {
                lua.withStack {
                    referencePush(table)
                    val mt = top

                    pushString(method.name)
                    rawGet(mt)
                    referencePush(reference)

                    if (rawEqual(-1, -2)) {
                        pushString(method.name)
                        pushNil()
                        rawSet(mt)
                    }
                }
            }
        }

        if (reference != null) {
            cleanup.attempt { lua.referenceFree(reference) }
        }

        cleanup.attempt { lua.releaseFunction(method.function) }
    }

    if (table != null) {
        cleanup.attempt { lua.referenceFree(table) }
    }
}
