import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
}

// The version lives in version.properties at the project root.
val appVersion = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val appVersionCode = appVersion.getProperty("versionCode").trim().toInt()
val appVersionName = appVersion.getProperty("versionName").trim()

android {
    namespace = "app.clipalarm"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.clipalarm"
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal sideloaded app: sign with the local debug key so the
            // release APK installs directly over a debug build, keeping alarms.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        // The page's pattern tile (drawable(-night)-xxhdpi/celestial_tile) and its blurred copy
        // (drawable(-night)-nodpi/celestial_frost, scaled by Frost.java) are the only bitmaps,
        // not icons: in xxhdpi alone the tile keeps about the same size in dp on every phone.
        disable += "IconMissingDensityFolder"
    }
}

dependencies {
    // The app itself has no dependencies: framework APIs only.
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub in local unit tests; this is the real one.
    testImplementation("org.json:json:20240303")
}

// Files the release APK in releases/ under its index, for example
// releases/clip-alarm-003-v1.2.apk, and prints its SHA-256 for CHANGELOG.md.
// A published index is never overwritten: the task fails until versionCode is
// above every APK already there.
tasks.register("publishRelease") {
    group = "publishing"
    description = "Builds the release APK and files it in releases/ under its versionCode."
    dependsOn("assembleRelease")
    val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val releases = rootProject.file("releases")
    val code = appVersionCode
    val name = "clip-alarm-%03d-v%s.apk".format(code, appVersionName)
    doLast {
        val pattern = Regex("""clip-alarm-(\d+)-.*\.apk""")
        val last = releases.listFiles().orEmpty()
            .mapNotNull { pattern.matchEntire(it.name)?.groupValues?.get(1)?.toInt() }
            .maxOrNull() ?: 0
        if (code <= last) {
            throw GradleException(
                "versionCode $code is not above the last published index $last: raise it in version.properties")
        }
        releases.mkdirs()
        val target = File(releases, name)
        apk.get().asFile.copyTo(target)
        val sha = MessageDigest.getInstance("SHA-256").digest(target.readBytes())
            .joinToString("") { "%02x".format(it) }
        println("Published releases/$name")
        println("SHA-256 $sha")
    }
}
