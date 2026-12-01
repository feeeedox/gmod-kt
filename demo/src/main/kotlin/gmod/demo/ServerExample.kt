package gmod.demo

import gmod.ILua
import gmod.Special

internal class ServerExample {
    fun register(lua: ILua, exports: Int) {
        lua.setFunction(exports, "playerCount") {
            pushSpecial(Special.GLOB)
            getField(-1, "player")
            getField(-1, "GetCount")
            call(0, 1)
            1
        }
    }
}
