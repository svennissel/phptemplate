plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "it.nissel.einkauf.profile"
    compileSdk { version = release(37) }
    defaultConfig {
        minSdk = 31
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    targetProjectPath = ":app"
}

dependencies {
    implementation(libs.test.junit)
    implementation(libs.uiautomator)
    implementation(libs.benchmark.macro)
}
