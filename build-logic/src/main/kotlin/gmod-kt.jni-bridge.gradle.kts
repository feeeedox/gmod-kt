import gmod.kt.CompileBridge
import gmod.kt.JniBridgeExtension
import gmod.kt.bridgeLibraryName
import gmod.kt.windowsBuildHost

val archArg = providers.gradleProperty("arch").orNull
val bitsArg = providers.gradleProperty("gmodBits").orNull
require(archArg == null || bitsArg == null || archArg == bitsArg) {
    "Conflicting -Parch and -PgmodBits values"
}
val arch = archArg ?: bitsArg ?: "64"
require(arch in listOf("32", "64")) { "arch must be 32 or 64" }

val jniBridge = extensions.create<JniBridgeExtension>("jniBridge").apply {
    architecture.convention(arch)
    headers.convention(
        layout.dir(providers.gradleProperty("gmodHeaders").map { file(it) })
            .orElse(layout.projectDirectory.dir("gmod-module-base/include")),
    )
    jdkHome.convention(providers.environmentVariable("JAVA_HOME").orElse(System.getProperty("java.home")))
    compilerArgs.convention(
        if (windowsBuildHost) {
            listOf("/nologo", "/std:c++17", "/O2", "/LD", "/MT", "/EHsc")
        } else {
            listOf(
                "-std=c++17", "-O2", "-shared", "-fPIC", "-fvisibility=hidden",
                "-fno-exceptions", "-fno-rtti", "-Wl,-z,nodelete",
            )
        },
    )
}

tasks.withType<CompileBridge>().configureEach {
    sources.convention(layout.projectDirectory.dir("native"))
    headers.convention(jniBridge.headers)
    architecture.convention(jniBridge.architecture)
    jdkHome.convention(jniBridge.jdkHome)
    compilerArgs.convention(jniBridge.compilerArgs)
}

tasks.register<CompileBridge>("compileBridge") {
    group = "build"
    library.set(layout.buildDirectory.file(architecture.map { "native/${bridgeLibraryName(it)}" }))
}
