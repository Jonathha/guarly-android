import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Base64
import javax.inject.Inject
import org.gradle.process.ExecOperations
import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.variant.ScopedArtifacts
import java.util.zip.ZipFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

abstract class BuildRustKeyUi : DefaultTask() {
  @get:Inject abstract val execOps: ExecOperations
  @get:Internal abstract val crateDir: DirectoryProperty
  @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
  @get:Input abstract val ndkDir: Property<String>
  @get:Input abstract val hostTag: Property<String>
  @get:Input abstract val triple: Property<String>
  @get:Input abstract val clang: Property<String>
  @get:OutputDirectory abstract val targetDir: DirectoryProperty

  @TaskAction
  fun build() {
    val extension = if (hostTag.get().startsWith("windows")) ".cmd" else ""
    val linker = File(ndkDir.get(), "toolchains/llvm/prebuilt/${hostTag.get()}/bin/${clang.get()}$extension")
    check(linker.isFile) { "Linker do NDK não encontrado: $linker" }
    val target = triple.get()
    execOps.exec {
      workingDir = crateDir.get().asFile
      environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_LINKER", linker.absolutePath)
      environment("RUSTFLAGS", "-C link-arg=-Wl,-z,max-page-size=16384")
      commandLine(
        "cargo", "build", "--release", "--locked", "--target", target,
        "--target-dir", targetDir.get().asFile.absolutePath
      )
    }
  }
}

/** Export the exact unminified host class/resource ABI used to compile cloud modules. */
abstract class CloudHostApiJar : DefaultTask() {
  @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val projectJars: ListProperty<RegularFile>
  @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val projectDirs: ListProperty<Directory>
  @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val generatedR: ConfigurableFileCollection
  @get:OutputFile abstract val target: RegularFileProperty

  @TaskAction fun write() {
    val archive = target.get().asFile
    archive.parentFile.mkdirs()
    val entries = sortedMapOf<String, ByteArray>()
    fun add(name: String, bytes: ByteArray) {
      if (!(name.endsWith(".class") || name.endsWith(".kotlin_module"))) return
      val old = entries.putIfAbsent(name, bytes)
      check(old == null || old.contentEquals(bytes)) { "Duplicate class in cloud host ABI: $name" }
    }
    fun fromDir(dir: File, resourceOnly: Boolean = false) {
      dir.walkTopDown().filter(File::isFile).forEach { file ->
        val name = file.relativeTo(dir).invariantSeparatorsPath
        if (!resourceOnly || name.startsWith("com/example/R")) add(name, file.readBytes())
      }
    }
    fun fromJar(jar: File, resourceOnly: Boolean = false) {
      ZipFile(jar).use { zip ->
        zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
          if ((!resourceOnly || entry.name.startsWith("com/example/R")) &&
            (entry.name.endsWith(".class") || entry.name.endsWith(".kotlin_module"))) {
            add(entry.name, zip.getInputStream(entry).use { it.readBytes() })
          }
        }
      }
    }
    projectJars.get().forEach { fromJar(it.asFile) }
    projectDirs.get().forEach { fromDir(it.asFile) }
    generatedR.files.forEach { root ->
      if (root.isDirectory) {
        fromDir(root, true)
        root.walkTopDown().filter { it.isFile && it.extension == "jar" }.forEach { fromJar(it,true) }
      } else if (root.extension == "jar") fromJar(root, true)
    }
    check(entries.containsKey("com/example/cloud/ui/CloudUiEntry.class")) { "Cloud host entry ABI absent" }
    check(entries.containsKey("com/example/R.class") && entries.containsKey("com/example/R\$string.class")) {
      "Generated shared host resource ABI absent"
    }
    ZipOutputStream(archive.outputStream().buffered()).use { zip ->
      entries.forEach { (name, bytes) ->
        zip.putNextEntry(ZipEntry(name).apply { time = 0L })
        zip.write(bytes)
        zip.closeEntry()
      }
    }
  }
}

