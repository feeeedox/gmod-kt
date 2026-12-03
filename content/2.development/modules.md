---
title: Module Development
description: Implement, structure, and install your own gmod-kt module using IModule.
navigation:
  title: Module Development
  order: 1
---

# Module Development

A gmod-kt module is a standard Kotlin JAR file that provides an entry class implementing the `IModule` interface.

## The `IModule` Interface

```kotlin [IModule.kt]
interface IModule {
    val name: String
    val moduleVersion: String

    fun load(lua: ILua, isServerside: Boolean, isMultithreaded: Boolean)
    fun unload(lua: ILua) {}
}
```

::field-table
---
items:
    name: "The display name of the module (used in logs and error messages)"
    moduleVersion: "Version of the module, e.g. `1.0.0`"
    load: "Initializes the module, registers Lua callbacks, and sets up resources"
    unload: "Frees up resources, e.g. jobs or connections"
---
::

::info-box{type="important"}
`load` and `unload` must leave the stack at its original height. The runtime disables the module's callbacks **before** `unload` is called.
::

The entry class requires a **public no-arg constructor** and is specified in the JAR manifest:

```text [MANIFEST.MF]
Gmod-Module-Class: com.example.ExampleModule
```

## Module Lifecycle

::timeline
    :::div{date="kotlin.load" title="Loading"}
    
    The Core opens the JAR and calls `IModule.load()` on the entry class. The module's Lua API is registered.
    
    :::

    :::div{date="Runtime" title="Active Callbacks"}

    Registered Lua callbacks run on the engine thread via JNI and access the stack through `ILua`.
    
    :::

    :::div{date="Map Change" title="Unload & Recover"}
    
    When the map changes, the Core unloads all modules and invalidates their Lua handles. The JVM remains active, the next Lua session will automatically restore the modules.
    
    :::

    :::div{date="kotlin.unload" title="Manual Unload"}
    
    `IModule.unload()` is called, even after a partially failed load, to ensure resources are cleaned up properly.
    
    :::
::

## Directory Structure

```text
garrysmod/kotlin/
├── modules/
│   ├── example.jar
│   └── example/
│       └── lib/
└── autoload.txt
```

::info-box{type="tip"}
The Core already provides the API and the Kotlin standard library, these do not need to be included separately.
::

## Load Your Module

```lua
kotlin.load("example")
kotlin.unload("example")
kotlin.status()
```

### Automatic Loading

Enter the module name (without the `.jar` extension) in `garrysmod/kotlin/autoload.txt`. This **only works** if the `000_gmod_kt.lua` autorun script is present.

::info-box{type="info"}
For logic that depends on map entities, `InitPostEntity` should be used.
::

::see-also
---
items:
  - title: "Lua API (ILua)"
    to: "/development/lua-api"
    description: "Stack-Access, Tables, Userdata and References from Kotlin."
  - title: "Examples"
    to: "/development/examples"
    description: "Ready-made modules from the Demo project."
  - title: "Utility Module"
    to: "/utility-module/setup"
    description: "Add gmod-kt-utils to your Gradle module."
---
::
