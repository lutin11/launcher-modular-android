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

/// Lit une variable d'environnement en traitant la chaine vide comme absente.
///
/// GitHub Actions expose les secrets manquants (PR de forks) en variables
/// vides, et un mot de passe vide ferait echouer la signature plus loin.
/// Les espaces autour de la valeur (copie depuis un fichier, retour ligne
/// collé par `gh secret set`) sont retirés : ils rendent un alias introuvable
/// dans le keystore.
///
/// @param name nom exact de la variable d'environnement
/// @return sa valeur nettoyee non vide, ou null
fun environmentValue(name: String): String? =
    providers.environmentVariable(name).orNull
        ?.trim()
        ?.takeIf { it.isNotBlank() }

// Signature de release pilotee par l'environnement : la CI decode le
// keystore depuis les secrets GitHub, un build local peut exporter les
// quatre variables. Si l'une manque, assembleRelease reste non signe (build
// reproductible F-Droid) : aucun secret n'est jamais commite ici.
val releaseKeystorePath = environmentValue("RELEASE_KEYSTORE_PATH")
val releaseKeystorePassword = environmentValue("RELEASE_KEYSTORE_PASSWORD")
val releaseKeyAlias = environmentValue("RELEASE_KEY_ALIAS")
val releaseKeyPassword = environmentValue("RELEASE_KEY_PASSWORD")
val releaseSigningConfigured = listOf(
    releaseKeystorePath,
    releaseKeystorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { it != null }

android {
    namespace = "io.github.lutin11.launchermodular"
    // compileSdk 37 : exige par les androidx 2026. targetSdk 36 (lot de
    // release) : l'app est deja edge-to-edge (enableEdgeToEdge + padding
    // d'insets safeDrawing/navigationBars) et ne s'est jamais exemptee par
    // windowOptOutEdgeToEdgeEnforcement ; le retour predictif passe par les
    // BackHandler androidx, l'API supportee, activee explicitement dans le
    // manifeste ; aucune orientation ni proportion fixee n'est declaree,
    // done la regle 36 sur grands ecrans ne la concerne pas.
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "io.github.lutin11.launchermodular"
        minSdk = 26
        targetSdk = 36
        versionCode = 28
        versionName = "0.15.2"
    }

    // Creee uniquement quand les quatre variables sont fournies : sinon la
    // tache validateSigningRelease echouerait sur un keystore inexistant.
    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // null hors signature : l'APK sort en app-release-unsigned.apk.
            signingConfig = signingConfigs.findByName("release")
            // R8 active (audit P3-9, lot de release) : -74 % sur l'APK
            // mesure (8,2 Mo -> 2,1 Mo), builds reproductibles verifies au
            // meme sha256 (protocole ARCHITECTURE §12), runtime verifie sur
            // appareil avec l'APK minifie. Archiver mapping.txt avec le
            // build publie : sans lui, les traces de crash sont illisibles.
            isMinifyEnabled = true
            isShrinkResources = true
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
