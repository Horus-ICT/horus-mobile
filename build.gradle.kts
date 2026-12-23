// The three move together. This set is one JetBrains lists as fully supported (Kotlin 2.5.0: Android plugin up to 9.4.1,
// Gradle 8.14 to 9.8.1), and Android plugin 9.4 needs Gradle 9.6 or newer. Compiling Kotlin is part of
// the Android plugin since 9.0, so there is no separate Kotlin plugin.
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}
plugins {
    id("com.android.application") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
