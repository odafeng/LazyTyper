import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Personal, gitignored backend defaults baked into BuildConfig so a single-user build needs no
// in-app setup and survives reinstalls. Absent on CI / the public repo → fields are "" (no secret
// ever ships publicly); the in-app settings still override whatever is baked here.
val secrets =
    Properties().apply {
        rootProject.file("secrets.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }

android {
    namespace = "com.lazytyper.ime"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lazytyper.ime"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "BACKEND_URL", "\"${secrets.getProperty("BACKEND_URL", "")}\"")
        buildConfigField("String", "APP_TOKEN", "\"${secrets.getProperty("APP_TOKEN", "")}\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
                // Android 15 (16 KB page size): link .so with 16 KB-aligned LOAD segments.
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Forward -Dstyle.input / -Dstyle.output to the forked unit-test JVM so the offline
        // style-profile generator (tools/update-style.sh) can reach a chat-history file by path.
        unitTests.all {
            it.systemProperty("style.input", System.getProperty("style.input").orEmpty())
            it.systemProperty("style.output", System.getProperty("style.output").orEmpty())
        }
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.emoji2)
    implementation(libs.androidx.emoji2.views)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    // On-device GenAI (Gemini Nano via AICore) for free/offline text cleanup.
    implementation(libs.mlkit.genai.rewriting)
    implementation(libs.mlkit.genai.proofreading)
    // .await() bridge for the GenAI ListenableFuture-based APIs.
    implementation(libs.kotlinx.coroutines.guava)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    // android.jar's org.json is a stub that throws in JVM unit tests; use a real impl.
    testImplementation(libs.json)
}
