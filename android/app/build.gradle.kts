plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Optional: a profile.json next to this folder (never committed) pre-fills "About you" in your own build.
val generatedAssets = layout.buildDirectory.dir("generated/profileAssets")
val copyProfile = tasks.register<Copy>("copyProfile") {
    from(rootProject.file("..")) { include("profile.json") }
    into(generatedAssets)
}

android {
    namespace = "app.applynext"
    compileSdk = 36
    defaultConfig {
        // Set applyNextAppId in ~/.gradle/gradle.properties to keep an app you installed earlier.
        applicationId = providers.gradleProperty("applyNextAppId").getOrElse("app.applynext")
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "3.1"
    }
    androidResources { localeFilters += "en" }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Personal app installed by hand, so the local debug key is enough.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    sourceSets["main"].assets.srcDir(generatedAssets)
}

tasks.named("preBuild") { dependsOn(copyProfile) }

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    testLogging.showStandardStreams = true
}
