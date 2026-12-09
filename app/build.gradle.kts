import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // AGP 9 embeds Kotlin support: the kotlin-android plugin is gone, only
    // the Compose compiler plugin stays (it is still required).
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Kotlin 2.5 rejects android.kotlinOptions: the compiler DSL lives here.
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

android {
    namespace = "io.github.lutin11.launchermodular"
    // compileSdk 37 : exige par les androidx 2026 ; targetSdk reste 35
    // (la cible 36 impose l'edge-to-edge et reclame une verification
    // appareil, reportee au lot de release).
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "io.github.lutin11.launchermodular"
        minSdk = 26
        targetSdk = 35
        versionCode = 28
        versionName = "0.15.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Builds reproductibles (F-Droid) : ne pas embarquer le chemin
            // local du depot git dans META-INF/version-control-info.textproto.
            vcsInfo.include = false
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

    testOptions {
        // Robolectric : les tests JVM des parseurs XML/ICS et des stores ont
        // besoin du vrai framework (Xml.newPullParser, Uri.decode,
        // SharedPreferences, filesDir) sans appareil.
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        // Signalements preexistants enregistres dans le baseline : lint ne
        // bloque la construction que sur les nouveaux problemes.
        baseline = file("lint-baseline.xml")
    }

    buildFeatures {
        compose = true
        // AppLog guards on BuildConfig.DEBUG (audit P3-10).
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
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.okhttp)

    debugImplementation(libs.androidx.ui.tooling)

    // Tests JVM uniquement (aucun effet sur l'APK) : fonctions pures et
    // garde de redirection ; mockwebserver est l'artefact de test d'OkHttp.
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.robolectric)
}

// Builds reproductibles (F-Droid) : la generation de baseline.prof/.profm
// (taches ArtProfile) n'est pas deterministe selon la machine et le nombre
// de coeurs. Desactivee, comme recommande dans la doc F-Droid.
tasks.whenTaskAdded {
    if (name.contains("ArtProfile")) {
        enabled = false
    }
}
