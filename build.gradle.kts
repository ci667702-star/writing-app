plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9의 내장 Kotlin 지원이 사용할 Kotlin Gradle 플러그인 버전을 고정한다 (모듈에는 적용하지 않음).
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
