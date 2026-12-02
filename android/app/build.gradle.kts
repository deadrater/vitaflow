plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.deadrater.vitaflow.lab"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.deadrater.vitaflow.lab"
        minSdk = 29
        targetSdk = 35
        versionCode = providers.gradleProperty("labVersionCode").orNull?.toInt() ?: 2
        versionName = "0.0.9.1-alpha"
        // Use the Web OAuth client ID, not the Android OAuth client ID.
        val googleClientId = System.getenv("GOOGLE_WEB_CLIENT_ID").orEmpty().trim()
        require(googleClientId.isEmpty() || googleClientId.matches(Regex("[A-Za-z0-9_-]+[.]apps[.]googleusercontent[.]com"))) { "Invalid Google Web client ID" }
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleClientId\"")
        val authUrl = System.getenv("SUPABASE_URL").orEmpty().trim().trimEnd('/')
        val authKey = System.getenv("SUPABASE_PUBLISHABLE_KEY").orEmpty().trim()
        require(authUrl.isEmpty() || authUrl.matches(Regex("https://[a-z0-9-]+[.]supabase[.]co"))) { "Invalid SUPABASE_URL" }
        require(authKey.isEmpty() || authKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))) { "Use only the Supabase publishable key" }
        buildConfigField("String", "SUPABASE_URL", "\"$authUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$authKey\"")
    }

    val signingPath = System.getenv("LAB_KEYSTORE_PATH")
    if (!signingPath.isNullOrBlank()) {
        signingConfigs {
            create("lab") {
                storeFile = file(signingPath)
                storePassword = System.getenv("LAB_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LAB_KEY_ALIAS")
                keyPassword = System.getenv("LAB_KEY_PASSWORD")
            }
        }
        buildTypes {
            getByName("debug") { signingConfig = signingConfigs.getByName("lab") }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")
    implementation("com.google.code.gson:gson:2.11.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
