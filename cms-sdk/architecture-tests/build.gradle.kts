// Architecture rules for the SDK, checked with Konsist on every build (./gradlew -p cms-sdk test).
// Test-only JVM module: it reads the source files, it does not link against them.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.cms.quality)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.konsist)
    testImplementation(libs.junit)
}

tasks.test {
    // Re-run when any SDK source changes, not only when this module changes.
    inputs
        .files(
            fileTree(rootDir) {
                include("cms-*/src/**/*.kt")
            },
        ).withPathSensitivity(PathSensitivity.RELATIVE)
}
