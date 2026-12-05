plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "org.slim.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.slim.mobile"
        minSdk = 26
        targetSdk = 32
        versionCode = 1
        versionName = "0.1.0-diagnostic"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { testImplementation("junit:junit:4.13.2") }
