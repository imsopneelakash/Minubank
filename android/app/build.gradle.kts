import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Firebase Android config: the owner drops google-services.json into
// android/app/ (downloaded from the Firebase console after registering
// the Android app com.akashrahman.minubank). Applying the plugin only
// when the file exists keeps builds green until then.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.akashrahman.minubank"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.akashrahman.minubank"
        minSdk = 23
        targetSdk = 35
        versionCode = 10
        versionName = "3.3"
    }

    // Stable signing: the debug keystore is committed base64-encoded
    // (android/debug.keystore.b64) and decoded here, so EVERY build is
    // signed with the same key and updates install in place. This is a
    // personal debug key (password "android"), not a Play release key.
    signingConfigs {
        getByName("debug") {
            val ksFile = layout.buildDirectory.file("minubank-debug.keystore").get().asFile
            ksFile.parentFile.mkdirs()
            val b64 = rootProject.file("debug.keystore.b64").readText()
            ksFile.writeBytes(Base64.getMimeDecoder().decode(b64))
            storeFile = ksFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        debug {
        }
        release {
            signingConfig = signingConfigs.getByName("debug")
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
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.biometric:biometric:1.1.0")
    // Native Google Sign-In (Credential Manager) for the login bridge.
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}

// Prints the debug signing SHA-1 in CI logs so it can be registered in
// Firebase (needed for native Google sign-in in the APK).
tasks.register("printDebugSha1") {
    doLast {
        val ks = file(System.getProperty("user.home") + "/.android/debug.keystore")
        if (ks.exists()) {
            val proc = ProcessBuilder("keytool", "-list", "-v", "-keystore", ks.absolutePath,
                "-alias", "androiddebugkey", "-storepass", "android", "-keypass", "android")
                .redirectErrorStream(true).start()
            proc.inputStream.bufferedReader().lines()
                .filter { it.contains("SHA1:") || it.contains("SHA-1:") }
                .forEach { println("MINUBANK_DEBUG_SHA1 " + it.trim()) }
            proc.waitFor()
        }
    }
}
tasks.configureEach { if (name == "assembleDebug") dependsOn("printDebugSha1", "signingReport") }
