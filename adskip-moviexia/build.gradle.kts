plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.adskip.moviexia"
    compileSdk = libs.versions.compileSdk.get().toInt()
    buildToolsVersion = libs.versions.buildTools.get()

    defaultConfig {
        applicationId = "com.example.adskip.moviexia"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.java.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.java.get())
    }

    // AGP 9 起 debug 构建不再自动签名，必须显式指定 keystore，否则装到手机报"安装包已损坏"
    signingConfigs {
        getByName("debug") {
            storeFile = file(System.getProperty("user.home") + "/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(project(":ad-core"))
    implementation(project(":xposed-compat"))
    compileOnly(files(rootProject.extra["libxposedApi"] as java.io.File))
    compileOnly(files(rootProject.extra["libxposedInterface"] as java.io.File))
}
