# XposedModules — 多模块 Xposed 框架

基于 **libxposed API 102**（LSPosed 2.x 现代 API）的广告跳过模块框架。采用 Gradle 多模块分层，公共能力抽离，新增 App 的跳过模块只需写一份配置 + 一个入口类。

## 技术栈

| 项 | 版本 / 方案 | 说明 |
|---|---|---|
| 构建脚本 | Kotlin DSL (`.gradle.kts`) | Gradle 官方主流 |
| AGP | 9.5.3 | 版本集中在 `gradle/libs.versions.toml` |
| Gradle | 9.9.2 | 本机 `D:/Program Files (x86)/dev/gradle-9.9.2` |
| Xposed API | libxposed 102.0.0 | `compileOnly`，运行时由 LSPosed 提供，不进 APK |
| Java | 17 | 公共层与业务层统一 |
| 编译缓存 | `D:/repository/g_repository` | 通过 `GRADLE_USER_HOME` 指定 |

## 项目结构

```
XposedModules/
├── settings.gradle.kts          # 声明所有模块
├── build.gradle.kts             # root：插件声明 + 全局路径 + java 模块公共配置
├── gradle/libs.versions.toml    # Version Catalog：所有版本集中管理
├── libs/                        # libxposed AAR + 解包的 classes.jar
│
├── xposed-compat/  [java-library]  ← 公共基础层
│   └── BaseModule.java              # XposedModule 基类：日志/包名分发/Hook 辅助
├── common/         [java-library]  ← 公共基础层
│   ├── Reflects.java                # 反射工具（字段/方法，不抛异常）
│   ├── Views.java                   # View 树扫描
│   └── Poller.java                  # 主线程轮询器（带生命周期与防抖）
├── ad-core/        [java-library]  ← 业务抽象层
│   ├── AdConfig.java                # 配置接口（App 差异全在这里）
│   └── AdSession.java               # 通用检测+跳过引擎
│
└── adskip-moviexia/ [application]  ← 业务模块（电影侠）
    ├── MovieXiaConfig.java          # 电影侠的广告特征配置
    ├── MovieXiaModule.java          # 入口：继承 BaseModule，接线框架
    ├── AndroidManifest.xml
    └── src/main/resources/META-INF/xposed/
        ├── java_init.list           # 入口类全名
        ├── module.prop              # API 版本声明
        └── scope.list               # 作用域包名
```

依赖关系（单向，公共层不反向依赖业务）：

```
adskip-moviexia → ad-core → common
       └────────→ xposed-compat
```

## 编译

```bash
export GRADLE_USER_HOME="D:/repository/g_repository"
"/d/Program Files (x86)/dev/gradle-9.9.2/bin/gradle" :adskip-moviexia:assembleDebug --no-daemon
```

产物：`adskip-moviexia/build/outputs/apk/debug/adskip-moviexia-debug.apk`

## 如何新增一个模块的业务（例如给 XX 视频去广告）

1. **settings.gradle.kts** 加一行 `include(":adskip-xxx")`
2. 建目录 `adskip-xxx/build.gradle.kts`，参照 `adskip-moviexia` 的配置（只改 namespace / applicationId）
3. 写 `XxxConfig.java` 实现 `AdConfig`，填目标包名、广告 View 类名、播放器 View 类名。若跳过策略不同，可覆写 `AdSession`
4. 写 `XxxModule.java` 继承 `BaseModule`，照 `MovieXiaModule` 接线
5. 放 `META-INF/xposed/{java_init.list, module.prop, scope.list}`，入口指向 `XxxModule`
6. 编译 `:adskip-xxx:assembleDebug`

公共层代码（反射、View 扫描、轮询、Hook 适配、日志）**零改动**。

## 迁移说明：从 API 82 到 libxposed 102

- 旧的 `IXposedHookLoadPackage` + `XC_MethodHook` + `xposed_init` 已全部废弃
- 新入口继承 `XposedModule`，用 `hook(method).intercept(chain -> {...})`
- `xposedminversion` 改为 102，声明改为 `META-INF/xposed/*`
- 旧版可工作 APK 与源码备份在 `_backup_20261205/`

## 备注

- `movie_base.apk` 与 `logcat_*.txt` 是原有分析资料，未改动
- 手机 adb 连接恢复后，可用日志标签 `AdSkipMovieXia` 观察模块运行情况
