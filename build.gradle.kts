import gmod.kt.CompileBridge

plugins {
    id("gmod-kt.jni-bridge")
    id("gmod-kt.module")
    `maven-publish`
}

gmodModule {
    compileAgainstApi.set(false)
}

dependencies {
    testImplementation(kotlin("test-junit"))
}

apply(from = "gradle/api.gradle.kts")

val compileBridge = tasks.named<CompileBridge>("compileBridge")

val stageCore by tasks.registering(Sync::class) {
    group = "build"
    description = "Stage the files as they belong inside garrysmod/"
    dependsOn(tasks.named("apiJar"))
    into(layout.buildDirectory.dir("dist/garrysmod"))
    from(compileBridge.flatMap { it.library }) { into("lua/bin") }
    from("src/main/lua") { into("lua") }
    from(tasks.jar) { into("kotlin/core") }
    from(configurations.runtimeClasspath) { into("kotlin/core") }
}

tasks.build { dependsOn(stageCore) }
