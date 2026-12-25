plugins {
    id("com.android.application") version "9.0.1"
}

android {
    buildFeatures { buildConfig = true }
    val origin = providers.gradleProperty("milaOrigin").getOrElse("")
    require(origin.matches(Regex("[a-z0-9./:-]*")))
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
        versionCode = 23
        versionName = "0.6.0"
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
            isDebuggable = false
            signingConfig = signingConfigs.findByName("privatePilot")
            matchingFallbacks += "release"
        }
        create("mobileQa") {
            initWith(getByName("release"))
            applicationIdSuffix = ".qa"
            manifestPlaceholders["appLabel"] = "AccessOS QA"
            manifestPlaceholders["liveLabel"] = "Mila QA"
            buildConfigField("String", "MILA_ORIGIN", "\"https://mila-test.run.app\"")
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
    sourceSets["main"].assets.directories.add(rootProject.file(".local/models").path)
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
