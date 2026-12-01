package gmod.demo

import gmod.ILua
import gmod.LuaVector

internal class VectorExample {
    fun register(lua: ILua, exports: Int) {
        lua.setFunction(exports, "offset") {
            val position = getVector(1)
            val offset = getVector(2)
            pushVector(LuaVector(position.x + offset.x, position.y + offset.y, position.z + offset.z))
            1
        }
    }
}
