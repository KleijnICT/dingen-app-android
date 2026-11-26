plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

tasks.test {
    // The conformance test set is vendored in spec/conformance.
    systemProperty("dingen.conformance.dir", rootProject.file("spec/conformance").absolutePath)
    inputs.dir(rootProject.file("spec/conformance"))
    // Opt-in integration test against a local Dingen server.
    listOf("DINGEN_TEST_SERVER", "DINGEN_TEST_EMAIL", "DINGEN_TEST_PASSWORD").forEach { name ->
        System.getenv(name)?.let { environment(name, it) }
        inputs.property(name, System.getenv(name) ?: "")
    }
    testLogging {
        events("failed")
        showStandardStreams = false
    }
}
