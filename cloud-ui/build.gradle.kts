import com.android.build.api.artifact.ScopedArtifact
import com.android.build.api.variant.ScopedArtifacts
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.cloud.features"
    compileSdk { version = release(36) { minorApiLevel = 1 } }
    buildToolsVersion = "36.1.0"
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
    buildTypes { release { isMinifyEnabled = false } }
    // The cloud artifact is compiled in release; test those exact classes.
    testBuildType = "release"
}

val hostApi = rootProject.layout.projectDirectory.file("app/build/outputs/cloud-host/host-api.jar")
val hostApiFiles = files(hostApi).builtBy(":app:cloudHostReleaseApiJar")
dependencies {
    compileOnly(hostApiFiles)
    testImplementation(hostApiFiles)
    testImplementation(libs.junit)
    implementation(platform(libs.androidx.compose.bom))
    // Share the host runtime resolution; do not bundle a separate Collection library.
    implementation("androidx.collection:collection-jvm:1.4.2")
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.animation:animation-core")
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.shizuku.api)
}

/** Produce resource-only APK and its module-owned R class from a single resource source tree. */
abstract class PackageCloudUiResources @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val hostRes: DirectoryProperty
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cloudRes: DirectoryProperty
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val hostSource: DirectoryProperty
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cloudSource: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val linkedHostResources: ConfigurableFileCollection
    @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val packScript: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val aapt2Binary: RegularFileProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val androidJar: RegularFileProperty
    @get:OutputDirectory abstract val generatedJava: DirectoryProperty
    @get:OutputFile abstract val resourceArchive: RegularFileProperty

    @TaskAction fun link() {
        val hostLinked = linkedHostResources.files.flatMap { input ->
            if (input.isDirectory) input.walkTopDown().filter(File::isFile).toList() else listOf(input)
        }.filter { it.name.endsWith(".ap_") }.distinct()
        check(hostLinked.size == 1) { "Expected one linked host resource archive, got: $hostLinked" }
        val java = generatedJava.get().asFile
        java.deleteRecursively()
        java.mkdirs()
        exec.exec {
            commandLine("python3", packScript.get().asFile.absolutePath,
                "--aapt2", aapt2Binary.get().asFile.absolutePath,
                "--android-jar", androidJar.get().asFile.absolutePath,
                "--host-res", hostRes.get().asFile.absolutePath,
                "--cloud-res", cloudRes.get().asFile.absolutePath,
                "--host-source", hostSource.get().asFile.absolutePath,
                "--cloud-source", cloudSource.get().asFile.absolutePath,
                "--host-linked-res", hostLinked.single().absolutePath,
                "--output", resourceArchive.get().asFile.absolutePath,
                "--java-output", java.absolutePath)
        }
    }
}

