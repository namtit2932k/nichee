import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.namnh.nichee"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.namnh.nichee"
        minSdk = 24
        targetSdk = 37
        versionCode = 10
        versionName = "1.2.0"
    }

    signingConfigs {
        getByName("debug") {
            val sharedKeystore = rootProject.file("keystore/debug.keystore")
            if (sharedKeystore.exists()) {
                storeFile = sharedKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            val releasePropsFile = rootProject.file("keystore/release.properties")
            val releaseProps = Properties().apply {
                if (releasePropsFile.exists()) {
                    releasePropsFile.inputStream().use { load(it) }
                }
            }
            val storePath = System.getenv("NICHEE_RELEASE_STORE_FILE")
                ?: releaseProps.getProperty("storeFile")
            if (!storePath.isNullOrBlank()) {
                val resolvedStore = rootProject.file(storePath)
                if (resolvedStore.exists()) {
                    storeFile = resolvedStore
                    storePassword = System.getenv("NICHEE_RELEASE_STORE_PASSWORD")
                        ?: releaseProps.getProperty("storePassword")
                    keyAlias = System.getenv("NICHEE_RELEASE_KEY_ALIAS")
                        ?: releaseProps.getProperty("keyAlias")
                    keyPassword = System.getenv("NICHEE_RELEASE_KEY_PASSWORD")
                        ?: releaseProps.getProperty("keyPassword")
                }
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile?.exists() == true) {
                signingConfig = releaseSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = false
        buildConfig = false
        shaders = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.inspector)
    implementation(libs.androidx.media3.session)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
