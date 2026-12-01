package gmod.demo

import gmod.ILua

internal class SimpleTableExample {
    fun register(lua: ILua, exports: Int) {
        lua.pushCFunction {
            getField(1, "name")
            1
        }
        val getName = lua.referenceCreate()

        lua.setFunction(exports, "player") {
            val name = getString(1)
            createTable()
            val player = top

            pushString(name)
            setField(player, "name")
            referencePush(getName)
            setField(player, "GetName")
            1
        }
    }
}
