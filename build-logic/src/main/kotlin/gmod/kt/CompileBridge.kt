package gmod.kt

import java.io.File
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

val windowsBuildHost = System.getProperty("os.name").startsWith("Windows")

abstract class JniBridgeExtension {
    /** Server bitness. Defaults to -Parch or -PgmodBits, then 64. */
    abstract val architecture: Property<String>

    /** Facepunch include directory. Set -PgmodHeaders to point to a separate checkout. */
    abstract val headers: DirectoryProperty

    /** JDK for the JNI headers. Defaults to JAVA_HOME or the Gradle JVM's home. */
    abstract val jdkHome: Property<String>

    /** C++ compiler flags shared by the production and fixture bridge builds. */
    abstract val compilerArgs: ListProperty<String>
}

abstract class CompileBridge @Inject constructor(
    private val execOperations: ExecOperations,
) : DefaultTask() {
    @get:InputDirectory
    abstract val sources: DirectoryProperty

    @get:InputDirectory
    abstract val headers: DirectoryProperty

    @get:Input
    abstract val architecture: Property<String>

    @get:Input
    abstract val jdkHome: Property<String>

    @get:Input
    abstract val compilerArgs: ListProperty<String>

    private val jniPlatform = if (windowsBuildHost) "win32" else "linux"

    @get:InputFiles
    val jniHeaders: List<File>
        get() = listOf(File(jdkHome.get(), "include/jni.h"), File(jdkHome.get(), "include/$jniPlatform/jni_md.h"))

    @get:OutputFile
    abstract val library: RegularFileProperty

    @TaskAction
    fun compile() {
        val include = File(jdkHome.get(), "include")
        require(include.resolve("jni.h").isFile) { "Set JAVA_HOME to a full JDK 21+ (not a JRE)" }

        val headerDir = headers.get().asFile
        require(headerDir.resolve("GarrysMod/Lua/Interface.h").isFile) {
            "Clone Facepunch/gmod-module-base with --branch development, or set -PgmodHeaders=/path/to/include"
        }

        val output = library.get().asFile
        output.parentFile.mkdirs()
        val nativeSources = sources.get().asFileTree.matching { include("*.cpp") }
            .files.sorted().map { it.absolutePath }

        val bits = architecture.get()
        val nativeIncludes = listOf(headerDir, include, include.resolve(jniPlatform)).map { it.absolutePath }
        val command = if (windowsBuildHost) {
            val machine = if (bits == "32") "X86" else "X64"
            listOf("cl") + compilerArgs.get() + nativeIncludes.map { "/I$it" } + nativeSources +
                listOf("/Fe${output.absolutePath}", "/link", "/MACHINE:$machine", "/INCREMENTAL:NO")
        } else {
            listOf("g++", "-m$bits") + compilerArgs.get() + nativeIncludes.map { "-I$it" } + nativeSources +
                listOf("-ldl", "-pthread", "-o", output.absolutePath)
        }
        execOperations.exec {
            workingDir(temporaryDir)
            commandLine(command)
        }
    }
}

fun bridgeLibraryName(architecture: String): String {
    require(architecture in listOf("32", "64")) { "arch must be 32 or 64" }
    if (windowsBuildHost) return "gmsv_kotlin_win$architecture.dll"
    return if (architecture == "32") "gmsv_kotlin_linux.dll" else "gmsv_kotlin_linux64.dll"
}
