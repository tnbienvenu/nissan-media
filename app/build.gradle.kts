plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Numéro de compilation fourni par GitHub (1 en local)
val buildNumber = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "com.exemple.lecteuraudio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.exemple.lecteuraudio"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.$buildNumber"
        buildConfigField("long", "BUILD_TIME", "${System.currentTimeMillis()}L")
    }

    // Clé de signature fixe (jamais dans le dépôt) : fournie par l'environnement (secrets GitHub).
    // Toutes les versions portent la même signature : chaque APK s'installe par-dessus le précédent.
    val keystoreFile = System.getenv("NM_KEYSTORE_FILE")
    val hasKey = keystoreFile != null && file(keystoreFile).exists()
    signingConfigs {
        if (hasKey) {
            create("perso") {
                storeFile = file(keystoreFile!!)
                storePassword = System.getenv("NM_KEYSTORE_PASSWORD")
                keyAlias = "nissanmedia"
                keyPassword = System.getenv("NM_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (hasKey) signingConfig = signingConfigs.getByName("perso")
        }
        release {
            isMinifyEnabled = false
            if (hasKey) signingConfig = signingConfigs.getByName("perso")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation("androidx.palette:palette-ktx:1.0.0")
    // Moteur audio
    val media3 = "1.5.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // Décodeurs FFmpeg précompilés (ALAC, APE, WMA, AC3, DTS...) — version alignée sur media3
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    // Interface
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")

    // Tests du moteur de sonie (JVM)
    testImplementation("junit:junit:4.13.2")
}
