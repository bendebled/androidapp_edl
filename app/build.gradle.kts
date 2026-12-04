plugins {
    id("com.android.application")
}

android {
    namespace = "be.edl.etatdeslieux"
    compileSdk = 34

    defaultConfig {
        applicationId = "be.edl.etatdeslieux"
        minSdk = 24          // Android 7.0 et plus récent
        targetSdk = 34
        versionCode = 4
        versionName = "1.3"
    }

    // Clé de signature fournie avec le projet : chaque nouvelle version compilée (Docker,
    // Android Studio ou GitHub) s'installe par-dessus la précédente sans perdre les données.
    signingConfigs {
        create("edl") {
            storeFile = file("edl-signature.jks")
            storePassword = "edl-etat-des-lieux"
            keyAlias = "edl"
            keyPassword = "edl-etat-des-lieux"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("edl")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("edl")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}
