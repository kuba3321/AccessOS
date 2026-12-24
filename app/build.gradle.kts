plugins {
    id("com.android.application") version "9.0.1"
}

android {
    namespace = "pl.accessos"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.accessos"
        minSdk = 28
        targetSdk = 36
        versionCode = 12
        versionName = "0.4.1"
        manifestPlaceholders["gmailQaEnabled"] = (project.findProperty("gmailQa") == "true").toString()
        val explore = project.findProperty("exploreQa") == "true"
        manifestPlaceholders["exploreQaEnabled"] = explore.toString()
        manifestPlaceholders["walkQaEnabled"] = (project.findProperty("walkQa") == "true" && !explore).toString()
        manifestPlaceholders["journeyEnabled"] = (explore || project.findProperty("walkQa") == "true").toString()
        testInstrumentationRunner = "pl.accessos.PilotChecks"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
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
