
// Chess rules engine — pure Kotlin/JVM, no Android dependency.
//
// Keeping it separate buys two things:
//   1. Unit tests run on the JVM in a second or two, with no emulator and no Robolectric.
//   2. It cannot accidentally import an Android class, so the rules stay testable and reusable.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Java and Kotlin must target the same JVM. Kotlin's jvmToolchain(21) below drives both
// compileJava and compileKotlin; the java block is kept explicit (and aligned to 21) so the
// Kotlin Gradle plugin's JVM-target validation stays satisfied.
java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.kotlin.stdlib)
    implementation(libs.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

tasks.withType<Test> {
    maxHeapSize = "1g"
    testLogging {
        events("passed", "failed", "skipped")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }

    // Perft depth 5 is ~4.9M nodes and noticeably slower than the rest of the suite.
    // Default runs exclude it; opt in with: ./gradlew :engine:test -PincludeSlowTests=true
    val includeSlow = (findProperty("includeSlowTests") as String?)?.toBoolean() ?: false
    if (!includeSlow) {
        useJUnit {
            excludeCategories("com.developersstop.checkmate.engine.Slow")
        }
    }
}
