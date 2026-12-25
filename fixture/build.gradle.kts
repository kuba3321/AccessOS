plugins { id("com.android.application") version "9.0.1" }
android {
    val password = providers.environmentVariable("MILA_SIGN_PASSWORD").orNull
    if (password != null) signingConfigs.create("privatePilot") {
        storeFile = rootProject.file(".local/private43/pilot.p12")
        storePassword = password
        keyAlias = "pilot"
        keyPassword = password
    }
    buildTypes {
        create("pilot") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = signingConfigs.findByName("privatePilot")
        }
    }
    namespace = "pl.accessos.fixture"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.accessos.fixture"
        minSdk = 33
        targetSdk = 36
        versionCode = 2
        versionName = "0.5.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
