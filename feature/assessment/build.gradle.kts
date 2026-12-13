plugins {
    alias(libs.plugins.library)
    alias(libs.plugins.android)
    alias(libs.plugins.compose)
}

android {
    namespace = "com.team.learning.feature.assessment"
    compileSdk = 35
    defaultConfig {
        minSdk = 29
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    testImplementation(libs.junit)
    implementation(project(":core:contract"))
    implementation(project(":core:ui"))
}
