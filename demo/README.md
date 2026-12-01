# gmod-kt demo

Build the core and the demo from the repository root with the
[build prerequisites](../README.md#build-and-install).

```sh
./gradlew stageCore :demo:stageDemo
```

Copy the contents of `build/dist/garrysmod/` and
`demo/build/dist/garrysmod/` into the server's `garrysmod/`. Start the server
and load the demo in its console.

```text
lua_run assert(kotlin.load("demo"))
```

Loading the module exposes its functions in the `demo` table. You can paste a
one-line example into the server console with `lua_run`.

## Simple table

`demo.player` returns a Lua table with a name and a Kotlin method. The colon in
`player:GetName()` passes the table as the first argument.
[SimpleTableExample.kt](src/main/kotlin/gmod/demo/SimpleTableExample.kt)

```lua
local player = demo.player("Alex")
print(player:GetName()) -- Alex
```

## Tables

Builds a loadout with a nested weapons list and a shared method through
`__index`. The score example reads a Lua table with `next`.
[TableExample.kt](src/main/kotlin/gmod/demo/TableExample.kt)

```lua
local kit = demo.loadout("Scout")
table.insert(kit.weapons, "Shotgun")
print(kit.weapons[1], kit:describe()) -- Crowbar    Scout carries 3 weapons
print(demo.totalScores({ red = 5, blue = 7 })) -- 12
```

## Functions and closures

Calls a Lua function from Kotlin and returns a Kotlin closure to Lua. The
closure gets its multiplier from an upvalue and is shared through a Lua reference.
[FunctionExample.kt](src/main/kotlin/gmod/demo/FunctionExample.kt)

```lua
print(demo.apply(function(value) return value + 5 end, 10)) -- 15

local double = demo.doubler()
print(double(8)) -- 16
```

## Kotlin objects as userdata

Stores a Kotlin counter in Lua userdata. `add` returns the new value and
`close` releases the Kotlin object.
[CounterExample.kt](src/main/kotlin/gmod/demo/CounterExample.kt)

```lua
local counter = demo.counter(5)
print(counter:add(2)) -- 7
print(counter:add(3)) -- 10
counter:close()
```

## Vectors

Reads two GMod vectors in Kotlin and returns a new vector with the offset applied.
[VectorExample.kt](src/main/kotlin/gmod/demo/VectorExample.kt) · [Garry's Mod Wiki](https://wiki.facepunch.com/gmod/Global.Vector)

```lua
local position = demo.offset(Vector(1, 2, 3), Vector(5, 0, 0))
print(position) -- 6.000000 2.000000 3.000000
```

## Garry's Mod API

Looks up `player.GetCount` in the Lua globals and calls it from Kotlin.
[ServerExample.kt](src/main/kotlin/gmod/demo/ServerExample.kt) · [Garry's Mod Wiki](https://wiki.facepunch.com/gmod/player.GetCount)

```lua
print(demo.playerCount())
```

## Tests

Run the JVM tests from the repository root with JDK 21 or newer.

```sh
./gradlew test
```
