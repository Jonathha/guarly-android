plugins {
    alias(libs.plugins.android.library)
}

// This project builds protected feature engines, not a library dependency of the APK.
// Its AAR is only an intermediate packaging artifact, never distributed as an AAR.
val nativeAbis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
android {
    namespace = "com.example.cloud.nativefeatures"
    compileSdk { version = release(36) { minorApiLevel = 1 } }
    ndkVersion = "27.2.12479018"
    buildToolsVersion = "36.1.0"
    defaultConfig {
        minSdk = 24
        ndk { abiFilters += nativeAbis }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    buildTypes { release { isMinifyEnabled = false } }
}

val intermediateAar = layout.buildDirectory.file("outputs/aar/cloud-native-release.aar")
// Use the public AGP bundle output as the build input. Python streams only
// native files from android-library jni/ entries and writes strict ZIP32.
val nativeArchive = layout.buildDirectory.file("outputs/cloud/native-features.zip")
val cloudReleaseTool = rootProject.file("tools/ci/cloud_release.py")
tasks.register<Exec>("assembleCloudNativeRelease") {
    group = "build"
    description = "Validate real ELF inventory and canonicalize the cloud native archive"
    dependsOn("bundleReleaseAar")
    inputs.file(intermediateAar)
    inputs.file(cloudReleaseTool)
    inputs.file(rootProject.file("cloud/modules.json"))
    outputs.file(nativeArchive)
    commandLine("python3", cloudReleaseTool, "--root", rootProject.projectDir,
        "canonicalize-native-archive", "--archive", intermediateAar.get().asFile,
        "--aar", "--output", nativeArchive.get().asFile)
}
