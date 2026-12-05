plugins {
    `java-library`
}

dependencies {
    // libxposed 102：编译期依赖，运行时由 LSPosed 提供，不打包进 APK
    compileOnly(files(rootProject.extra["libxposedApi"] as java.io.File))
    compileOnly(files(rootProject.extra["libxposedInterface"] as java.io.File))
}
