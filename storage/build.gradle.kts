plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.sqldelight)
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

sqldelight {
    databases {
        create("ReplicaDatabase") {
            packageName.set("app.dingen.storage.db")
        }
    }
}

dependencies {
    api(project(":core"))
    api(libs.sqldelight.runtime)
    testImplementation(libs.junit)
    testImplementation(libs.sqldelight.jdbc.driver)
}

tasks.test {
    // Opt-in integration test against a local Dingen server; see README.md.
    listOf("DINGEN_TEST_SERVER", "DINGEN_TEST_EMAIL", "DINGEN_TEST_PASSWORD").forEach { name ->
        System.getenv(name)?.let { environment(name, it) }
        inputs.property(name, System.getenv(name) ?: "")
    }
    testLogging {
        events("failed", "skipped")
    }
}
