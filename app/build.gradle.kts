plugins { id("com.android.application") }

android {
    namespace = "id.jadwalshalat"
    compileSdk = 36
    defaultConfig {
        applicationId = "id.jadwalshalat"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Untuk pemakaian pribadi. Ganti dengan keystore sendiri sebelum dipublikasikan.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies { testImplementation("junit:junit:4.13.2") }