val ffCloudHostContract = providers.environmentVariable("FF_CLOUD_HOST_CONTRACT").orNull
if (ffCloudHostContract != null) require(ffCloudHostContract.matches(Regex("[0-9a-f]{64}"))) {
  "FF_CLOUD_HOST_CONTRACT must be the canonical lowercase SHA-256"
}
abstract class VerifyCloudHostContract : DefaultTask() {
  @get:Input abstract val hostContract: Property<String>

  @TaskAction fun verify() {
    check(hostContract.get().matches(Regex("[0-9a-f]{64}"))) {
      "FF_CLOUD_HOST_CONTRACT required for release/cloud artifact"
    }
  }
}

val verifyCloudHostContract = tasks.register<VerifyCloudHostContract>("verifyCloudHostContract") {
  hostContract.set(providers.environmentVariable("FF_CLOUD_HOST_CONTRACT").orElse(""))
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyCloudHostContract) }

val releaseCertificateFingerprintFile = rootProject.file("keys/signing/release-signing-certificate.sha256")
if (!releaseCertificateFingerprintFile.isFile) {
  throw GradleException("Arquivo keys/signing/release-signing-certificate.sha256 ausente.")
}
val expectedReleaseCertSha256 = releaseCertificateFingerprintFile.readText().trim()
if (!expectedReleaseCertSha256.matches(Regex("[A-Fa-f0-9]{64}"))) {
  throw GradleException("O fingerprint Release em keys/signing/release-signing-certificate.sha256 é inválido.")
}
// Single source of truth: the public key committed under keys/.
// Do not override this with a machine-specific Gradle property or environment variable.
val licenseSigningPublicKeyFile = rootProject.file("keys/licensing/license-verification-public-key.ed25519")
if (!licenseSigningPublicKeyFile.isFile) {
  throw GradleException("Arquivo keys/licensing/license-verification-public-key.ed25519 ausente.")
}
val licenseSigningPublicKey = licenseSigningPublicKeyFile.readText().trim()
val decodedLicenseSigningPublicKey: ByteArray = try {
  Base64.getDecoder().decode(licenseSigningPublicKey)
} catch (_: IllegalArgumentException) {
  throw GradleException("keys/licensing/license-verification-public-key.ed25519 precisa conter Base64 válido.")
}
require(decodedLicenseSigningPublicKey.size == 32) {
  "A chave pública Ed25519 em keys/licensing/license-verification-public-key.ed25519 precisa representar exatamente 32 bytes."
}
val escapedLicenseSigningPublicKey = licenseSigningPublicKey
  .replace("\\", "\\\\")
  .replace("\"", "\\\"")
  .replace("\n", "\\n")
// Chave pública RSA (somente pública) que cifra o relatório de integridade enviado ao Worker.
// A privada correspondente existe apenas como secret REPORT_PRIVATE_KEY do Worker.
val reportPublicKeyFile = rootProject.file("keys/reports/report-encryption-public-key.pem")
if (!reportPublicKeyFile.isFile) {
  throw GradleException("Arquivo keys/reports/report-encryption-public-key.pem ausente.")
}
val reportPublicKey = reportPublicKeyFile.readText()
  .replace("-----BEGIN PUBLIC KEY-----", "")
  .replace("-----END PUBLIC KEY-----", "")
  .replace(Regex("\\s"), "")
val decodedReportPublicKey: ByteArray = try {
  Base64.getDecoder().decode(reportPublicKey)
} catch (_: IllegalArgumentException) {
  throw GradleException("keys/reports/report-encryption-public-key.pem precisa conter Base64 válido.")
}
require(decodedReportPublicKey.size in 400..600) {
  "keys/reports/report-encryption-public-key.pem precisa conter uma chave pública RSA-3072 em formato SPKI."
}

