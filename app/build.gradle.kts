plugins {
    alias(libs.plugins.app)
    alias(libs.plugins.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val brandName = "织时有序 · TimeWeave"

android {
    namespace = "com.team.learning"
    compileSdk = 35
    defaultConfig {
        resValue("string", "brand_name", brandName)
        resValue("string", "brand_slogan", "让零碎有序，让成长连续")
        resValue("string", "brand_slogan_en", "Weave time into growth")
        minSdk = 29
        applicationId = "com.team.learning"
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            resValue("string", "app_name", "$brandName（开发版）")
        }
        create("device") {
            dimension = "environment"
            resValue("string", "app_name", brandName)
        }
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
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":core:ai"))
    implementation(project(":core:platform"))
    implementation(project(":feature:assessment"))
    implementation(project(":feature:planner"))
    implementation(project(":feature:bucket"))
    implementation(project(":feature:coach"))
    implementation(project(":feature:session"))
    "devImplementation"(project(":testing"))
    implementation(libs.activity)
    implementation(libs.navigation)
    implementation(libs.viewmodel)
    implementation(libs.lifecycle)
    implementation(libs.icons)
    implementation(libs.hilt)
    ksp(libs.hiltCompiler)
}
