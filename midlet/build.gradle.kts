/*
 * Builds the J2ME MIDlet for the Sony Ericsson W800i.
 *
 * Modern javac can no longer produce bytecode for CLDC 1.1 (Java 1.3 class
 * files, StringBuffer-based string concatenation, StackMap preverification),
 * so the pipeline is:
 *
 *   1. compileMidlet - Eclipse compiler (ECJ 4.6.1) with -source/-target 1.3
 *                      against the CLDC 1.1 + MIDP 2.0 + JSR-82 API jars only,
 *                      so any accidental use of Java SE APIs fails the build.
 *   2. rawJar        - classes + icon + MIDlet manifest.
 *   3. preverify     - ProGuard 6 with -microedition: shrink, obfuscate and add
 *                      CLDC StackMap attributes (replaces Sun's `preverify`).
 *   4. jad           - writes the .jad descriptor with the real jar size.
 *
 * Output: midlet/build/dist/W800Companion.jar + W800Companion.jad
 *
 * The codec is unit tested on the normal JVM (`test`), using the shared
 * vectors in docs/protocol-test-vectors.txt.
 */

plugins {
    java
}

val midletName = "W800 Companion"
val midletVendor = "W800 Companion"
val midletVersion = "1.11.0"
val midletClass = "w800companion.CompanionMidlet"
val jarBaseName = "W800Companion"

val ecj: Configuration by configurations.creating { isTransitive = false }
val proguardTool: Configuration by configurations.creating { isTransitive = false }
val j2meApi: Configuration by configurations.creating { isTransitive = false }

/** Consumed by :app, which bundles the MIDlet so it can be sent to the W800i. */
val midletDist: Configuration by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}

dependencies {
    ecj(libs.j2me.ecj)
    proguardTool(libs.j2me.proguard)
    j2meApi(libs.j2me.cldc)
    j2meApi(libs.j2me.midp)
    j2meApi(libs.j2me.jsr82)

    testImplementation(libs.junit)
}

// The MIDlet sources are compiled by ECJ (below), not by the java plugin.
sourceSets {
    main {
        java.setSrcDirs(emptyList<String>())
        resources.setSrcDirs(emptyList<String>())
    }
}
tasks.named<Jar>("jar") { enabled = false }

val midletSrc = layout.projectDirectory.dir("src/main/java")
val midletResources = layout.projectDirectory.dir("src/main/resources")
val classesDir = layout.buildDirectory.dir("classes/midlet")
val distDir = layout.buildDirectory.dir("dist")

val compileMidlet by tasks.registering(JavaExec::class) {
    group = "build"
    description = "Compiles the MIDlet with ECJ for CLDC 1.1 (Java 1.3 bytecode)."
    classpath = ecj
    mainClass.set("org.eclipse.jdt.internal.compiler.batch.Main")
    inputs.dir(midletSrc)
    inputs.files(j2meApi)
    outputs.dir(classesDir)
    val apiPath = j2meApi
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-source", "1.3", "-target", "1.3",
            "-encoding", "UTF-8",
            "-nowarn",
            "-bootclasspath", apiPath.asPath,
            "-d", classesDir.get().asFile.absolutePath,
            midletSrc.asFile.absolutePath,
        )
    })
    doFirst { classesDir.get().asFile.deleteRecursively() }
}

val rawJar by tasks.registering(Jar::class) {
    description = "Packages the un-preverified MIDlet classes with the MIDlet manifest."
    from(compileMidlet)
    from(midletResources)
    archiveFileName.set("$jarBaseName-raw.jar")
    destinationDirectory.set(layout.buildDirectory.dir("tmp/midlet"))
    manifest {
        attributes(
            "MIDlet-Name" to midletName,
            "MIDlet-Vendor" to midletVendor,
            "MIDlet-Version" to midletVersion,
            "MIDlet-1" to "$midletName,/icon.png,$midletClass",
            "MIDlet-Icon" to "/icon.png",
            "MIDlet-Description" to "Calls, SMS and WhatsApp notifications from your Android phone",
            "MicroEdition-Profile" to "MIDP-2.0",
            "MicroEdition-Configuration" to "CLDC-1.1",
        )
    }
}

val preverify by tasks.registering(JavaExec::class) {
    group = "build"
    description = "Shrinks the MIDlet and adds CLDC StackMap attributes using ProGuard."
    classpath = proguardTool
    mainClass.set("proguard.ProGuard")
    val inJar = rawJar.flatMap { it.archiveFile }
    val outJar = distDir.map { it.file("$jarBaseName.jar") }
    val config = layout.projectDirectory.file("proguard.pro")
    val apiPath = j2meApi
    inputs.file(inJar)
    inputs.file(config)
    inputs.files(j2meApi)
    outputs.file(outJar)
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(
            "-injars", inJar.get().asFile.absolutePath,
            "-outjars", outJar.get().asFile.absolutePath,
            "-libraryjars", apiPath.asPath,
            "-include", config.asFile.absolutePath,
        )
    })
    doFirst { outJar.get().asFile.delete() }
}

val jad by tasks.registering {
    group = "build"
    description = "Writes the .jad descriptor for the preverified MIDlet jar."
    val jarFile = distDir.map { it.file("$jarBaseName.jar") }
    val jadFile = distDir.map { it.file("$jarBaseName.jad") }
    dependsOn(preverify)
    inputs.file(jarFile)
    outputs.file(jadFile)
    doLast {
        val size = jarFile.get().asFile.length()
        jadFile.get().asFile.writeText(
            listOf(
                "MIDlet-1: $midletName,/icon.png,$midletClass",
                "MIDlet-Name: $midletName",
                "MIDlet-Vendor: $midletVendor",
                "MIDlet-Version: $midletVersion",
                "MIDlet-Icon: /icon.png",
                "MIDlet-Description: Calls, SMS and WhatsApp notifications from your Android phone",
                "MIDlet-Jar-URL: $jarBaseName.jar",
                "MIDlet-Jar-Size: $size",
                "MicroEdition-Profile: MIDP-2.0",
                "MicroEdition-Configuration: CLDC-1.1",
            ).joinToString(separator = "\r\n", postfix = "\r\n"),
        )
    }
}

tasks.named("assemble") { dependsOn(jad) }

artifacts {
    add(midletDist.name, distDir) { builtBy(jad) }
}

// --- Tests: the codec runs unchanged on a desktop JVM -----------------------

dependencies {
    testImplementation(files(classesDir).builtBy(compileMidlet))
}

tasks.named<Test>("test") {
    systemProperty(
        "vectors",
        rootProject.layout.projectDirectory.file("docs/protocol-test-vectors.txt").asFile.absolutePath,
    )
    inputs.file(rootProject.layout.projectDirectory.file("docs/protocol-test-vectors.txt"))
    // TranslationsTest scans the MIDlet sources for T.t("...") texts.
    systemProperty("midletSources", midletSrc.asFile.absolutePath)
    inputs.dir(midletSrc)
}
