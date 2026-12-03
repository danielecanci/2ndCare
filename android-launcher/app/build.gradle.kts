plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.secondcare.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.secondcare.launcher"
        // Vedi docs/adr/001-minsdk-21.md — non alzare senza ADR.
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"

        // Il device di riferimento ha 8/16 GB: teniamo fuori le lingue inutili.
        resourceConfigurations += listOf("it", "en")
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        // Necessario a minSdk 21 per java.time, java.util.function, java.util.stream.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // La release pubblica è firmata con la chiave di debug (decisione 7 in
            // memory.md): serve a misurare R8 e il cold start su hardware reale.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
            )
        }
    }

    lint {
        abortOnError = true
        checkDependencies = true
        // Le dipendenze le aggiorniamo a mano, con un ADR: non vogliamo la build rossa per questo.
        disable += "GradleDependency"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
}
