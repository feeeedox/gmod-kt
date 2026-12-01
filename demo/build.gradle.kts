plugins {
    id("gmod-kt.module")
}

gmodModule {
    compileAgainstApi.set(false)
}

dependencies {
    compileOnly(files(rootProject.tasks.named<Jar>("apiJar")))
}

tasks.jar {
    manifest.attributes("Gmod-Module-Class" to "gmod.demo.DemoModule")
}

tasks.register<Sync>("stageDemo") {
    group = "build"
    description = "Stage the gmod-kt examples for a Garry's Mod server"
    into(layout.buildDirectory.dir("dist/garrysmod"))
    from(tasks.jar) { into("kotlin/modules") }
}
