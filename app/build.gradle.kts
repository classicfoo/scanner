plugins { id("com.android.application") }
android {
    namespace = "com.classicfoo.scanner"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.classicfoo.scanner"
        minSdk = 29
        targetSdk = 35
        versionCode = 13
        versionName = "0.3.0"
    }
    signingConfigs {
        getByName("debug") {
            storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