val ffReleaseVersionCode = providers.environmentVariable("RELEASE_VERSION_CODE").orNull?.takeIf { it.isNotEmpty() }
val ffReleaseVersionName = providers.environmentVariable("RELEASE_VERSION_NAME").orNull?.takeIf { it.isNotEmpty() }
require((ffReleaseVersionCode == null) == (ffReleaseVersionName == null)) { "Informe código e nome da versão juntos." }
val ffResolvedVersionCode = ffReleaseVersionCode?.let { input ->
  require(input.matches(Regex("[1-9][0-9]{0,9}"))) { "Código de versão inválido." }
  requireNotNull(input.toIntOrNull()?.takeIf { it <= 2100000000 }) { "Código de versão fora do limite Android." }
}
require(ffReleaseVersionName == null || ffReleaseVersionName.matches(Regex("[A-Za-z0-9][A-Za-z0-9.+_-]{0,63}"))) {
  "Nome de versão inválido."
}
val rawReleaseOb = providers.environmentVariable("RELEASE_OB_NAME").orElse("").get()
require(rawReleaseOb.codePoints().noneMatch { Character.isISOControl(it) || it in 0xd800..0xdfff }) {
  "A OB não pode conter caracteres de controle ou Unicode inválido."
}
val releaseOb = rawReleaseOb.trim {
  it == ' ' || it == '\u00a0' || it == '\u1680' || it in '\u2000'..'\u200a' ||
    it == '\u2028' || it == '\u2029' || it == '\u202f' || it == '\u205f' ||
    it == '\u3000' || it == '\ufeff'
}
require(releaseOb.codePointCount(0, releaseOb.length) <= 50) { "A OB pode ter até 50 caracteres Unicode." }
val releaseObHex = releaseOb.toByteArray(Charsets.UTF_8).joinToString("") {
  (it.toInt() and 0xff).toString(16).padStart(2, '0')
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  ndkVersion = "27.2.12479018"

  defaultConfig {
    applicationId = "com.jonathha.ffgameoptimizer"
    minSdk = 24
    targetSdk = 36
    versionCode = ffResolvedVersionCode ?: 702
    versionName = ffReleaseVersionName ?: "336.21"
    buildConfigField("String", "CLOUD_HOST_CONTRACT", "\"${ffCloudHostContract ?: "0".repeat(64)}\"")
    buildConfigField("String", "LICENSE_API_BASE_URL", "\"https://ff-access.primeonmax.workers.dev\"")
    buildConfigField("String", "LICENSE_SIGNING_PUBLIC_KEY", "\"$escapedLicenseSigningPublicKey\"")
    buildConfigField("String", "REPORT_PUBLIC_KEY", "\"$reportPublicKey\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    externalNativeBuild {
      cmake {
        arguments += "-DFF_RELEASE_OB_HEX=$releaseObHex"
        cppFlags += listOf("-std=c++17", "-fvisibility=hidden", "-ffunction-sections", "-fdata-sections")
      }
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      // Release credentials are supplied only by the CI signing preflight.
      storeFile = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }?.let { rootProject.file(it) }
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS")
      keyPassword = System.getenv("KEY_PASSWORD")
    }
  }

  buildTypes {
    release {
      buildConfigField("String", "RELEASE_CERT_SHA256", "\"${expectedReleaseCertSha256}\"")
      isCrunchPngs = false
      isMinifyEnabled = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      buildConfigField("String", "RELEASE_CERT_SHA256", "\"\"")
      // Usa a assinatura de depuração local padrão do Android Gradle Plugin.
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.22.1"
    }
  }
  // Native feature motors are built by cloud-native, never packaged in the
  // installed bootstrap. Exclude stale generated outputs as defense in depth.
  packaging {
    jniLibs {
      excludes.add("**/libzycore.so")
      excludes.add("**/libspake2.so")
      excludes.add("**/libguarly_manual_touch.so")
      excludes.add("**/libguarly_security.so")
    }
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("LICENSE_SIGNING_PUBLIC_KEY")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Rust: interfaces de KEY e de verificação (libkey_ui.so). Requer `cargo` no PATH e os targets
// Android instalados (rustup target add aarch64-linux-android armv7-linux-androideabi
// i686-linux-android x86_64-linux-android). O linker vem do mesmo NDK usado pelo CMake.
val rustCrateDir = layout.projectDirectory.dir("src/main/rust/key_ui")
val rustJniLibsDir = layout.projectDirectory.dir("src/main/jniLibs")
val rustAbis = listOf(
  Triple("arm64-v8a", "aarch64-linux-android", "aarch64-linux-android24-clang"),
  Triple("armeabi-v7a", "armv7-linux-androideabi", "armv7a-linux-androideabi24-clang"),
  Triple("x86", "i686-linux-android", "i686-linux-android24-clang"),
  Triple("x86_64", "x86_64-linux-android", "x86_64-linux-android24-clang")
)
val rustHostTag = System.getProperty("os.name").lowercase().let {
  when {
    it.contains("win") -> "windows-x86_64"
    it.contains("mac") -> "darwin-x86_64"
    else -> "linux-x86_64"
  }
}
val rustBuildTasks = rustAbis.map { (abi, triple, clang) ->
  tasks.register<BuildRustKeyUi>("buildRustKeyUi_${abi.replace('-', '_')}") {
    group = "rust"
    description = "Compila libkey_ui.so ($abi)"
    crateDir.set(rustCrateDir)
    sources.from(rustCrateDir.dir("src"), rustCrateDir.file("Cargo.toml"), rustCrateDir.file("Cargo.lock"))
    ndkDir.set(androidComponents.sdkComponents.ndkDirectory.map { it.asFile.absolutePath })
    hostTag.set(rustHostTag)
    this.triple.set(triple)
    this.clang.set(clang)
    targetDir.set(layout.buildDirectory.dir("rust/$triple"))
  }
}
val copyRustKeyUi = tasks.register<Copy>("copyRustKeyUi") {
  group = "rust"
  dependsOn(rustBuildTasks)
  rustAbis.forEach { (abi, triple, _) ->
    from(layout.buildDirectory.file("rust/$triple/$triple/release/libkey_ui.so")) { into(abi) }
  }
  into(rustJniLibsDir)
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(copyRustKeyUi) }

// Robolectric bundles Conscrypt for the host JVM. Android's JNI library cannot load there.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
  exclude(group = "org.conscrypt", module = "conscrypt-android")
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.recyclerview)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation("androidx.compose.animation:animation-core")
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  implementation(libs.shizuku.api)
  implementation(libs.shizuku.provider)
  implementation("org.bouncycastle:bcprov-jdk18on:1.80")
  implementation("org.bouncycastle:bcpkix-jdk18on:1.80")
  implementation("org.conscrypt:conscrypt-android:2.5.2")
  // Real cloud classes are accessible to local tests only; never packaged in the app.
  testImplementation(files(rootProject.layout.projectDirectory.file("cloud-ui/build/outputs/cloud-test/ui-classes.jar")).builtBy(":cloud-ui:cloudUiReleaseClasses"))
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation("org.json:json:20240303")
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  androidTestImplementation(libs.androidx.core)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

// The :cloud-ui module consumes this file at compile time only. It is not an
// implementation dependency of the installed APK.
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
  val task = tasks.register<CloudHostApiJar>("cloudHostReleaseApiJar") {
    generatedR.from(tasks.matching { it.name == "processReleaseResources" })
    target.set(layout.buildDirectory.file("outputs/cloud-host/host-api.jar"))
  }
  variant.artifacts.forScope(ScopedArtifacts.Scope.PROJECT).use(task)
    .toGet(ScopedArtifact.CLASSES, CloudHostApiJar::projectJars, CloudHostApiJar::projectDirs)
}

// The JVM/UI tests use the actual AAPT2 resource archive generated from the
// cloud module source, not a duplicate copy of the layouts in the base APK.
tasks.withType<Test>().configureEach {
  val moduleArchive = rootProject.layout.projectDirectory.file(
    "cloud-ui/build/generated/cloudUiResources/release/ui-resources.apk"
  )
  dependsOn(":cloud-ui:packageCloudUiResourcesRelease")
  inputs.file(moduleArchive)
  systemProperty("guarly.cloud.resources.apk", moduleArchive.asFile.absolutePath)
}
