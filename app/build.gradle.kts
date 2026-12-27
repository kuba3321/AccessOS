import java.security.MessageDigest

plugins {
    id("com.android.application") version "9.0.1"
}

android {
    buildFeatures { buildConfig = true }
    val origin = providers.gradleProperty("milaOrigin").getOrElse("")
    require(origin.matches(Regex("[a-z0-9./:-]*")))
    // Only public checksums of the signing certificate and the designated test subject.
    // These are NOT OAuth credentials. No pilot binding is enrolled by default.
    val approved100 = providers.gradleProperty("approvedTestAgent100").orNull == "yes"
    val tester102 = providers.gradleProperty("tester102").orNull == "yes"
    val bindings100 = listOf("MCP_TEST_CERT100", if(tester102) "MCP_TEST_MAIL102" else "MCP_TEST_SUB100").associateWith {
        if (approved100) providers.environmentVariable(it).getOrElse("") else ""
    }
    if (approved100) require(bindings100.values.distinct().size == 2 &&
        bindings100.values.all { it.matches(Regex("[a-f0-9]{64}")) }) { "Missing reviewed test binding" }
    val pilotStore = rootProject.file(".local/private43/pilot.p12")
    val pilotPassword = providers.environmentVariable("MILA_SIGN_PASSWORD").orNull
    if (pilotPassword != null) signingConfigs.create("privatePilot") {
        storeFile = pilotStore
        storePassword = pilotPassword
        keyAlias = "pilot"
        keyPassword = pilotPassword
    }
    namespace = "pl.accessos"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.accessos"
        minSdk = 28
        targetSdk = 36
        listOf("MCP_TEST_CERT100","MCP_TEST_SUB100","MCP_TEST_MAIL102").forEach { buildConfigField("String", it, "\"\"") }
        versionCode = 77
        versionName = "0.10.3-dev"
        buildConfigField("String", "MILA_ORIGIN", "\"$origin\"")
        manifestPlaceholders["appLabel"] = "AccessOS"
        manifestPlaceholders["liveLabel"] = "Mila Live"
        manifestPlaceholders["gmailQaEnabled"] = (project.findProperty("gmailQa") == "true").toString()
        val explore = project.findProperty("exploreQa") == "true"
        manifestPlaceholders["exploreQaEnabled"] = explore.toString()
        manifestPlaceholders["walkQaEnabled"] = (project.findProperty("walkQa") == "true" && !explore).toString()
        manifestPlaceholders["journeyEnabled"] = (explore || project.findProperty("walkQa") == "true").toString()
        testInstrumentationRunner = "pl.accessos.PilotChecks"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    // Separate no-provider test build, with the same assistant entry points as release.
    buildTypes {
        getByName("debug") {
            buildConfigField("String", "MILA_ORIGIN", "\"\"")
            manifestPlaceholders["appLabel"] = "AccessOS Lab"
            manifestPlaceholders["liveLabel"] = "Mila Lab"
        }
        create("pilot") {
            initWith(getByName("release"))
            applicationIdSuffix = ".pilot"
            bindings100.forEach { (key,value) -> buildConfigField("String", key, "\"$value\"") }
            isDebuggable = false
            signingConfig = signingConfigs.findByName("privatePilot")
            matchingFallbacks += "release"
        }
        create("mobileQa") {
            initWith(getByName("release"))
            applicationIdSuffix = ".qa"
            manifestPlaceholders["appLabel"] = "AccessOS QA"
            manifestPlaceholders["liveLabel"] = "Mila QA"
            // The test runner can only connect to a pinned, no-default-traffic revision.
            val voiceQa = providers.gradleProperty("voiceTrial101").orNull == "yes"
            val qaStage=providers.gradleProperty("controlTrial166").orNull
            require(qaStage==null || voiceQa && qaStage in setOf("stageiii","stageiv","stageclose"))
            val qaOrigin = if (voiceQa) "https://oai-${qaStage ?: "runtime103"}---mila-example.invalid"
                else "https://mila-test.run.app"
            buildConfigField("String", "MILA_ORIGIN", "\"$qaOrigin\"")
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    sourceSets["pilot"].res.srcDir("src/release/res")
    sourceSets["pilot"].manifest.srcFile("src/release/AndroidManifest.xml")
    sourceSets["pilot"].kotlin.directories.add(file("src/release/java").path)
    sourceSets["mobileQa"].kotlin.directories.add(file("src/release/java").path)
    if (project.findProperty("testMobile") == "true") testBuildType = "mobileQa"
    sourceSets["main"].assets.directories.add(rootProject.file(".local/voices042/assets").path)
    if (project.findProperty("voicePreviews") == "true") {
        sourceSets["pilot"].assets.directories.add(rootProject.file(".local/voices045/assets").path)
        sourceSets["pilot"].assets.directories.add(rootProject.file(".local/voices046/assets").path)
    }
    if (providers.gradleProperty("voiceTrial101").orNull == "yes") {
        sourceSets["mobileQa"].assets.directories.add(rootProject.file(".local/voices045/assets").path)
        sourceSets["mobileQa"].assets.directories.add(rootProject.file(".local/voices046/assets").path)
    }
    sourceSets["main"].assets.directories.add(rootProject.file(".local/models").path)
    sourceSets["main"].assets.directories.add(rootProject.file(".local/ocr101/assets").path)
    // The identical deterministic suites also run on ART inside the isolated test APK.
    sourceSets["androidTest"].kotlin.directories.add(file("src/test/java").path)
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.alphacephei:vosk-android:0.3.75")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation(files(rootProject.file(".local/downloads/sherpa.aar")))
    implementation(files(rootProject.file(".local/ocr101/tess.aar")))
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("junit:junit:4.13.2")
}

val checkSpeechModels by tasks.registering {
    val required = listOf("listen/am/final.mdl", "listen/graph/Gr.fst", "voice/tokens.txt",
        "voice/espeak-ng-data/pl_dict", "voice/pl_PL-justyna_wg_glos-medium.onnx")
    val models = rootProject.file(".local/models")
    doLast {
        check(required.all { models.resolve(it).isFile }) { "Brak modeli. Uruchom tools/Models.ps1." }
    }
}
tasks.named("preBuild") { dependsOn(checkSpeechModels) }

val checkOcr101 by tasks.registering {
    val ocr = rootProject.file(".local/ocr101")
    val pins = mapOf(
        "tess.aar" to "bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a",
        "assets/ocr101/pol.traineddata" to "c4476cdbc0e33d898d32345122b7be1cbf85ace15f920f06c7714756e1ef79b2"
    )
    doLast {
        for ((path, pin) in pins) {
            val file = ocr.resolve(path)
            check(file.isFile && file.length() in 1L..16_000_000 &&
                MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                    .joinToString("") { "%02x".format(it) } == pin) { "Sprawdz pliki OCR. Uruchom tools/Ocr101.ps1." }
        }
        check(listOf("android", "tess", "tessdata", "lept", "png", "jpeg")
            .all { ocr.resolve("assets/ocr101/$it.txt").isFile }) { "Brak licencji OCR. Uruchom tools/Ocr101.ps1." }
    }
}
tasks.named("preBuild") { dependsOn(checkOcr101) }
