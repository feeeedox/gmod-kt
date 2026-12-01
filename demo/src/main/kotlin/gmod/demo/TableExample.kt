package gmod.demo

import gmod.ILua
import gmod.LuaType

internal class TableExample {
    fun register(lua: ILua, exports: Int) {
        lua.createTable()
        val metatable = lua.top
        lua.push(metatable)
        lua.setField(metatable, "__index")

        lua.pushCFunction {
            getField(1, "name")
            val name = getString()
            pop()

            getField(1, "weapons")
            val count = objLen()
            pop()

            pushString("$name carries $count weapons")
            1
        }
        lua.setField(metatable, "describe")
        val loadoutMeta = lua.referenceCreate()

        lua.setFunction(exports, "loadout") {
            val name = getString(1)
            createTable()
            val loadout = top
            pushString(name)
            setField(loadout, "name")

            createTable()
            val weapons = top
            listOf("Crowbar", "Pistol").forEachIndexed { index, weapon ->
                pushNumber((index + 1).toDouble())
                pushString(weapon)
                rawSet(weapons)
            }
            setField(loadout, "weapons")

            referencePush(loadoutMeta)
            setMetaTable(loadout)
            1
        }

        lua.setFunction(exports, "totalScores") {
            checkType(1, LuaType.TABLE)
            var total = 0.0
            pushNil()
            while (next(1)) {
                total += getNumber()
                pop()
            }
            pushNumber(total)
            1
        }
    }
}
