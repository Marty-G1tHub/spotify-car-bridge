import java.util.Properties
import java.io.FileInputStream

plugins {
    id("com.android.application")
}

// Load signing config from an out-of-tree properties file.
// Nothing here prints or stores any password; values stay in keystore.properties.
val signingConfigPath = project.findProperty("keystore.config") as String?
val keystorePropsFile = signingConfigPath?.let { file(it) }
val keystoreProps = Properties().apply {
    if (keystorePropsFile?.exists() == true) {
        FileInputStream(keystorePropsFile).use { load(it) }
    }
}

android {
    namespace = "com.droidforge.spotifycarbridge"
    compileSdk = 35
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "com.droidforge.spotifycarbridge"
        minSdk = 29
        targetSdk = 35
        versionCode = 10000
        versionName = "1.0.0"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                // 1.0.0 / 0.3.4: a relative storeFile is resolved against the properties file's own
                // directory, not the module dir.
                storeFile = keystoreProps.getProperty("storeFile")?.let { sf ->
                    val f = File(sf)
                    if (f.isAbsolute) f else File(keystorePropsFile!!.parentFile, sf).canonicalFile
                }
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                // 1.0.0: same key and same scheme as 0.3.4 (v2 only). Note: with v3 enabled at
                // minSdk >= 28, AGP/apksig emits v3 ONLY (v2 dropped) - verified 2026-11-12.
                enableV2Signing = true
                enableV3Signing = false
            }
        }
    }

    buildTypes {
        release {
            // Minify OFF: keeps entry class name == java_init.list, maximally robust.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystoreProps.getProperty("storeFile") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Modern libxposed API (type-safe). Resolved from Maven Central; compile-only.
    compileOnly("io.github.libxposed:api:102.0.0")
    compileOnly("androidx.annotation:annotation:1.9.1")
    testImplementation("junit:junit:4.13.2")
    // Test-only API for fault-injected hook handles; never packaged into the module.
    testImplementation("io.github.libxposed:api:102.0.0")
}
