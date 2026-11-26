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
    testLogging {
        events("failed")
        showStandardStreams = false
    }
}
