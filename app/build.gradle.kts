plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

fun loadEnvMap(): Map<String, String> {
    val result = linkedMapOf<String, String>()
    val candidates = listOf(
        rootProject.file("voice-agent/.env"),
        rootProject.file(".env"),
    )
    for (file in candidates) {
        if (!file.exists()) continue
        file.readLines(Charsets.UTF_8).forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val key = line.substring(0, eqIdx).trim()
            var value = line.substring(eqIdx + 1).trim()
            if ((value.startsWith("\"") && value.endsWith("\"") && value.length >= 2) ||
                (value.startsWith("'") && value.endsWith("'") && value.length >= 2)
            ) {
                value = value.substring(1, value.length - 1)
            }
            if (key.isNotEmpty() && value.isNotEmpty()) {
                result[key] = value
            }
        }
    }
    return result
}

fun asBuildConfigString(raw: String?): String {
    val safe = (raw ?: "")
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "")
        .replace("\r", "")
    return "\"$safe\""
}

val envCredentials = loadEnvMap()

android {
    namespace = "com.callassistant.ai"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.callassistant.ai"
        minSdk = 29
        targetSdk = 35
        versionCode = 4
        versionName = "1.0.0-phase4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "ENV_GEMINI_API_KEY_1", asBuildConfigString(envCredentials["GEMINI_API_KEY_1"]))
        buildConfigField("String", "ENV_GEMINI_API_KEY_2", asBuildConfigString(envCredentials["GEMINI_API_KEY_2"]))
        buildConfigField("String", "ENV_GEMINI_API_KEY_3", asBuildConfigString(envCredentials["GEMINI_API_KEY_3"]))
        buildConfigField("String", "ENV_GEMINI_VOICE_NAME", asBuildConfigString(envCredentials["GEMINI_VOICE_NAME"] ?: "Aoede"))
        buildConfigField("String", "ENV_GROQ_API_KEY", asBuildConfigString(envCredentials["GROQ_API_KEY"]))
        buildConfigField("String", "ENV_DEEPGRAM_API_KEY", asBuildConfigString(envCredentials["DEEPGRAM_API_KEY"]))
        buildConfigField("String", "ENV_LIVEKIT_URL", asBuildConfigString(envCredentials["LIVEKIT_URL"]))
        buildConfigField("String", "ENV_LIVEKIT_API_KEY", asBuildConfigString(envCredentials["LIVEKIT_API_KEY"]))
        buildConfigField("String", "ENV_LIVEKIT_API_SECRET", asBuildConfigString(envCredentials["LIVEKIT_API_SECRET"]))
        buildConfigField("String", "ENV_KOKORO_TTS_URL", asBuildConfigString(envCredentials["KOKORO_TTS_URL"]))
        buildConfigField(
            "String",
            "ENV_VOIP_BRIDGE_WS_URL",
            asBuildConfigString(envCredentials["VOIP_BRIDGE_WS_URL"] ?: envCredentials["BRIDGE_WS_URL"]),
        )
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }
}

dependencies {
    implementation(project(":voice-ai-core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    testImplementation(libs.junit)
    testImplementation(libs.json)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
