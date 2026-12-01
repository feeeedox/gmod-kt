package gmod.demo

import gmod.*

private const val DEMO_GLOBAL = "demo"

class DemoModule : IModule {
    override val name = "gmod-kt examples"
    override val moduleVersion = "1.0.0"

    private var namespace: LuaReference? = null

    override fun load(lua: ILua, isServerside: Boolean, isMultithreaded: Boolean) {
        val initialTop = lua.top
        try {
            lua.pushSpecial(Special.GLOB)
            val globals = lua.top
            lua.pushString(DEMO_GLOBAL)
            lua.rawGet(globals)
            check(lua.isType(-1, LuaType.NIL)) { "Lua global '$DEMO_GLOBAL' already exists" }
            lua.pop()

            lua.createTable()
            val exports = lua.top
            SimpleTableExample().register(lua, exports)
            TableExample().register(lua, exports)
            FunctionExample().register(lua, exports)
            CounterExample().register(lua, exports)
            VectorExample().register(lua, exports)
            ServerExample().register(lua, exports)

            lua.push(exports)
            namespace = lua.referenceCreate()
            lua.pushString(DEMO_GLOBAL)
            lua.push(exports)
            lua.rawSet(globals)
        } finally {
            lua.setTop(initialTop)
        }
    }

    override fun unload(lua: ILua) {
        val exports = namespace ?: return
        namespace = null
        val initialTop = lua.top
        try {
            lua.pushSpecial(Special.GLOB)
            val globals = lua.top
            lua.pushString(DEMO_GLOBAL)
            lua.rawGet(globals)
            lua.referencePush(exports)

            if (lua.rawEqual(-1, -2)) {
                lua.pushString(DEMO_GLOBAL)
                lua.pushNil()
                lua.rawSet(globals)
            }
        } finally {
            lua.setTop(initialTop)
        }
    }
}

internal fun ILua.setFunction(table: Int, name: String, callback: LuaCallback) {
    pushCFunction(callback)
    setField(table, name)
}
