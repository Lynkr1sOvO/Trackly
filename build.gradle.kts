plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 内置 Kotlin 支持；这里只用来把 Kotlin Gradle 插件版本固定到版本目录中的版本
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.roborazzi) apply false
}
