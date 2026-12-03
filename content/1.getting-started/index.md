---
title: Welcome to gmod-kt
description: Writing Garry's Mod Binary Modules in Kotlin. Using JNI and HotSpot.
navigation:
  title: Introduction
  order: 1
---

# gmod-kt

**gmod-kt** allows you to write Garry's Mod binary modules in **Kotlin** by embedding a HotSpot JVM directly into the
SRCDS server process via JNI.

---

## How It Works

:hatnote[This section describes the architecture at a high level.]

SRCDS loads the native bridge, which launches a HotSpot JVM within the server. `kotlin.load()` opens the module JAR and
calls `IModule.load()` on the entry class specified in the manifest.

###

Registered Lua callbacks enter Kotlin via JNI on the engine thread. Kotlin uses :highlight[`ILua`] to read arguments and
push results onto the Lua stack. When the map changes, the core unloads the modules and invalidates their Lua
handles the JVM remains active throughout this process.

::info-box{type="info"}
The JVM runs **continuously** in the server process. Only the Lua session and the loaded modules are reset when the map
changes.
::

## Features

- Kotlin module in the SRCDS process via JNI
- Stack based Lua API for Interop
- Module lifecycle with `load` / `unload` callbacks
- Support for tables, closures, userdata, references, vectors and angles

## Tech Stack

::field-table
---
items:
    Language: Kotlin
    Bridge: JNI (C++)
    Runtime: HotSpot JVM
    Build system: Gradle
---
::

## Next Steps

::link-card{to="/getting-started/installation" title="Build & Installation" description="Build Core, install server dependencies, and set the environment variables."}
::

::link-card{to="/development/modules" title="Module development" description="Implement your own module using IModule and integrate it into the server."}
::

::link-card{to="/development/lua-api" title="Lua API (ILua)" description="Reference for the ILua interface for stack access from Kotlin."}
::

