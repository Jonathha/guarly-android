import javax.inject.Inject
import org.gradle.process.ExecOperations
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.Properties
import java.io.StringReader

plugins {
    base
}

/*
 * Standalone, protected Stage 8 validation library. This project is included
 * by the cloud build registry, not linked into :app or :cloud-native.
 * The Rust sources at the project root produce libguarly_security.so.
 */
val securityAbis = listOf(
    Triple("arm64-v8a", "aarch64-linux-android", "aarch64-linux-android24-clang"),
    Triple("armeabi-v7a", "armv7-linux-androideabi", "armv7a-linux-androideabi24-clang"),
    Triple("x86", "i686-linux-android", "i686-linux-android24-clang"),
    Triple("x86_64", "x86_64-linux-android", "x86_64-linux-android24-clang")
)
// No Android/AAR compilation is needed for this independent Rust artifact.
// Resolve the same side-by-side NDK as the existing app and feature modules.
val securityNdkVersion = "27.2.12479018"
val localSdkDir = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.map { text -> Properties().apply { load(StringReader(text)) }.getProperty("sdk.dir", "") }
    .filter { it.isNotBlank() }
val sdkDir = localSdkDir.orElse(providers.environmentVariable("ANDROID_HOME"))
    .orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
val securityNdkDir = sdkDir.map { File(it, "ndk/$securityNdkVersion").absolutePath }
    .orElse(providers.environmentVariable("ANDROID_NDK_HOME"))
    .orElse(providers.environmentVariable("ANDROID_NDK_ROOT"))
// Materialize this tracked configuration input before putting it into a task;
// provider transformations in a script must not capture the script instance.
val resolvedSecurityNdkDir = securityNdkDir.orNull.orEmpty()

abstract class BuildRustSecurityEngine : DefaultTask() {
    @get:Inject abstract val execOps: ExecOperations
    @get:Internal abstract val crateDir: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection
    @get:Input abstract val ndkDir: Property<String>
    @get:Input abstract val ndkVersion: Property<String>
    @get:Input abstract val hostTag: Property<String>
    @get:Input abstract val triple: Property<String>
    @get:Input abstract val clang: Property<String>
    @get:OutputDirectory abstract val targetDir: DirectoryProperty

    @TaskAction
    fun build() {
        check(ndkDir.get().isNotBlank()) { "Configure the Android SDK/NDK to build security-engine" }
        val metadata = File(ndkDir.get(), "source.properties")
        check(metadata.isFile) { "NDK source.properties unavailable: $metadata" }
        val installedVersion = Properties().apply { metadata.inputStream().use { load(it) } }
            .getProperty("Pkg.Revision")
        check(installedVersion == ndkVersion.get()) {
            "Security engine requires NDK ${ndkVersion.get()}, found $installedVersion"
        }
        val extension = if (hostTag.get().startsWith("windows")) ".cmd" else ""
        val linker = File(ndkDir.get(), "toolchains/llvm/prebuilt/${hostTag.get()}/bin/${clang.get()}$extension")
        check(linker.isFile) { "NDK linker unavailable: $linker" }
        val target = triple.get()
        execOps.exec {
            workingDir = crateDir.get().asFile
            environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_LINKER", linker.absolutePath)
            // Keep the same 16 KiB page compatibility as the installed Rust UI.
            environment("RUSTFLAGS", "-C link-arg=-Wl,-z,max-page-size=16384")
            commandLine(
                "cargo", "build", "--release", "--locked", "--target", target,
                "--target-dir", targetDir.get().asFile.absolutePath
            )
        }
    }
}

val securityCrateDir = layout.projectDirectory
val securityHostTag = System.getProperty("os.name").lowercase().let {
    when {
        it.contains("win") -> "windows-x86_64"
        it.contains("mac") -> "darwin-x86_64"
        else -> "linux-x86_64"
    }
}
val securityBuilds = securityAbis.map { (abi, triple, clang) ->
    tasks.register<BuildRustSecurityEngine>("buildRustSecurityEngine_${abi.replace('-', '_')}") {
        group = "rust"
        description = "Builds the protected security engine for $abi"
        crateDir.set(securityCrateDir)
        sources.from(securityCrateDir.dir("src"), securityCrateDir.file("Cargo.toml"), securityCrateDir.file("Cargo.lock"))
        ndkDir.set(resolvedSecurityNdkDir)
        ndkVersion.set(securityNdkVersion)
        hostTag.set(securityHostTag)
        this.triple.set(triple)
        this.clang.set(clang)
        targetDir.set(layout.buildDirectory.dir("rust/$triple"))
    }
}

/**
 * Intermediate ZIP has exactly one file for each declared ABI. Using an
 * explicit writer (rather than packaging an AAR or a directory) avoids
 * untracked/generated resources, directory entries and unrelated native code.
 * The established Python canonicalizer validates the actual ELF headers and
 * rewrites the intermediate to the Worker-compatible STORED ZIP32 layout.
 */
abstract class SecurityEngineInputZip : DefaultTask() {
    @get:Input abstract val abis: ListProperty<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val libraries: ListProperty<RegularFile>
    @get:OutputFile abstract val archive: RegularFileProperty

    @TaskAction
    fun write() {
        val names = abis.get()
        val inputs = libraries.get()
        check(names == listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64") &&
            names.size == inputs.size) { "Incomplete security engine ABI inventory" }
        val output = archive.get().asFile
        output.parentFile.mkdirs()
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            names.zip(inputs).sortedBy { (abi, _) -> abi }.forEach { (abi, input) ->
                val file = input.asFile
                check(file.name == "libguarly_security.so" && file.isFile && file.length() > 0L) {
                    "Missing security engine for $abi"
                }
                zip.putNextEntry(ZipEntry("lib/$abi/libguarly_security.so").apply { time = 315532800000L })
                file.inputStream().buffered().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
}

val rawSecurityArchive = tasks.register<SecurityEngineInputZip>("packageSecurityEngineInput") {
    group = "build"
    dependsOn(securityBuilds)
    abis.set(securityAbis.map { it.first })
    securityAbis.forEach { (_, triple, _) ->
        libraries.add(layout.buildDirectory.file("rust/$triple/$triple/release/libguarly_security.so"))
    }
    archive.set(layout.buildDirectory.file("intermediates/cloud/security-engine-input.zip"))
}

val finalSecurityArchive = layout.buildDirectory.file("outputs/cloud/security-engine.zip")
val releaseTool = rootProject.file("tools/ci/cloud_release.py")
tasks.register<Exec>("assembleCloudSecurityRelease") {
    group = "build"
    description = "Produces the strict native-zip for the separate post-KEY security-engine"
    dependsOn(rawSecurityArchive)
    inputs.file(rawSecurityArchive.flatMap { it.archive })
    inputs.file(releaseTool)
    inputs.file(rootProject.file("cloud/modules.json"))
    outputs.file(finalSecurityArchive)
    commandLine("python3", releaseTool, "--root", rootProject.projectDir,
        "canonicalize-native-archive", "--module-id", "security-engine",
        "--archive", rawSecurityArchive.get().archive.get().asFile,
        "--output", finalSecurityArchive.get().asFile)
}
