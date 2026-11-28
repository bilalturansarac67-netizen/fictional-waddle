plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hamsi.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.hamsi.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // MediaPipe LLM Inference (Google: bakım modunda ama çalışıyor)
    implementation("com.google.mediapipe:tasks-genai:0.10.+")
}
