pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "XposedModules"

// ===== 公共基础层（java-library，可复用到任意 Xposed 模块）=====
include(":xposed-compat")   // libxposed 102 API 封装（Hook 工具 / 日志）
include(":common")          // 通用工具（反射 / View 树 / 轮询）
include(":ad-core")         // 广告跳过抽象框架（Detector / Skipper 接口）

// ===== 业务模块层（application，每个是一个独立的 Xposed 模块 APK）=====
include(":adskip-moviexia") // 电影侠插播广告跳过
include(":v2vpn-enhance")   // V2VPN 优化增强（API 102）
// 后续新增模块：include(":adskip-xxx")
