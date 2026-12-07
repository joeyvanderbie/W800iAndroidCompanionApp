plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.w800companion"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.w800companion"
        // Android 12+: the new Bluetooth runtime permissions exist on every supported version.
        minSdk = 31
        targetSdk = 36
        versionCode = 15
        versionName = "1.5.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}

// ---------------------------------------------------------------------------
// Bundle the W800i MIDlet (built by :midlet) into the APK's assets, so the app
// can send W800Companion.jar to the old phone over Bluetooth.
// ---------------------------------------------------------------------------

val midlet: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    midlet(project(mapOf("path" to ":midlet", "configuration" to "midletDist")))
}

abstract class BundleMidletTask : DefaultTask() {
    @get:InputFiles
    abstract val midletFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val target = outputDir.get().asFile.resolve("midlet")
        target.deleteRecursively()
        target.mkdirs()
        midletFiles.asFileTree.forEach { it.copyTo(target.resolve(it.name), overwrite = true) }
    }
}

val bundleMidlet = tasks.register<BundleMidletTask>("bundleMidlet") {
    midletFiles.from(midlet)
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleMidlet, BundleMidletTask::outputDir)
    }
}

tasks.withType<Test>().configureEach {
    val vectors = rootProject.layout.projectDirectory.file("docs/protocol-test-vectors.txt")
    inputs.file(vectors)
    systemProperty("vectors", vectors.asFile.absolutePath)
}
