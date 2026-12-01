package gmod.demo

import gmod.ILua

internal class CounterExample {
    private class Counter(var value: Double)

    fun register(lua: ILua, exports: Int) {
        val type = lua.createMetaTable("Counter")
        val metatable = lua.top
        lua.push(metatable)
        lua.setField(metatable, "__index")

        lua.pushCFunction {
            val counter = getUserType(1, type) as? Counter ?: argError(1, "Expected a live counter")
            counter.value += getNumber(2)
            pushNumber(counter.value)
            1
        }
        lua.setField(metatable, "add")

        lua.pushCFunction {
            setUserType(1, type, null)
            0
        }
        lua.setField(metatable, "close")
        lua.pop()

        lua.setFunction(exports, "counter") {
            pushUserType(Counter(getNumber(1)), type)
            1
        }
    }
}
