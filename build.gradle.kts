// The three move together: Kotlin here is the version Android Gradle plugin 9.6 is built with. Compiling Kotlin is part of
// the Android plugin since 9.0, so there is no separate Kotlin plugin.
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    }
}
plugins {
    id("com.android.application") version "9.6.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
