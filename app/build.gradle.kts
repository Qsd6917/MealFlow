import java.time.LocalDate
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

// Allow a fresh set of intermediates when the normal build directory is locked.
if (providers.environmentVariable("MEALFLOW_ISOLATED_BUILD").orNull == "1") {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/isolated"))
}

android {
    namespace = "com.example.nutritracker"
    compileSdk = 35

    // 从 version.properties 读取版本号
    fun loadVersionProps(): Map<String, String> {
        val props = mutableMapOf<String, String>()
        val versionFile = rootProject.file("version.properties")
        if (versionFile.exists()) {
            versionFile.forEachLine { line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("#") && trimmed.contains("=")) {
                    val (key, value) = trimmed.split("=", limit = 2)
                    props[key.trim()] = value.trim()
                }
            }
        }
        return props
    }
    val versionProps = loadVersionProps()

    defaultConfig {
        applicationId = "dev.qdy.mealdiary"
        minSdk = 26
        targetSdk = 35
        versionCode = (versionProps["VERSION_CODE"] ?: "1").toInt()
        versionName = versionProps["VERSION_NAME"] ?: "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }

    @Suppress("DEPRECATION")
    applicationVariants.all {
        val variant = this
        variant.outputs.all {
            val output = this as? com.android.build.gradle.api.ApkVariantOutput
            val dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
            output?.outputFileName = "MealFlow_v${variant.versionName}_c${variant.versionCode}_${variant.buildType.name}_$dateStr.apk"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)

    // CameraX
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Network
    implementation(libs.okhttp)
    implementation(libs.gson)

    // Image loading & Cropping
    implementation(libs.coil.compose)
    implementation("com.github.SmartToolFactory:Compose-Cropper:0.5.0")

    // WorkManager & Glance Widget
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.documentfile)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
    val testTemp = temporaryDir.resolve("jvm")
    systemProperty("java.io.tmpdir", testTemp.absolutePath)
    doFirst { testTemp.mkdirs() }
}
