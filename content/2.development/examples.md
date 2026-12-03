---
title: Examples
description: Sample modules from the gmod-kt demo project with Kotlin and Lua code.
navigation:
  title: Examples
  order: 3
---

# Examples
:hatnote[All examples are taken from the `demo` module in the gmod-kt repository.]

To build and load the demo module:

```bash
./gradlew stageCore :demo:stageDemo
```

```lua
lua_run assert(kotlin.load("demo"))
```

When the module is loaded, its functions become available in the global `demo` table.

## Simple Table

`demo.player` returns a Lua table containing a name and a Kotlin method. The colon in `player:GetName()` passes the table as the first argument.

::tabs
    :::div{title="Lua"}
    ```lua
    local player = demo.player("Alex")
    print(player:GetName()) -- Alex
    ```
    :::
    :::div{title="Kotlin"}
    ```kotlin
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
    ``` 
    :::
::

## Tables

Build a loadout with a nested weapon list and a shared method via `__index`. The score example reads a Lua table using `next`.

::tabs
    :::div{title="Lua"}
    ```lua
    local kit = demo.loadout("Scout")
    table.insert(kit.weapons, "Shotgun")
    print(kit.weapons[1], kit:describe()) -- Crowbar    Scout carries 3 weapons
    print(demo.totalScores({ red = 5, blue = 7 })) -- 12
    ```
    :::
    :::div{title="Kotlin"}
    ```kotlin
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
    ``` 
    :::
::

## Functions & Closures

Calls a Lua function from Kotlin and returns a Kotlin closure to Lua. The closure obtains its multiplier from an upvalue and is divided using a Lua reference.

::tabs
    :::div{title="Lua"}
    ```lua
    print(demo.apply(function(value) return value + 5 end, 10)) -- 15
    
    local double = demo.doubler()
    print(double(8)) -- 16
    ```
    :::
    :::div{title="Kotlin"}
    ```kotlin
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
    ``` 
    :::
::

## Kotlin Objects as Userdata

Stores a Kotlin counter in Lua user data. `add` returns the new value `close` releases the Kotlin object.


::tabs
    :::div{title="Lua"}
    ```lua
    local counter = demo.counter(5)
    print(counter:add(2)) -- 7
    print(counter:add(3)) -- 10
    counter:close()
    ```
    :::
    :::div{title="Kotlin"}
    ```kotlin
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
    ``` 
    :::
::

::info-box{type="alert"}
After `close()`, the Userdata object is invalidated. Any further method calls on it will fail.
::

## Vectors

Reads two GMod vectors in Kotlin and returns a new vector with the offset applied.

::tabs
:::div{title="Lua"}
```lua
local position = demo.offset(Vector(1, 2, 3), Vector(5, 0, 0))
print(position) -- 6.000000 2.000000 3.000000
```
:::
    :::div{title="Kotlin"}
    ```kotlin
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
    ``` 
    :::
::

## Garry's-Mod-API

Search for `player.GetCount` in the Lua globals and call the function from Kotlin.

::tabs
:::div{title="Lua"}
```lua
print(demo.playerCount())
```
:::
:::div{title="Kotlin"}
```kotlin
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
```
:::
::

:::info-box{type="info"}
You can find the complete source code for all examples in the `demo` module of the gmod-kt repository: [gmod-kt Demo – Source Code](https://github.com/feeeedox/gmod-kt/tree/main/demo)
:::

::see-also
---
items:
  - title: "Lua API (ILua)"
    to: "/development/lua-api"
    description: "A detailed look at the ILua methods used here."
  - title: "Module Development"
    to: "/development/modules"
    description: "How a custom module is structured."
  - title: "Utility Module Examples"
    to: "/utility-module/lua-helpers"
    description: "Export functions, call Lua libraries, and convert tables with gmod-kt-utils."
---
::
