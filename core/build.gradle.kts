import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The app's rules, with no UI and no storage: a plain Kotlin library with no dependencies,
// so it builds and tests on any machine with a JDK, without the Android SDK.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Java 17 bytecode, the same as the app, from whatever JDK runs the build.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
}
