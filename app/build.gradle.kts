import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.neuraldeck.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.neuraldeck.kx7m2p"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val props = Properties()
            listOf(
                rootProject.file("keystore.properties"),
                rootProject.file("key.properties"),
                file("keystore.properties"),
            ).firstOrNull { it.exists() && it.isFile }?.inputStream()?.use { props.load(it) }

            fun resolveConfig(vararg keys: String): String? {
                for (key in keys) {
                    val value = (project.findProperty(key) as? String)
                        ?: System.getProperty(key)
                        ?: System.getenv(key)
                        ?: props.getProperty(key)
                    if (!value.isNullOrBlank()) return value.trim()
                }
                return null
            }

            fun resolveExistingFile(rawPath: String): File? {
                val direct = File(rawPath)
                val candidates = if (direct.isAbsolute) {
                    listOf(direct)
                } else {
                    listOf(rootProject.file(rawPath), file(rawPath))
                }
                return candidates.firstOrNull { it.exists() && it.isFile }?.canonicalFile
            }

            val configuredPath = resolveConfig(
                "RELEASE_STORE_FILE",
                "RELEASE_KEYSTORE_PATH",
                "KEYSTORE_FILE",
                "KEYSTORE_PATH",
                "ANDROID_KEYSTORE_PATH",
                "storeFile",
            )

            var resolvedStoreFile: File? = configuredPath?.let { resolveExistingFile(it) }
                ?: listOf(
                    rootProject.file("release.keystore"),
                    file("release.keystore"),
                ).firstOrNull { it.exists() && it.isFile }

            if (resolvedStoreFile == null) {
                val base64Path = resolveConfig("RELEASE_STORE_FILE_BASE64", "storeFileBase64")
                    ?: "release.keystore.base64"
                val base64File = resolveExistingFile(base64Path)
                if (base64File != null) {
                    val decodedBytes = Base64.getMimeDecoder().decode(base64File.readText().trim())
                    val outFile = layout.buildDirectory.file("tmp/release-signing.keystore").get().asFile
                    outFile.parentFile?.mkdirs()
                    outFile.writeBytes(decodedBytes)
                    resolvedStoreFile = outFile
                }
            }

            val resolvedStorePassword = resolveConfig(
                "RELEASE_STORE_PASSWORD",
                "KEYSTORE_PASSWORD",
                "ANDROID_KEYSTORE_PASSWORD",
                "storePassword",
            )
            val resolvedKeyAlias = resolveConfig(
                "RELEASE_KEY_ALIAS",
                "KEY_ALIAS",
                "ANDROID_KEY_ALIAS",
                "keyAlias",
            )
            val resolvedKeyPassword = resolveConfig(
                "RELEASE_KEY_PASSWORD",
                "KEY_PASSWORD",
                "ANDROID_KEY_PASSWORD",
                "keyPassword",
            ) ?: resolvedStorePassword

            if (resolvedStoreFile != null) storeFile = resolvedStoreFile
            if (resolvedStorePassword != null) storePassword = resolvedStorePassword
            if (resolvedKeyAlias != null) keyAlias = resolvedKeyAlias
            if (resolvedKeyPassword != null) keyPassword = resolvedKeyPassword
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    debugImplementation(libs.androidx.ui.tooling)
}
