plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.aurumworks.webvirtcloud"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aurumworks.webvirtcloud"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.3.1"
    }

    signingConfigs {
        create("release") {
            val store = project.findProperty("WVC_STORE_FILE") as String?
            if (store != null) {
                storeFile = file(store)
                storePassword = project.findProperty("WVC_STORE_PASSWORD") as String?
                keyAlias = project.findProperty("WVC_KEY_ALIAS") as String?
                keyPassword = project.findProperty("WVC_KEY_PASSWORD") as String?
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Never fall back to the debug key for releases: a debug-signed release cannot
            // update an installed release build, and must not be published.
            signingConfig = if (project.hasProperty("WVC_STORE_FILE")) {
                signingConfigs.getByName("release")
            } else {
                null
            }
        }
    }

    val signingProps = listOf("WVC_STORE_FILE", "WVC_STORE_PASSWORD", "WVC_KEY_ALIAS", "WVC_KEY_PASSWORD")
    val missingSigningProps = signingProps.filter { !project.hasProperty(it) }
    if (missingSigningProps.isNotEmpty()) {
        // Fail only when a release artifact is actually being built; debug/test tasks stay usable
        // on machines without the release keystore.
        tasks.matching {
            it.name == "assembleRelease" || it.name == "bundleRelease" ||
                it.name == "packageRelease" || it.name == "packageReleaseBundle" ||
                it.name == "validateSigningRelease"
        }.configureEach {
            doFirst {
                throw GradleException(
                    "Release signing is not configured: missing ${missingSigningProps.joinToString(", ")} " +
                        "in ~/.gradle/gradle.properties (or pass them with -P). " +
                        "Refusing to build an unsigned or debug-signed release."
                )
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
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
