plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

android {
    namespace = "com.solarframe.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.solarframe.app"
        minSdk = 24
        targetSdk = 34
        val build = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.0.$build"
        // Python (with numpy) ships inside the app for these phone and emulator architectures.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    // One fixed key for every build, so a newer APK installs over an older one without uninstalling first.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

chaquopy {
    defaultConfig {
        version = "3.12"
        pip { install("numpy==1.26.2") }
    }
}

// The engineering code lives once, in /solarframe. Copy it next to the app's Python sources before every build
// (the Flask server module is left out: the app talks to the engines directly).
val syncPython by tasks.registering(Sync::class) {
    from(rootProject.file("../solarframe")) { exclude("api.py", "__pycache__", "**/*.pyc") }
    into(layout.projectDirectory.dir("src/main/python/solarframe"))
}
tasks.matching { it.name == "preBuild" || it.name.contains("PythonSources") }.configureEach { dependsOn(syncPython) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")
}
