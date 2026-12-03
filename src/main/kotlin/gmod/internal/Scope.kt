package gmod.internal

import gmod.LuaCallback
import gmod.LuaReference

/**
 * A scope of Lua callbacks and references, which is associated with a specific class loader and module ID.
 */
internal class Scope(val loader: ClassLoader, val id: String = "core") {
    val registrations = linkedMapOf<Int, String?>()
    val references = linkedMapOf<LuaReference, Int>()
    val types = linkedSetOf<Int>()
    val userValues = linkedMapOf<Int, Any>()

    var callable = false
}

internal data class Callback(val scope: Scope, val function: LuaCallback, val name: String?)
