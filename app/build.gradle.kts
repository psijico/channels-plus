import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing (RELEASE_* keys) comes from the key's own folder outside every worktree (D16),
// or from git-ignored local.properties when that sets them. Never from the repo.
val signingFile = File(System.getProperty("user.home"), ".config/stremio-channels-plus/release-signing.properties")
val localProperties = Properties().apply {
    signingFile.takeIf { it.exists() }?.inputStream()?.use(::load)
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun local(key: String): String = localProperties.getProperty(key, "")
val hasReleaseSigning = listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")
    .all { local(it).isNotBlank() }

// The Sports row is kept to personal builds for now: build with -Pchannelsplus.personal=true.
// A personal build also takes its updates from its own feed, so it never updates to a public one.
val personal = providers.gradleProperty("channelsplus.personal").orNull.toBoolean()

android {
    namespace = "app.channelsplus"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // Kept from 1.x so 2.0 installs over it with the same signing key.
        applicationId = "com.stremiochannelsplus.tv"
        minSdk = 26
        targetSdk = 37
        versionCode = 200
        versionName = "2.0.0-beta.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "PERSONAL", personal.toString())
        if (personal) versionNameSuffix = "-personal"
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = rootProject.file(local("RELEASE_STORE_FILE"))
                storePassword = local("RELEASE_STORE_PASSWORD")
                keyAlias = local("RELEASE_KEY_ALIAS")
                keyPassword = local("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Lets the 2.0 dev build sit next to an installed 1.x.
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                logger.warn("Release signing is not configured. Add RELEASE_* values to local.properties.")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.tvprovider)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.zxing.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.json:json:20240303")
}