/** Only classes physically compiled from cloud-ui/src become the module. */
abstract class CloudUiClasses : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val projectJars: ListProperty<RegularFile>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val projectDirs: ListProperty<Directory>
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cloudAssets: DirectoryProperty
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val resourceArchive: RegularFileProperty
    @get:OutputFile abstract val target: RegularFileProperty

    @TaskAction fun pack() {
        val entries = sortedMapOf<String, ByteArray>()
        fun add(name: String, bytes: ByteArray) {
            if (!(name.endsWith(".class") || name.endsWith(".kotlin_module"))) return
            val old = entries.putIfAbsent(name, bytes)
            check(old == null || old.contentEquals(bytes)) { "Duplicate cloud class: $name" }
        }
        projectDirs.get().forEach { dir ->
            dir.asFile.walkTopDown().filter(File::isFile).forEach { file ->
                add(file.relativeTo(dir.asFile).invariantSeparatorsPath, file.readBytes())
            }
        }
        projectJars.get().forEach { jar ->
            ZipFile(jar.asFile).use { zip ->
                zip.entries().asSequence().filter { !it.isDirectory &&
                    (it.name.endsWith(".class") || it.name.endsWith(".kotlin_module")) }.forEach { entry ->
                    add(entry.name, zip.getInputStream(entry).use { it.readBytes() })
                }
            }
        }
        val requiredClasses = listOf(
            "com/example/cloud/features/RealCloudUiEntry.class",
            "com/example/cloud/features/RealCloudWalletEntry.class",
            "com/example/cloud/features/RealCloudGameSpaceEntry.class",
            "com/example/cloud/features/RealCloudGameSpaceLaunchPolicy.class",
            "com/example/cloud/features/RealCloudGfxPresetPolicy.class",
            "com/example/cloud/features/RealCloudFrameRatePolicy.class",
            "com/example/cloud/features/RealCloudDeviceMetricsPolicy.class",
            "com/example/ui/zayon/gq.class",
            "com/example/ui/zayon/fq.class",
            "com/example/cloud/features/RealCloudOverlayEntry.class",
            "com/example/ui/zayon/OverlayPanelController.class",
            "com/example/ui/zayon/OverlayPanelView.class",
            "com/example/ui/zayon/TextureSheet.class",
            "com/example/ui/zayon/q20.class",
            "com/example/ui/zayon/qm0.class",
            "com/example/ui/zayon/rc.class",
            "com/example/ui/zayon/GameCatalogCache.class",
            "com/example/ui/zayon/ZyBox.class",
            "com/example/ui/zayon/ZyTextView.class",
            "com/example/ui/zayon/nav/NavBarView.class",
            "com/example/data/games/GameLibrary.class",
            "com/example/data/games/CloudGameCatalog.class",
            "com/example/ui/zayon/gamespace/CloudGameSpaceScreen.class",
            "com/zayon/optimize/ui/gamelab/TouchTestController.class",
            "com/zayon/optimize/ui/gamelab/TouchTestView.class",
            "com/zayon/optimize/ui/gamelab/TouchTestLayout.class",
            "com/example/ui/zayon/GameLaunchSheet.class",
            "com/example/ui/zayon/GameLaunchAction.class",
            "com/example/ui/zayon/s80.class",
            "com/example/ui/zayon/modemain/PosterView.class",
            "com/example/ui/zayon/modemain/HoldButtonView.class",
            "com/example/ui/zayon/modemain/ChevronsView.class",
            "com/example/ui/zayon/modemain/GlassPillView.class",
            "com/example/ui/navigation/AppScreen.class",
            "com/example/ui/navigation/NavigationStateKt.class",
            "com/example/ui/viewmodel/MainViewModel.class",
            "com/example/ui/viewmodel/LogsViewModel.class",
            "com/example/data/system/DeviceDiagnostics.class",
            "com/example/data/freefire/FreeFireDetector.class",
            "com/example/data/logs/ActiveAppsCollector.class",
            "com/example/data/logs/PingMath.class",
            "com/example/data/logs/PingSampler.class",
            "com/example/ui/zayon/TokenBalanceSheet.class",
            "com/example/ui/zayon/TokenGaugeView.class",
            "com/example/ui/zayon/TokenSheetBackgroundDrawable.class",
            "com/example/CloudMainAppKt.class",
            "com/example/ui/zayon/ZayonHomeScreenKt.class",
            "com/example/ui/zayon/ZayonProfileScreenKt.class",
            "com/example/ui/zayon/GuarlyProfileView.class",
            "com/example/ui/zayon/GuarlyIdentitySheet.class",
            "com/example/ui/zayon/GuarlyProfileVisuals.class",
            "com/example/ui/zayon/ZayonSettingsScreenKt.class",
            "com/example/ui/zayon/ZayonGamePickerSheetKt.class",
            "com/example/ui/gamelab/GameLabScreenKt.class",
            "com/example/ui/navigation/GuarlyNavigationKt.class"
        )
        check(requiredClasses.all(entries::containsKey)) { "Actual Guarly feature classes absent from cloud module" }
        check(entries.keys.none { it.startsWith("androidx/") || it.startsWith("kotlin/") ||
            it.startsWith("kotlinx/") || it.startsWith("com/example/cloud/ui/") }) {
            "Cloud artifact unexpectedly contains host/shared runtime classes"
        }
        val assetRoot = cloudAssets.get().asFile
        assetRoot.walkTopDown().filter(File::isFile).forEach { asset ->
            val name = asset.relativeTo(assetRoot).invariantSeparatorsPath
            check(name.startsWith("guarly-cloud/") && entries.putIfAbsent(name, asset.readBytes()) == null) {
                "Unexpected or duplicate cloud resource: $name"
            }
        }
        check(entries.putIfAbsent("guarly-cloud/resources/ui-resources.apk",
            resourceArchive.get().asFile.readBytes()) == null) { "Duplicate cloud resource archive" }
        val out = target.get().asFile
        out.parentFile.mkdirs()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name).apply { time = 0L })
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }
}

