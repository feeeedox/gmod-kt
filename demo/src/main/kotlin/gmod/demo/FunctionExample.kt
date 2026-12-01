package gmod.demo

import gmod.ILua
import gmod.LuaType

internal class FunctionExample {
    fun register(lua: ILua, exports: Int) {
        lua.setFunction(exports, "apply") {
            checkType(1, LuaType.FUNCTION)
            val value = getNumber(2)
            push(1)
            pushNumber(value)
            call(1, 1)
            1
        }

        lua.pushNumber(2.0)
        lua.pushCClosure(1) {
            val value = getNumber(1)
            pushUpvalue(1)
            val factor = getNumber()
            pop()

            pushNumber(value * factor)
            1
        }
        val doubler = lua.referenceCreate()

        lua.setFunction(exports, "doubler") {
            referencePush(doubler)
            1
        }
    }
}
