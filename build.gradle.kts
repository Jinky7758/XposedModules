import org.gradle.api.tasks.compile.JavaCompile

plugins {
    alias(libs.plugins.android.application) apply false
}

allprojects {
    group = "com.example.adskip"
    version = "1.0.0"

    extra["androidJar"] = rootProject.file("${System.getenv("ANDROID_HOME") ?: "D:/repository/Android/Sdk"}/platforms/android-34/android.jar")
    // 从 libxposed AAR 解包出的纯 classes.jar（java-library 模块需要 jar 才能编译）
    extra["libxposedApi"] = rootProject.file("libs/extracted/libxposed-api-102.jar")
    extra["libxposedInterface"] = rootProject.file("libs/extracted/libxposed-interface-102.jar")
}

// 公共 Java 模块统一 Java 版本（AGP 业务模块各自在自己的 build.gradle.kts 配置）
subprojects {
    // Windows 下 javac 默认用 GBK，源码含中文注释会编译失败，统一 UTF-8
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    plugins.withId("java-library") {
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.toVersion(libs.versions.java.get())
            targetCompatibility = JavaVersion.toVersion(libs.versions.java.get())
        }
        dependencies.apply {
            add("compileOnly", files(rootProject.extra["androidJar"] as java.io.File))
        }
    }
}
