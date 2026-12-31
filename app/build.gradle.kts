import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.fufu.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fufu.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 20
        versionName = "0.1.19-android"
    }

    signingConfigs {
        create("release") {
            val storePath = localProps.getProperty("FUFU_STORE_FILE")
            if (!storePath.isNullOrBlank()) {
                storeFile = file(storePath)
                storePassword = localProps.getProperty("FUFU_STORE_PASSWORD")
                keyAlias = localProps.getProperty("FUFU_KEY_ALIAS")
                keyPassword = localProps.getProperty("FUFU_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (!localProps.getProperty("FUFU_STORE_FILE").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    packaging {
        resources {
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
    lint {
        // Kotlin 2.2 + AGP 8.7.3 下 lifecycle lint detector 与 KaCallableMemberCall 不兼容
        disable += "NullSafeMutableLiveData"
    }
}

val apksignerPath = localProps.getProperty("FUFU_APKSIGNER")
val zipalignPath = localProps.getProperty("FUFU_ZIPALIGN")
val storePath = localProps.getProperty("FUFU_STORE_FILE")

tasks.register("signReleaseV1V2V3") {
    group = "signing"
    description = "Re-sign release APK with V1 + V2 + V3 schemes via apksigner"
    onlyIf { !storePath.isNullOrBlank() && !apksignerPath.isNullOrBlank() && !zipalignPath.isNullOrBlank() }
    doLast {
        val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        val aligned = layout.buildDirectory.file("outputs/apk/release/app-release-aligned.apk").get().asFile
        exec { commandLine(zipalignPath, "-p", "-f", "4", apk.absolutePath, aligned.absolutePath) }
        exec {
            commandLine(
                apksignerPath, "sign",
                "--ks", storePath,
                "--ks-type", "JKS",
                "--ks-key-alias", localProps.getProperty("FUFU_KEY_ALIAS"),
                "--ks-pass", "pass:" + localProps.getProperty("FUFU_STORE_PASSWORD"),
                "--key-pass", "pass:" + localProps.getProperty("FUFU_KEY_PASSWORD"),
                "--v1-signing-enabled", "true",
                "--v2-signing-enabled", "true",
                "--v3-signing-enabled", "true",
                "--v4-signing-enabled", "false",
                "--out", apk.absolutePath,
                aligned.absolutePath
            )
        }
        aligned.delete()
    }
}

afterEvaluate {
    tasks.named("assembleRelease") { finalizedBy("signReleaseV1V2V3") }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.2")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.github.kyant0:backdrop:1.0.4")
    implementation("io.github.kyant0:capsule:2.1.2")
}
