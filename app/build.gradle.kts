// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The release key: its place and password are in keystore.properties, which is never put in git (tools/make_signing_key.sh makes both).
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.isFile) keystoreFile.inputStream().use { load(it) } }

android {
    namespace = "com.example.michi"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.stanwickpadidly.michiru"   // permanent once on the Play Store
        minSdk = 24
        targetSdk = 37
        versionCode = 8
        versionName = "1.5"

        // -PfreshTest: a separate "Michiru test" app beside the real one, without any data, to try the first launch.
        val freshTest = providers.gradleProperty("freshTest").isPresent
        if (freshTest) applicationIdSuffix = ".test"
        manifestPlaceholders["appLabel"] = if (freshTest) "Michiru test" else "Michiru"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // "github" looks for new versions itself; "play" is updated by the store, which forbids doing that.
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
        create("play") { dimension = "store" }
    }

    signingConfigs {
        if (keystoreFile.isFile) create("release") {
            storeFile = file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("storePassword")
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true   // removes the code and resources nothing uses; what must stay is in src/main/keepRules
            }
            // Phones only: the PC processor types are left out of the APK. The Play Store bundle keeps them all (each phone gets its own).
            if (gradle.startParameter.taskNames.none { "bundle" in it.lowercase() }) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            // Without the release key the build is signed with the debug key: fine to try on a phone, refused by the Play Store.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }

    // The bundled Japanese fonts are memory-mapped straight from the APK.
    androidResources {
        noCompress += "ttf"
        // Source and backup data that stays in assets/ for the build tools but is never opened by the app:
        // the text examples (the app reads sentence_examples.db and stories.db), the legacy word dumps, and backups.
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:" +
            "sentence_examples.jsonl:michi_words.json:michi_words_search.json:michi_words_sentences.json:stories.jsonl:michi_words_contextual.json:michi_story_words.json:*.orig:*.py"
    }

    // The release lint check cannot run offline, and a build for the phone does not need it.
    lint {
        checkReleaseBuilds = false
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("com.atilika.kuromoji:kuromoji-ipadic:0.9.0")
    // On-device machine translation of meanings into the learner's own language (models download on demand).
    implementation("com.google.mlkit:translate:17.0.3")

    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.navigation:navigation-compose:2.9.4")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
