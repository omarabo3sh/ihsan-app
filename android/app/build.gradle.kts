plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("com.google.gms.google-services")
    id("kotlin-kapt") // ADD THIS for hilt-work
}

android {
    namespace = "com.darmasr.charity"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.darmasr.charity.administration"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "2.0"

        // Google Sheets API URL
// ✅ CORRECT (no trailing slash)
// ✅ CORRECT - ends with / but NO exec
        buildConfigField("String", "API_URL", "\"https://script.google.com/macros/s/AKfycbyvcoRPU71DVlZvHt5c_XKOHpLex44zFS_3tyUVmLS51H3hY4p-phyJIPj0wNSnrdHV/\"")        // Email domain for fake email authentication
        buildConfigField("String", "AUTH_EMAIL_DOMAIN", "\"@charity.local\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        android.buildFeatures.buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.datastore.core.android)
    implementation("androidx.datastore:datastore-preferences:1.1.2")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Room components
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.ktx)
    androidTestImplementation(libs.androidx.room.testing)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)

    // Network
    implementation(libs.logginginterceptor)
    implementation(libs.retrofit)
    implementation(libs.converter.gson)

    // QR Scanner
    implementation(libs.quickie.bundled)

    // Firebase - BOM manages all versions
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)

    // Image handling
    implementation(libs.imagepicker)
    implementation(libs.coil.compose)

    // Navigation
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    // Material Icons Extended
    implementation("androidx.compose.material:material-icons-extended:1.5.4")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.0")

    // WorkManager with Hilt
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.hilt:hilt-work:1.2.0")
    kapt("androidx.hilt:hilt-compiler:1.2.0")

// ML Kit Text Recognition (supports Arabic through Latin recognizer)
    implementation("com.google.mlkit:text-recognition:16.0.1")

// Tesseract (fallback)
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.7.0")
}