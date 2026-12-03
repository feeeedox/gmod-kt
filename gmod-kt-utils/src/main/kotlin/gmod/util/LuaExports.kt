package gmod.util

import gmod.*

/** Collects functions for an export table. */
class LuaExportBuilder internal constructor() {
    internal val functions = linkedMapOf<String, LuaCallback>()

    fun function(name: String, callback: LuaCallback) {
        require(name !in functions) { "Duplicate Lua export '$name'" }
        functions[name] = callback
    }
}

/**
 * Publishes a table of functions under an unused Lua global and returns its cleanup handle.
 * Call during module load or a module callback.
 */
fun ILua.exportTable(name: String, build: LuaExportBuilder.() -> Unit): LuaExport = withStack {
    val builder = LuaExportBuilder().apply(build)
    pushSpecial(Special.GLOB)
    val globals = top
    pushString(name)
    rawGet(globals)
    check(isType(-1, LuaType.NIL)) { "Lua global '$name' already exists" }
    pop()
    val functions = mutableListOf<LuaFunction>()
    var reference: LuaReference? = null
    try {
        createTable()
        val table = top
        for ((key, callback) in builder.functions) {
            pushString(key)
            functions += pushCFunction("$name.$key", callback)
            rawSet(table)
        }
        push(table)
        val tableReference = referenceCreate()
        reference = tableReference
        pushString(name)
        push(table)
        rawSet(globals)
        LuaExport(name, tableReference, functions)
    } catch (error: Throwable) {
        val cleanup = LuaCleanup(error)
        reference?.let { cleanup.attempt { referenceFree(it) } }
        functions.forEach { cleanup.attempt { releaseFunction(it) } }
        cleanup.finish()
        throw error
    }
}

/** Owns the export table and its functions for one load in one Lua realm. */
class LuaExport internal constructor(
    private val name: String,
    private val table: LuaReference,
    private val functions: List<LuaFunction>,
) {
    private var closed = false

    fun close(lua: ILua) {
        if (closed) return
        closed = true
        val cleanup = LuaCleanup()
        cleanup.attempt {
            lua.withStack {
                pushSpecial(Special.GLOB)
                val globals = top
                pushString(name)
                rawGet(globals)
                referencePush(table)
                if (rawEqual(-1, -2)) {
                    pushString(name)
                    pushNil()
                    rawSet(globals)
                }
            }
        }
        cleanup.attempt { lua.referenceFree(table) }
        functions.forEach { cleanup.attempt { lua.releaseFunction(it) } }
        cleanup.finish()
    }
}
