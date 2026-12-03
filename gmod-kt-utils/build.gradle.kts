import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("gmod-kt.module")
    `maven-publish`
}

gmodModule {
    compileAgainstApi.set(false)
}

dependencies {
    val apiJar = files(rootProject.tasks.named<Jar>("apiJar"))
    compileOnly(apiJar)
    testImplementation(apiJar)
    testImplementation(kotlin("test-junit"))
}

java {
    withSourcesJar()
}

val apiPublication = rootProject.extensions.getByType<PublishingExtension>()
    .publications.named<MavenPublication>("gmodApi")

publishing {
    publications.register<MavenPublication>("gmodUtils") {
        val api = apiPublication.get()
        groupId = api.groupId
        artifactId = "gmod-kt-utils"
        version = api.version
        artifact(tasks.jar)
        artifact(tasks.named("sourcesJar"))
    }
}
