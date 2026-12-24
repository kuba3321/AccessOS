plugins { id("com.android.application") version "9.0.1" }
android {
    namespace = "pl.accessos.fixture"
    compileSdk = 36
    defaultConfig {
        applicationId = "pl.accessos.fixture"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "0.4.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
