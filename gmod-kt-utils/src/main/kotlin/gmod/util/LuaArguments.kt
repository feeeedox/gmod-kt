package gmod.util

import gmod.ILua
import gmod.LuaType

/** Reads a finite Lua number that fits exactly in a Kotlin [Int]. */
fun ILua.requireInt(index: Int): Int = requireInt(index, name = null)

/** Reads an integer and uses [name] to identify the argument in error messages. */
fun ILua.requireInt(index: Int, name: String?): Int {
    require(index > 0) { "Lua argument indexes start at 1" }
    val type = getType(index)
    if (type != LuaType.NUMBER.id) {
        argumentFailure(index, name, "expected a 32-bit integer, got ${argumentType(type)}")
    }
    val value = getNumber(index)
    return value.toLuaIntOrNull() ?: argumentFailure(index, name, "expected a 32-bit integer, got $value")
}

/** Reads a Lua string, returning null for an omitted or nil argument. */
fun ILua.optionalString(index: Int): String? = optionalString(index, name = null)

/** Reads an optional string and uses [name] to identify the argument in error messages. */
fun ILua.optionalString(index: Int, name: String?): String? {
    if (isMissingArgument(index, name, LuaType.STRING)) return null
    return getString(index)
}

/** Reads a Lua boolean, returning null for an omitted or nil argument. */
fun ILua.optionalBoolean(index: Int): Boolean? = optionalBoolean(index, name = null)

/** Reads an optional boolean and uses [name] to identify the argument in error messages. */
fun ILua.optionalBoolean(index: Int, name: String?): Boolean? {
    if (isMissingArgument(index, name, LuaType.BOOL)) return null
    return getBool(index)
}

private fun ILua.isMissingArgument(index: Int, name: String?, expected: LuaType): Boolean {
    require(index > 0) { "Lua argument indexes start at 1" }
    return when (val type = getType(index)) {
        LuaType.NONE.id, LuaType.NIL.id -> true
        expected.id -> false
        else -> argumentFailure(index, name, "expected ${argumentType(expected.id)}, got ${argumentType(type)}")
    }
}

private fun ILua.argumentFailure(index: Int, name: String?, message: String): Nothing {
    if (name == null) argError(index, message)
    argError(index, name, message)
}

private fun argumentType(type: Int): String = when (type) {
    LuaType.NONE.id -> "no value"
    LuaType.BOOL.id -> "boolean"
    else -> LuaType.entries.firstOrNull { it.id == type }?.name?.lowercase() ?: "Lua type $type"
}

internal fun Double.toLuaIntOrNull(): Int? {
    val integer = toInt()
    return integer.takeIf { it.toDouble() == this }
}
