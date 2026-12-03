package gmod.internal

import gmod.ILua
import gmod.LuaException
import gmod.LuaType
import gmod.Special

internal class LuaArgumentException(argument: Int, name: String?, message: String) :
    LuaException("Bad argument #$argument" + (name?.let { " ($it)" } ?: "") + ": $message")

internal data class LuaCallSite(val name: String?, val location: String?)

/** Reads the active Lua frames while the native callback is still on the stack. */
internal fun ILua.findLuaCallSite(): LuaCallSite? {
    val initialTop = top
    try {
        pushSpecial(Special.GLOB)
        pushString("debug")
        rawGet(-2)
        if (!isType(-1, LuaType.TABLE)) return null

        pushString("getinfo")
        rawGet(-2)
        if (!isCFunction(-1)) return null
        val getInfo = top
        var name: String? = null

        for (level in 1..32) {
            push(getInfo)
            pushNumber(level.toDouble())
            pushString("nSl")
            call(2, 1)
            if (!isType(-1, LuaType.TABLE)) break

            val frame = top
            if (level == 1) name = debugString(frame, "name")?.takeIf { it.isNotBlank() }
            val source = debugString(frame, "short_src")
            pushString("currentline")
            rawGet(frame)
            if (source != null && isType(-1, LuaType.NUMBER)) {
                val line = getNumber().toInt()
                if (line > 0) return LuaCallSite(name, "$source:$line")
            }
            setTop(getInfo)
        }
        return LuaCallSite(name, null)
    } finally {
        setTop(initialTop)
    }
}

private fun ILua.debugString(frame: Int, field: String): String? {
    pushString(field)
    rawGet(frame)
    val value = if (isType(-1, LuaType.STRING)) getString() else null
    pop()
    return value
}

internal fun String.asDiagnosticLine(): String = buildString(length) {
    for (character in this@asDiagnosticLine) {
        append(if (character.isISOControl()) ' ' else character)
    }
}
