import gmod.kt.ModuleExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
}

repositories {
    mavenCentral()
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

val gmodModule = extensions.create<ModuleExtension>("gmodModule").apply {
    compileAgainstApi.convention(true)
    apiJar.convention(layout.projectDirectory.file("../gmod-kt-core/build/libs/gmod-kt-api.jar"))
}

configurations.compileOnly {
    val externalApi = gmodModule.apiCoordinates.map { project.dependencies.create(it) }
        .orElse(gmodModule.apiJar.map { project.dependencies.create(files(it.asFile)) })
    dependencies.addAllLater(gmodModule.compileAgainstApi.flatMap { enabled ->
        if (enabled) externalApi.map { listOf(it) } else providers.provider { emptyList() }
    })
}

tasks.jar {
    archiveFileName.set("${project.name}.jar")
}
