import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Release signing: local `keystore.properties` (gitignored, never committed).
// GitHub Actions supplies the same key through SIGNING_* env vars — see SPEC.md.
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingProp(key: String): String? =
    providers.environmentVariable(key).orNull ?: keystoreProperties.getProperty(key)

android {
    namespace = "com.kaizenly.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kaizenly.app"
        minSdk = 28
        targetSdk = 35
        // CI passes -PkaizenlyVersionCode/-PkaizenlyVersionName for a
        // monotonic versionCode (10000 + release counter); local builds
        // keep the defaults below.
        versionCode = providers.gradleProperty("kaizenlyVersionCode").orNull?.toIntOrNull() ?: 10014
        versionName = providers.gradleProperty("kaizenlyVersionName").orNull ?: "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val storeFilePath = signingProp("SIGNING_STORE_FILE")
                ?: signingProp("storeFile")
            if (storeFilePath.isNullOrBlank()) {
                throw GradleException(
                    "Release signing not configured: keystore.properties (or SIGNING_STORE_FILE) missing. " +
                        "See SPEC.md → Release signing."
                )
            }
            storeFile = file(storeFilePath)
            storePassword = signingProp("SIGNING_STORE_PASSWORD")
                ?: signingProp("storePassword")
            keyAlias = signingProp("SIGNING_KEY_ALIAS")
                ?: signingProp("keyAlias")
            keyPassword = signingProp("SIGNING_KEY_PASSWORD")
                ?: signingProp("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ""
            isMinifyEnabled = false
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("com.android.billingclient:billing-ktx:7.1.1")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for local unit tests (the Android framework stubs it).
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
