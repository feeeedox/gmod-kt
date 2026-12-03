---
title: Lua API (ILua)
description: Reference for the stack-based ILua interface between Kotlin and Lua.
navigation:
  title: Lua API (ILua)
  order: 2
---

# Lua API (ILua)

`ILua` is the stack-based interface through which Kotlin code interacts with Lua during `load`, `unload`, or a callback.

::info-box{type="important"}
`ILua` may be used **only on the engine thread**. A call can increase the stack by a maximum of 128 slots, the stack must be balanced at the end of the function.
::

Positive stack indices start at `1`. Negative indices count from the end of the stack, with `-1` being the top value.

## Methods

## Stack Management

::field-table
---
items:
    top: "Current stack size"
    push(index): "Copies the value at index to the end of the stack"
    pop(count): "Removes count values from the end of the stack"
    insert(index): "Moves the top value to index"
    remove(index): "Removes the value at index"
    setTop(index): "Changes the stack size, new slots are filled with nil"
---
::

## Types

::field-table
---
items:
    getType(index): "Returns the SDK type ID, LuaType.NONE, if no value is available"
    getTypeName(type): "Returns the SDK name of a built-in type"
    isType(index, type): "Checks the type of a value"
    checkType(index, type): "Throws LuaException if the type is different"
---
::

## Primitive Values

Push and Get functions for Booleans, numbers, and strings:

```kotlin
fun pushBool(value: Boolean)
fun getBool(index: Int = -1): Boolean

fun pushNumber(value: Double)
fun getNumber(index: Int = -1): Double

fun pushString(value: String)
fun getString(index: Int = -1): String

fun pushBytes(value: ByteArray)
fun getBytes(index: Int = -1): ByteArray
```

::info-box{type="info"}
`pushString` / `getString` encode as **UTF-8**. `pushBytes` / `getBytes` are used for arbitrary byte content, including null bytes.
::

## Vector and Angle

```kotlin
fun pushVector(value: LuaVector)
fun getVector(index: Int = -1): LuaVector

fun pushAngle(value: LuaAngle)
fun getAngle(index: Int = -1): LuaAngle
```

`LuaVector` and `LuaAngle` are immutable snapshots, changes must be written back via `ILua`.

## Tables

::field-table
---
items:
    createTable(): "Creates an empty table and pushes it onto the stack"
    getTable(index): "Replaces the key at the end of the stack with the lookup result (takes __index into account)"
    setTable(index): "Assigns key/value pairs to the top two slots (respects __newindex)"
    getField(index, name): "Sets the value for the UTF-8 key 'name'"
    setField(index, name): "Assigns the highest value to the key 'name'"
    rawGet(index): "Same as getTable, but without __index"
    rawSet(index): "Same as setTable, but without __newindex"
    next(index): "Iterating over table keys and values"
---
::

## Metatables

```kotlin
fun getMetaTable(index: Int): Boolean
fun setMetaTable(index: Int)
fun createMetaTable(name: String): Int
fun pushMetaTable(type: Int): Boolean
```

`createMetaTable` creates a metadata table named `gmod.kt.<module-id>.<name>`.

## Function Calls

```kotlin
fun call(args: Int, results: Int = 0)
fun pCall(args: Int, results: Int = 0, errorFunction: Int = 0): Int
```

`call` is a protected call that, in the event of an error, removes the Lua error from the stack and throws a `LuaException`. `pCall`, on the other hand, returns a status code.

::info-box{type="tip"}
`ILua.MULTRET` can be passed as the `results` value to retrieve all return values.
::

## Callbacks & Closures

```kotlin
fun register(name: String, callback: LuaCallback)
fun pushCFunction(callback: LuaCallback): LuaFunction
fun pushCClosure(upvalues: Int, callback: LuaCallback): LuaFunction
fun pushUpvalue(index: Int)
fun releaseFunction(function: LuaFunction)
```

`register` creates a new, callable Lua global during `load`. `pushCClosure` consumes up to 59 upvalues from the stack.

## References & Userdata

```kotlin
fun referenceCreate(): LuaReference
fun referencePush(reference: LuaReference)
fun referenceFree(reference: LuaReference)

fun pushUserType(value: Any, type: Int)
fun getUserType(index: Int, type: Int): Any?
fun setUserType(index: Int, type: Int, value: Any?)
```

A `LuaReference` belongs to exactly one module in exactly one Lua session. Userdata is managed via a type ID created earlier with `createMetaTable`.

## Error Handling

```kotlin
fun throwError(message: String): Nothing
fun argError(argument: Int, message: String): Nothing
```

An uncaught `LuaException` in a callback causes Lua to receive `nil, error`.

## Lua-Types

`LuaType` maps the IDs from the Facepunch `ILuaBase` SDK, including:

::field-table
---
items:
    NIL: "0"
    BOOL: "1"
    NUMBER: "3"
    STRING: "4"
    TABLE: "5"
    FUNCTION: "6"
    ENTITY: "9"
    VECTOR: "10"
    ANGLE: "11"
---
::

In addition, there are special tables available via `pushSpecial(special: Special)`:

| Special | Description                      |
| :------ | :-------------------------------- |
| `GLOB`  | Global Table for the Realm        |
| `ENV`   | Current Lua environment             |
| `REG`   | Lua registry of the current state |

---

::info-box{type="help"}
The complete, annotated interface can be found in [`ILua.kt`](https://github.com/feeeedox/gmod-kt/blob/main/src/main/kotlin/gmod/ILua.kt) in the repository.
::

::reference-list
---
items:
  - title: "gmod-kt – ILua.kt (Source Code)"
    url: "https://github.com/feeeedox/gmod-kt/blob/main/src/main/kotlin/gmod/ILua.kt"
  - title: "Facepunch gmod-module-base"
    url: "https://github.com/Facepunch/gmod-module-base"
    note: "Contains the base ILuaBase-SDK."
---
::

::see-also
---
items:
  - title: "Module Development"
    to: "/development/modules"
    description: "Implement IModule and include modules."
  - title: "Examples"
    to: "/development/examples"
    description: "ILua used in example modules."
---
::