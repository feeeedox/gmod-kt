---
title: Build & Installation
description: Build, install, and configure gmod-kt on the SRCDS server.
navigation:
  title: Installation
  order: 2
---

# Build & Installation

:hatnote[This page describes how to build the core and set it up on an SRCDS server.]

## Requirements

::field-table
---
items:
    OS: "Linux (g++) or Windows (MSVC)"
    JDK: "21 or newer"
    Header: "Facepunch gmod-module-base"
---
::

::info-box{type="important"}
The JDK version used must match the **server architecture** (32-bit or 64-bit JDK).
::

## Build The Core

::steps
    :::div{title="Prepare Repository"}
    Make sure that the [Facepunch module headers](https://github.com/Facepunch/gmod-module-base) are available, either in the default path or via `-PgmodHeaders`.
    :::
    :::div{title="Start Build"}
    Build the core for the target architecture, use `-Parch=32` for 32-bit or `-Parch=64` for 64-bit.

    ```bash
    ./gradlew stageCore -Parch=64
    ```
    ::: 
    :::div{title="Copy Files"}
    Copy `build/dist/garrysmod` into the `garrysmod` folder of your server.
    ::: 
    :::div{title="Set Environment Variables"}
    Set `GMOD_JAVA_HOME` to the JDK path, before starting the server:
    
    ```bash
    export GMOD_JAVA_HOME=/path/to/jdk
    ```
    :::
::

## Platform Specific Notes

::tabs
    :::div{title="Linux"}
    Linux builds require `g++`. For 32-bit servers, use `-Parch=32`:
    
    ```bash
    ./gradlew stageCore -Parch=32
    ```
    :::
    :::div{title="Windows"}
    Windows builds require MSVC. For 32-bit servers, use `-Parch=32`:
    ```bash
    gradlew.bat stageCore -Parch=32
    ```
    :::
::

## Releases

GitHub Releases includes a rolling `nightly` prerelease for branch pushes, as well as separate releases for pushed tags.

::field-table
---
items:
    Content: "Linux- and Windows-Binaries (32-/64-Bit)"
    Additional: "Kotlin-Runtime-Libraries und Lua-Bootstrap"
    Installation: "Merge garrysmod/-Folder into your server."
---
::

::see-also
---
items:
  - title: "Module Development"
    to: "/development/modules"
    description: "Implement IModule and integrate the module into your server."
  - title: "Lua API (ILua)"
    to: "/development/lua-api"
    description: "Reference of the stack-based Lua API."
---
::
