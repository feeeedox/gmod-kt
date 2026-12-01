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
         <img src="https://shieldcn.dev/group/github/stars/feeeedox/gmsv_mongo+github/forks/feeeedox/gmsv_mongo+github/license/feeeedox/gmsv_mongo.svg?variant=ghost&theme=zinc">
         <p></p>
         <img src="https://shieldcn.dev/flag/de.svg?theme=zinc"> <img src="https://www.shieldcn.dev/github/release/feeeedox/gmsv_mongo.svg?size=sm&theme=zinc">
      </div>
      <br>
   </div>
</h1>

# gmod-kt

Write Garry's Mod binary modules in Kotlin using JNI and HotSpot.

## Build

Requirements:

- Linux
- JDK 21+
- g++
- [Facepunch module headers](https://github.com/Facepunch/gmod-module-base)

```sh
./gradlew stageCore -Parch=64
```

Use `-Parch=32` for 32-bit servers or `-PgmodHeaders=/path/to/include`
to specify a different header location.

Copy `build/dist/garrysmod/` into your server's `garrysmod/` directory.

Set the following environment variables before starting SRCDS:

```sh
export GMOD_JAVA_HOME=/path/to/jdk
export LC_ALL=C.UTF-8
```

The JDK must match the server architecture.

## Development

### Gradle

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    compileOnly("ovh.fedox.gmod-kt-core:gmod-kt-api:TAG")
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

Add module names to `garrysmod/kotlin/autoload.txt` to load them on startup.
Loaded modules are restored after map changes.

## Lua API

- [IModule](src/main/kotlin/gmod/IModule.kt)
- [ILua](src/main/kotlin/gmod/ILua.kt)
- [Lua types](src/main/kotlin/gmod/LuaTypes.kt)
- [Examples](demo/README.md)

Only access the Lua API from the engine thread and keep the stack balanced.

## Testing

```sh
./gradlew test
```