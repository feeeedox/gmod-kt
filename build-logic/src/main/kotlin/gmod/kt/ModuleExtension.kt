package gmod.kt

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property

abstract class ModuleExtension {
    /** Turn off the compile-only API dependency in the project that builds it. */
    abstract val compileAgainstApi: Property<Boolean>

    /** Maven coordinates for the API, when compiling against a published release. */
    abstract val apiCoordinates: Property<String>

    /** Local API jar used when no Maven coordinates are set. */
    abstract val apiJar: RegularFileProperty
}
