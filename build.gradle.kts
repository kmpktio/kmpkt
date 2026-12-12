import org.gradle.api.component.AdhocComponentWithVariants

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.vanniktech.publish) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.pitest) apply false
}

subprojects
    .filter { it.name.startsWith("kmpkt-") }
    .forEach { module ->
        module.pluginManager.withPlugin("info.solidsoft.pitest") {
            if (rootProject.file("arcmutate-licence.txt").exists()) {
                module.dependencies.add("pitest", libs.arcmutate.kotlin.plugin)
                module.dependencies.add("pitest", libs.arcmutate.git.plugin)
                val pitestFeatures = providers.gradleProperty("pitest.features").orNull
                if (!pitestFeatures.isNullOrBlank()) {
                    module.extensions.configure<info.solidsoft.gradle.pitest.PitestPluginExtension> {
                        features.addAll(pitestFeatures.split(",").map(String::trim).filter(String::isNotEmpty))
                    }
                }
            }
        }
        module.pluginManager.apply("com.vanniktech.maven.publish")
        module.extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
            publishToMavenCentral(automaticRelease = true)
            if (
                module.providers.gradleProperty("signingInMemoryKey").isPresent ||
                !System.getenv("ORG_GRADLE_PROJECT_signingInMemoryKey").isNullOrBlank()
            ) {
                signAllPublications()
            }
            pom {
                name.set(module.name)
                description.set("KmpKt modular Kotlin framework (${module.name}).")
                url.set("https://github.com/kmpktio/kmpkt")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }
                developers {
                    developer {
                        id.set("michaelpetri")
                        name.set("Michael Petri")
                        email.set("michelpetri@gmail.com")
                    }
                }
                scm {
                    url.set("https://github.com/kmpktio/kmpkt")
                    connection.set("scm:git:https://github.com/kmpktio/kmpkt.git")
                    developerConnection.set("scm:git:ssh://git@github.com/kmpktio/kmpkt.git")
                }
            }
        }
        module.afterEvaluate {
            val javaComponent = module.components["java"] as? AdhocComponentWithVariants
            listOf("testFixturesApiElements", "testFixturesRuntimeElements").forEach { name ->
                module.configurations.findByName(name)?.let { cfg ->
                    javaComponent?.withVariantsFromConfiguration(cfg) { skip() }
                }
            }
            module.configurations.findByName("diElements")?.let { diElements ->
                javaComponent?.addVariantsFromConfiguration(diElements) {
                    mapToMavenScope("runtime")
                }
            }
            val publishing = module.extensions.getByType(PublishingExtension::class.java)
            publishing.repositories {
                maven {
                    name = "GitHubPackages"
                    url = uri("https://maven.pkg.github.com/kmpktio/kmpkt")
                    credentials {
                        username = System.getenv("GITHUB_ACTOR") ?: module.findProperty("gpr.user") as String?
                        password = System.getenv("GITHUB_TOKEN") ?: module.findProperty("gpr.key") as String?
                    }
                }
            }
        }
    }

tasks.register("check") {
    group = "verification"
    description = "Runs all verification tasks across subprojects and the DI Gradle plugin."
    dependsOn(subprojects.filter { it.buildFile.exists() }.map { "${it.path}:check" })
    dependsOn(gradle.includedBuild("kmpkt-di-compiler-plugin").task(":check"))
}

tasks.register("pitest") {
    group = "verification"
    description = "Runs Pitest mutation tests across configured subprojects."
    dependsOn(
        subprojects
            .filter { it.buildFile.exists() && it.buildFile.readText().contains("pitest") }
            .map { "${it.path}:pitest" },
    )
}

tasks.register("publish") {
    group = "publishing"
    description = "Publishes all kmpkt modules and the DI Gradle plugin to GitHub Packages."
    dependsOn(subprojects.filter { it.name.startsWith("kmpkt-") }.map { "${it.path}:publish" })
    dependsOn(gradle.includedBuild("kmpkt-di-compiler-plugin").task(":publish"))
}

tasks.register("publishToMavenLocal") {
    group = "publishing"
    description = "Publishes all kmpkt modules and the DI Gradle plugin to Maven Local."
    dependsOn(subprojects.filter { it.name.startsWith("kmpkt-") }.map { "${it.path}:publishToMavenLocal" })
    dependsOn(gradle.includedBuild("kmpkt-di-compiler-plugin").task(":publishToMavenLocal"))
}

tasks.register("publishToMavenCentral") {
    group = "publishing"
    description = "Publishes all kmpkt modules and the DI Gradle plugin to Maven Central."
    dependsOn(subprojects.filter { it.name.startsWith("kmpkt-") }.map { "${it.path}:publishToMavenCentral" })
    dependsOn(gradle.includedBuild("kmpkt-di-compiler-plugin").task(":publishToMavenCentral"))
}
