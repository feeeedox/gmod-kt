<h1 align="center">
   <img src="./.github/assets/logo.png" width="70px" /> 
   <br>
      gmod-kt
   <br>
   <img src="./.github/assets/bar.png" width="600px" /> 
   <br>   
   <div align="center">
      <p></p>
      <div align="center">
         <img src="https://shieldcn.dev/group/github/stars/feeeedox/gmod-kt+github/forks/feeeedox/gmod-kt+github/license/feeeedox/gmod-kt.svg?variant=ghost&theme=zinc">
         <p></p>
         <img src="https://shieldcn.dev/flag/de.svg?theme=zinc"> <img src="https://www.shieldcn.dev/github/release/feeeedox/gmod-kt.svg?size=sm&theme=zinc">
      </div>
      <br>
   </div>
</h1>

Write Garry's Mod binary modules in Kotlin using JNI and HotSpot.

## Table of contents

- [How it works](#how-it-works)
- [Build](#build)
- [Development](#development)
    - [Base project](#base-project)
    - [Gradle](#gradle)
    - [Module structure](#module-structure)
- [Usage](#usage)
- [Lua API](#lua-api)
- [Benchmarks](#benchmarks)
- [Testing](#testing)
- [AI usage](#ai-usage)

## How it works

SRCDS loads the native bridge, which starts a HotSpot JVM inside the server.
`kotlin.load()` opens the module JAR and calls `IModule.load()` on the entry
class named in its manifest. [JVM startup](native/jvm.cpp)
[Module loading](src/main/kotlin/gmod/internal/RuntimeEngine.kt)

Registered Lua callbacks enter Kotlin through JNI on the engine thread.
Kotlin uses `ILua` to read arguments and push results onto the Lua stack.
On a map change, the core unloads modules and invalidates their Lua handles.
The JVM stays running while the next Lua session restores the modules.
[Callback bridge](native/lua_functions.cpp)

## Build

GitHub Releases contains a rolling `nightly` prerelease for branch pushes and
separate releases for pushed tags. Each ZIP contains the Linux and Windows
32-bit and 64-bit binaries, the Kotlin runtime libraries, and the Lua bootstrap.
Merge the archive's `garrysmod/` directory into your server installation.

Requirements:

- Linux with g++ or Windows with MSVC
- JDK 21+
- [Facepunch module headers](https://github.com/Facepunch/gmod-module-base)

```sh
./gradlew stageCore -Parch=64
```

On Windows, run `gradlew.bat stageCore -Parch=64` from the x64 MSVC developer
prompt. For 32-bit builds, use the x86 prompt and `-Parch=32`.

Use `-Parch=32` for 32-bit Linux servers or `-PgmodHeaders=/path/to/include`
to specify a different header location.

Copy `build/dist/garrysmod/` into your server's `garrysmod/` directory.

Set the following environment variables before starting SRCDS:

```sh
export GMOD_JAVA_HOME=/path/to/jdk
```

Alternatively, start SRCDS with `GMOD_JAVA_HOME=/path/to/java  ./srcds_run ...`.

The JDK must match the server architecture.

## Development

### Base project

You can use this base project to create your own module. It already has the
dependencies and build scripts set up. You can also use the `gmod-kt-api`
and `gmod-kt-utils` modules as dependencies in your own project. The base project is available on
GitHub: [feeeedox/gmod-kt-base](https://github.com/feeeedox/gmod-kt-base)

### Gradle

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("com.github.feeeedox.gmod-kt:gmod-kt-api:TAG")
}
```

Alternatively, build the API locally using `./gradlew apiJar`.

### Module structure

Implement [`IModule`](src/main/kotlin/gmod/IModule.kt) and specify your
entry class in the JAR manifest:

```text
Gmod-Module-Class: com.example.ExampleModule
```

Your entry class must have a public no-arg constructor.

Install your module and its dependencies as follows:

```text
garrysmod/kotlin/
├── modules/
│   ├── example.jar
│   └── example/
│       └── lib/
└── autoload.txt
```

The core already provides the API and Kotlin standard library.

## Usage

```lua
kotlin.load("example")
kotlin.unload("example")
kotlin.status()
```

Add module JAR names without `.jar` to `garrysmod/kotlin/autoload.txt`.
The core loads them from `lua/autorun/server/000_gmod_kt.lua`, so their Lua APIs
are available to later server autorun scripts. Use `InitPostEntity` for work
that depends on map entities. Loaded modules are restored after map changes.

## Lua API

- [IModule](src/main/kotlin/gmod/IModule.kt)
- [ILua](src/main/kotlin/gmod/ILua.kt)
- [Lua types](src/main/kotlin/gmod/LuaTypes.kt)
- [Examples](demo/README.md)

Only access the Lua API from the engine thread and keep the stack balanced.

## Benchmarks

These measurements come from an earlier core build on 32-bit Linux SRCDS
with Java 21. The heavy profile measured 200 ticks per case after warm-up.

| Operation                        |       Mean |        P95 |
|----------------------------------|-----------:|-----------:|
| JNI empty callback               |   0.265 µs |   0.430 µs |
| JNI addition                     |   0.328 µs |   0.546 µs |
| JNI uppercase, 21 B              |   0.855 µs |   1.299 µs |
| JNI uppercase, 4 KiB             |   6.003 µs |  10.010 µs |
| Lua xorshift, 200,000 iterations | 271.525 µs | 337.866 µs |
| JVM xorshift, 200,000 iterations | 281.243 µs | 315.725 µs |

A batch of 1,024 JNI additions took up to 0.583 ms of the 15 ms tick budget.

## Testing

```sh
./gradlew test
```

## AI usage

I used AI to help with benchmarking and the C++ JNI bridge. I write most of my
projects myself without AI. I started gmod-kt as an experiment and to give
myself a base for writing Garry's Mod modules in Kotlin, a language I enjoy.

I enjoy seeing what people create and the ideas they bring to life. To me, AI is a tool that can support the development
process, but it should never replace the creativity, understanding, and ownership behind a project.