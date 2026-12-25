import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import javax.xml.parsers.DocumentBuilderFactory

// Windows (desktop) build of ECG Edge Monitor.
//
// The screens, view models, parsers, database, alert rules and demo mode are NOT copied by hand:
// they are taken from ../android at build time, so both apps always stay the same.
// Only the platform parts (Bluetooth, notifications, permissions, file export, window) live here.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
}

// Raise this for every new installer, so Windows replaces the older version.
val appVersion = "1.0.1"
val androidApp = layout.projectDirectory.dir("../android/app/src")

// ---------- Shared Android sources ----------

val syncSharedSources by tasks.registering(Sync::class) {
    description = "Copies the platform-independent Kotlin files of the Android app."
    from(androidApp.dir("main/java")) {
        // Android-only files. Each one has a Windows version in src/main/kotlin.
        exclude(
            "**/EcgApp.kt",
            "**/di/AppModule.kt",
            "**/service/**",
            "**/transport/ble/**",
            "**/util/**",
            "**/ui/MainActivity.kt",
            "**/ui/common/PermissionCard.kt",
        )
    }
    into(layout.buildDirectory.dir("generated/shared/main"))
}

val syncSharedTests by tasks.registering(Sync::class) {
    description = "Copies the unit tests and the Compose UI tests of the Android app."
    from(androidApp.dir("test/java"))
    from(androidApp.dir("androidTest/java")) {
        // The UI tests only need the Android runner removed.
        filter { line -> line.takeUnless { "AndroidJUnit4" in it || "org.junit.runner.RunWith" in it } }
    }
    into(layout.buildDirectory.dir("generated/shared/test"))
}

/** Turns strings.xml (plus Windows wording) into the `R.string` ids the shared screens use. */
abstract class GenerateResources : DefaultTask() {
    @get:InputFile abstract val base: RegularFileProperty
    @get:InputFile abstract val overrides: RegularFileProperty
    @get:Input abstract val versionName: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    private fun read(file: File): Map<String, String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val e = nodes.item(i) as org.w3c.dom.Element
            e.getAttribute("name") to unescape(e.textContent)
        }
    }

    /** Android string rules: "quoted" text keeps its spaces, and \' \" \n are escapes. */
    private fun unescape(raw: String): String {
        val t = raw.trim()
        val body = if (t.length >= 2 && t.startsWith('"') && t.endsWith('"')) t.substring(1, t.length - 1) else t
        return body.replace("\\n", "\n").replace("\\'", "'").replace("\\\"", "\"")
    }

    private fun literal(s: String) =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("$", "\\$") + "\""

    @TaskAction
    fun run() {
        val strings = read(base.get().asFile)
        val desktop = read(overrides.get().asFile)
        val unknown = desktop.keys - strings.keys
        check(unknown.isEmpty()) { "Not in strings.xml: $unknown" }
        val all = (strings + desktop).toList()

        val dir = outputDir.get().asFile.resolve("com/rongon/ecgmonitor").apply { mkdirs() }
        dir.resolve("R.kt").writeText(
            buildString {
                appendLine("// Generated from strings.xml. Do not edit.")
                appendLine("package com.rongon.ecgmonitor")
                appendLine()
                appendLine("object R {")
                appendLine("    @Suppress(\"ConstPropertyName\")")
                appendLine("    object string {")
                all.forEachIndexed { i, (name, _) -> appendLine("        const val $name: Int = $i") }
                appendLine("    }")
                appendLine("}")
                appendLine()
                appendLine("internal val STRING_TABLE: Array<String> = arrayOf(")
                all.forEach { (_, text) -> appendLine("    ${literal(text)},") }
                appendLine(")")
            },
        )
        dir.resolve("BuildConfig.kt").writeText(
            """
            |// Generated. Do not edit.
            |package com.rongon.ecgmonitor
            |
            |object BuildConfig {
            |    const val VERSION_NAME: String = "${versionName.get()}"
            |}
            |
            """.trimMargin(),
        )
    }
}

val generateResources by tasks.registering(GenerateResources::class) {
    base.set(androidApp.file("main/res/values/strings.xml"))
    overrides.set(layout.projectDirectory.file("src/main/strings/strings_windows.xml"))
    versionName.set(appVersion)
    outputDir.set(layout.buildDirectory.dir("generated/resources"))
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    sourceSets {
        main {
            kotlin.srcDir(syncSharedSources)
            kotlin.srcDir(generateResources)
        }
        test { kotlin.srcDir(syncSharedTests) }
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

ksp { arg("room.schemaLocation", layout.buildDirectory.dir("schemas").get().asFile.path) }

// ---------- Dependencies ----------

/** Compose runtime for the computer that builds the app. */
val composePlatform: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = if (System.getProperty("os.arch") in listOf("aarch64", "arm64")) "arm64" else "x64"
    when {
        "win" in os -> "windows"
        "mac" in os -> "macos"
        else -> "linux"
    } + "-$arch"
}

dependencies {
    implementation("org.jetbrains.compose.desktop:desktop-jvm-$composePlatform:${libs.versions.compose.get()}")
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.tooling.preview)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)

    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.sqlite.bundled)
    implementation(libs.datastore.preferences)
    implementation(libs.annotation)
    implementation(libs.javax.inject)
    implementation(libs.coroutines.swing)
    implementation(libs.serialization.json)

    // Bluetooth LE through the Windows (WinRT) Bluetooth API.
    implementation(libs.kable.core)
    implementation(libs.kable.btleplug)
    implementation(libs.jna)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.compose.ui.test.junit4)
}

// ---------- Windows installer ----------

compose.desktop {
    application {
        mainClass = "com.rongon.ecgmonitor.MainKt"
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8")

        buildTypes.release.proguard {
            configurationFiles.from(project.file("proguard-desktop.pro"))
            obfuscate.set(false)
            optimize.set(false)
        }

        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "ECG Edge Monitor"
            packageVersion = appVersion
            description = "ECG Edge Monitor"
            vendor = "Shoumik Zaman Rongon"
            copyright = "Research and educational prototype. Not a medical device."
            modules("java.instrument", "java.management", "java.naming", "jdk.unsupported", "jdk.accessibility")
            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menu = true
                menuGroup = "ECG Edge Monitor"
                shortcut = true
                perUserInstall = true
                dirChooser = true
                // Keep this value: it lets a newer installer replace the older version.
                upgradeUuid = "5b7c1b0e-6a0f-4f0b-9a55-2c4a1f3f7d21"
            }
            linux { iconFile.set(project.file("icons/icon.png")) }
        }
    }
}
