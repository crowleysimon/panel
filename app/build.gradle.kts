import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.sentry.android.gradle)
}

// Release signing: a gitignored keystore.properties points at the release
// keystore. Without it the release build is left unsigned.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// Sentry account details sit in local.properties next to sdk.dir, so nothing
// credential-shaped is committed. A fresh checkout has none of them, which is
// fine: an empty DSN leaves the SDK disabled rather than failing the build.
val sentryProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// Values resolve from local.properties first (per-repo: the DSN), then from
// Gradle properties - so the org slug and auth token are declared once in
// ~/.gradle/gradle.properties instead of eight times over.
fun sentryProperty(key: String): String =
    sentryProperties.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: (findProperty(key) as? String)?.takeIf { it.isNotBlank() }
        ?: ""

android {
    namespace = "com.crowleysimon.panel"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.crowleysimon.panel"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        manifestPlaceholders["sentryDsn"] = sentryProperty("sentry.dsn")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            optimization {
                enable = true
            }
            if (keystoreProperties.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        maybeCreate("benchmarkRelease").apply {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
        maybeCreate("nonMinifiedRelease").apply {
            initWith(getByName("release"))
            optimization {
                enable = false
            }
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isProfileable = true
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// Mapping upload is the plugin's only job here: it is what turns R8's
// `a.b.c.a(:12)` frames back into real names. It is skipped unless both
// credentials are present, so a checkout without them still builds a release.
val hasSentryCredentials = listOf("sentry.org", "sentry.authToken")
    .all { sentryProperty(it).isNotBlank() }
if (!hasSentryCredentials) {
    logger.warn(
        "Sentry: sentry.org/sentry.authToken not set in local.properties or Gradle properties; " +
            "skipping R8 mapping upload, so release stack traces will be obfuscated."
    )
}

sentry {
    org = sentryProperty("sentry.org")
    // Sentry reserved the slug "settings", so this project is "settingz".
    projectName = "settingz"
    authToken = sentryProperty("sentry.authToken")
    autoUploadProguardMapping = hasSentryCredentials

    // Crash reporting, ANR detection and app-start timing only. Bytecode
    // instrumentation is off, so no database, file I/O, OkHttp or Compose
    // spans are woven in - app start is measured by the SDK itself.
    tracingInstrumentation {
        enabled = false
    }

    // The SDK dependency is declared below. Left on, this would also drag in
    // the OkHttp, Timber and Fragment integrations and the spans they create.
    autoInstallation {
        enabled = false
    }
}

androidComponents {
    beforeVariants { variantBuilder ->
        variantBuilder.androidTest.enable = false
    }
}

baselineProfile {
    saveInSrc = true
    mergeIntoMain = true
}

tasks.withType<Test>().configureEach {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.family.ui)
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Robolectric JVM tests — no device, no instrumented variants.
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Hilt wiring + DataStore settings.
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    implementation(libs.datastore.preferences)

    // Sentry crash reporting, initialised in PanelApp ahead of Hilt's injection.
    implementation(libs.sentry.android)
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":benchmark"))
    testImplementation(libs.hilt.android.testing)
    // hilt-android-testing pulls hilt-android in transitively, but a
    // @TestInstallIn module that resolves @ApplicationContext and friends
    // binds against error.NonExistentClass unless it is declared directly.
    testImplementation(libs.hilt.android)
    kspTest(libs.hilt.compiler)
    testImplementation(libs.kotlinx.coroutines.test)
}