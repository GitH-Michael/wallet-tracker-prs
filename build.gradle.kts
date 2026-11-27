// Top-level build file.
// AGP 9 compiles Kotlin itself ("built-in Kotlin"); the classpath entry below pins the
// Kotlin compiler version so it matches the Compose compiler plugin.
buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
