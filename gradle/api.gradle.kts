import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

val main = the<SourceSetContainer>().named("main")

val apiJar = tasks.register<Jar>("apiJar") {
    group = "build"
    description = "Public API for separate Kotlin modules"
    dependsOn(tasks.named("classes"))
    archiveFileName.set("gmod-kt-api.jar")
    from(main.map { it.output }) {
        include("gmod/*.class", "META-INF/*.kotlin_module")
    }
}

val apiSourcesJar = tasks.register<Jar>("apiSourcesJar") {
    group = "build"
    description = "Package public Kotlin sources for IDE documentation"
    archiveFileName.set("gmod-kt-api-sources.jar")
    archiveClassifier.set("sources")
    from("src/main/kotlin") {
        include("gmod/*.kt")
    }
}

extensions.configure<PublishingExtension> {
    publications.register<MavenPublication>("gmodApi") {
        groupId = providers.gradleProperty("apiGroup").orElse("ovh.fedox").get()
        artifactId = "gmod-kt-api"
        version = providers.gradleProperty("apiVersion")
            .orElse(providers.environmentVariable("VERSION"))
            .orElse("0.0.0-SNAPSHOT")
            .get()
        artifact(apiJar)
        artifact(apiSourcesJar)
    }
}