/** D8 produces a real executable module, not a second installable APK. */
abstract class DexCloudUi @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE) abstract val classesJar: RegularFileProperty
    @get:Classpath abstract val compileClasspath: ConfigurableFileCollection
    @get:Classpath abstract val bootLibraries: ConfigurableFileCollection
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val d8Binary: RegularFileProperty
    @get:OutputFile abstract val target: RegularFileProperty

    @TaskAction fun dex() {
        val work = temporaryDir
        val outDir = work.resolve("dex").apply { deleteRecursively(); mkdirs() }
        val aarDir = work.resolve("aar").apply { deleteRecursively(); mkdirs() }
        val args = mutableListOf("--release", "--min-api", "24", "--output", outDir.absolutePath)
        bootLibraries.files.sortedBy { it.path }.forEach { args += listOf("--lib", it.absolutePath) }
        compileClasspath.files.sortedBy { it.path }.forEachIndexed { idx, file ->
            if (file.extension == "aar") {
                ZipFile(file).use { zip ->
                    zip.entries().asSequence().filter { !it.isDirectory &&
                        (it.name == "classes.jar" || (it.name.startsWith("libs/") && it.name.endsWith(".jar"))) }
                        .forEachIndexed { n, item ->
                            val extracted = aarDir.resolve("${idx}_${n}.jar")
                            zip.getInputStream(item).use { stream -> extracted.outputStream().use { stream.copyTo(it) } }
                            args += listOf("--classpath", extracted.absolutePath)
                        }
                }
            } else if (file.isDirectory || file.extension == "jar") args += listOf("--classpath", file.absolutePath)
        }
        args += classesJar.get().asFile.absolutePath
        exec.exec {
            commandLine(listOf(d8Binary.get().asFile.absolutePath) + args)
        }
        val dex = outDir.listFiles { f -> f.isFile && f.name.matches(Regex("classes[0-9]*[.]dex")) }
            ?.sortedBy { it.name }.orEmpty()
        check(dex.isNotEmpty() && dex.first().name == "classes.dex") { "D8 produced no module dex" }
        val out = target.get().asFile
        out.parentFile.mkdirs()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            dex.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name).apply { time = 0L })
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            ZipFile(classesJar.get().asFile).use { source ->
                source.entries().asSequence().filter { !it.isDirectory && it.name.startsWith("guarly-cloud/") }
                    .sortedBy { it.name }.forEach { asset ->
                        zip.putNextEntry(ZipEntry(asset.name).apply { time = 0L })
                        source.getInputStream(asset).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        }
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    val resources = tasks.register<PackageCloudUiResources>("packageCloudUiResourcesRelease") {
        hostRes.set(rootProject.layout.projectDirectory.dir("app/src/main/res"))
        cloudRes.set(layout.projectDirectory.dir("src/main/cloudResources/res"))
        hostSource.set(rootProject.layout.projectDirectory.dir("app/src/main/java"))
        cloudSource.set(layout.projectDirectory.dir("src/main/java"))
        linkedHostResources.from(project(":app").tasks.matching { it.name == "processReleaseResources" })
        dependsOn(":app:processReleaseResources")
        packScript.set(layout.projectDirectory.file("tools/package-cloud-ui-resources.py"))
        aapt2Binary.set(androidComponents.sdkComponents.sdkDirectory.map { it.file("build-tools/36.1.0/aapt2") })
        androidJar.set(androidComponents.sdkComponents.sdkDirectory.map { it.file("platforms/android-36.1/android.jar") })
        generatedJava.set(layout.buildDirectory.dir("generated/cloudUiResources/release/java"))
        resourceArchive.set(layout.buildDirectory.file("generated/cloudUiResources/release/ui-resources.apk"))
    }
    variant.sources.java?.addGeneratedSourceDirectory(resources, PackageCloudUiResources::generatedJava)
    val compiled = tasks.register<CloudUiClasses>("cloudUiReleaseClasses") {
        target.set(layout.buildDirectory.file("outputs/cloud-test/ui-classes.jar"))
        cloudAssets.set(layout.projectDirectory.dir("src/main/cloudAssets"))
        resourceArchive.set(resources.flatMap { it.resourceArchive })
    }
    variant.artifacts.forScope(ScopedArtifacts.Scope.PROJECT).use(compiled)
        .toGet(ScopedArtifact.CLASSES, CloudUiClasses::projectJars, CloudUiClasses::projectDirs)

    tasks.register<DexCloudUi>("assembleCloudUiRelease") {
        classesJar.set(compiled.flatMap { it.target })
        compileClasspath.from(configurations.named("releaseCompileClasspath"))
        bootLibraries.from(androidComponents.sdkComponents.bootClasspath)
        d8Binary.set(androidComponents.sdkComponents.sdkDirectory.map { it.file("build-tools/36.1.0/d8") })
        target.set(layout.buildDirectory.file("outputs/cloud/ui-shell.jar"))
    }
}
