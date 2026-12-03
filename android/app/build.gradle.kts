import groovy.json.JsonSlurper

// MellowClock Android app (design files 43-44). AGP 9 compiles Kotlin itself (built-in Kotlin).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kover)
}

val specDir = rootProject.layout.projectDirectory.dir("../spec")

/** Copies files into a generated source folder, optionally renaming them. */
abstract class CopyIntoGenerated : DefaultTask() {
    @get:InputFiles abstract val sources: ConfigurableFileCollection
    @get:Input abstract val renames: MapProperty<String, String>
    @get:Input abstract val subdir: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile.resolve(subdir.get())
        outputDir.get().asFile.deleteRecursively()
        out.mkdirs()
        sources.files.forEach { f -> f.copyTo(out.resolve(renames.get()[f.name] ?: f.name), overwrite = true) }
    }
}

// spec/fade_spec_v1.json and spec/sound_catalog.json become assets.
val copySpecAssets = tasks.register<CopyIntoGenerated>("copySpecAssets") {
    sources.from(specDir.file("fade_spec_v1.json"), specDir.file("sound_catalog.json"))
    renames.set(emptyMap())
    subdir.set("")
}

// spec/stems/<id>_v1.wav become res/raw/<androidRaw>.wav, named from the catalogue.
@Suppress("UNCHECKED_CAST")
val catalog = JsonSlurper().parse(specDir.file("sound_catalog.json").asFile) as List<Map<String, String>>
val copyStems = tasks.register<CopyIntoGenerated>("copyStems") {
    sources.from(catalog.map { specDir.file(it.getValue("stemFile")) })
    renames.set(catalog.associate { it.getValue("stemFile").substringAfterLast('/') to it.getValue("androidRaw") + ".wav" })
    subdir.set("raw")
}

android {
    namespace = "app.mellowclock"
    compileSdk = 37 // Compose 1.12 needs 37; targetSdk stays at 36.
    defaultConfig {
        applicationId = "app.mellowclock.android" // Change the application ID here only.
        minSdk = 33
        targetSdk = 36 // Confirm against Play's target-API policy before each release.
        versionCode = 3
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            // R8 shrinks and obfuscates the code (Play flags apps with no obfuscation).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "wav" }
    testOptions { unitTests.isIncludeAndroidResources = true }
    lint {
        warningsAsErrors = true
        error += listOf("MissingPermission", "ExactAlarm")
        // Version bumps are a release task, not a build failure.
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copySpecAssets, CopyIntoGenerated::outputDir)
        variant.sources.res?.addGeneratedSourceDirectory(copyStems, CopyIntoGenerated::outputDir)
    }
}

// Store builds must carry the real sounds, which tools/release/release_build.py swaps in.
// (On packaging, not preReleaseBuild: lint runs that too.)
tasks.matching { it.name == "packageRelease" || it.name == "packageReleaseBundle" }.configureEach {
    doFirst {
        val left = catalog.filter { it.getValue("licence").startsWith("PLACEHOLDER") }.map { it.getValue("id") }
        if (left.isNotEmpty()) throw GradleException("placeholder sounds $left: build store releases with tools/release/release_build.py android")
    }
}

// Unit tests read the shared fixtures straight from spec/.
tasks.withType<Test>().configureEach { systemProperty("mellow.specDir", specDir.asFile.absolutePath) }

kover {
    reports {
        filters { includes { classes(
            "app.mellowclock.model.AlarmRules*",
            "app.mellowclock.scheduling.Reconciler*",
            "app.mellowclock.sounds.SoundLibrary*",
            "app.mellowclock.AlarmRepository*",
            "app.mellowclock.ringing.FadeShaper*",
        ) } }
        verify { rule { minBound(90) } }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.media3.exoplayer)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
