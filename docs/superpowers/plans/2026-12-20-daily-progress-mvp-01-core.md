# 日拱一卒 MVP 实现计划（一）：核心记录闭环

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 交付一个能装到手机上日常使用的“日拱一卒”：新建和管理计划，每天打卡或记数值，补记和提前安排临时任务，看日、周、月统计。

**Architecture:** 单模块 Android 工程，按包分层。`ui`（Compose + ViewModel）只调用 `domain` 的用例；`domain` 是纯 Kotlin：模型、仓库接口、用例，以及排期和统计的纯函数；`data` 用 Room 实现仓库接口。统计不落盘，全部由“某一天生效的计划配置版本”和执行记录推导（PRD 5.2）。

**Tech Stack:** Kotlin 2.5.0、AGP 9.5.3（内置 Kotlin 支持，不应用 `kotlin-android` 插件）、Gradle 9.6.1、Jetpack Compose（BOM 2026.12.00，Material 3 1.5.0）、Navigation Compose 2.10.2（字符串路由）、ViewModel + StateFlow（Lifecycle 2.11.1）、Room 2.8.5（KSP 2.3.16）、kotlinx.coroutines 1.11.0。测试：JUnit 4.13.2、Robolectric 4.18.1、kotlinx-coroutines-test 1.11.0。

**Spec:** `docs/02-PRD.md`（第 2–5 节、第 10 节）、`docs/03-技术架构设计.md`（第 1–6 节、第 12–15 节）

## Global Constraints

- 应用 ID 和包名都是 `com.dailyprogress.app`。最低 Android 8.0（minSdk 26）。compileSdk 是 37，并设 `compileSdkMinor = 2`（按 android-37.2 编译）；targetSdk 是 37（AGP 9.5 支持的最高平台）。
- 日期一律按设备本地时区计算（PRD 10）。数据库里日期存 epoch day（Long），时间戳存 epoch 毫秒（Long）。
- 一周从周一开始，不可设置（PRD 5.2）。
- 界面语言是简体中文。文案取 PRD 的原文；PRD 没有规定的文案，用本计划给出的句子，不另写。
- 不显示连续打卡天数。文案不用“失败”“断签”“你又没做”这类说法（PRD 10）。未完成用中性色，不用红色。
- 依赖方向只有四条（架构文档第 2 节）：`ui` 只调用 `domain` 的用例和纯函数；`domain` 只依赖 Kotlin 标准库、`java.time`、`kotlinx.coroutines`；`data` 实现 `domain` 的仓库接口；`ui` 不 import `data`。
- 字数上限一律按码点计数（`String.charCount()`）：计划名称 50，临时任务标题 100，每次目标不超过 100000。
- 写操作遇到不合法的输入：仓库抛 `IllegalArgumentException`；用例返回失败的 `Result`，消息就是要显示给用户的提示。
- 构建环境：Gradle 发行版用腾讯镜像，并校验官方 SHA-256；Maven 仓库先用阿里云镜像，官方源放在后面作后备；Robolectric 的运行时包也走阿里云镜像。
- 每个任务结束前，`./gradlew :app:testDebugUnitTest` 全部通过，`./gradlew :app:assembleDebug` 成功。
- Gradle 命令都在工程根目录 `~/DailyProgress` 下执行。本机的 JDK 21 已经在 `JAVA_HOME` 里。
- 没有连接手机时，界面任务做到“编译通过 + Robolectric 界面测试通过”为止，并在完成说明里写明哪些真机验证没有做。第 17 个任务统一做真机验证。
- 提交：任务末尾的提交步骤，在用户同意使用 git 之后才执行。用户没有同意时跳过提交步骤，其余步骤照做。

## 约定

- 路径都相对于工程根目录。Kotlin 源码在 `app/src/main/java/com/dailyprogress/app/`，测试在 `app/src/test/java/com/dailyprogress/app/`，两者目录结构相同。下文用 `…/` 代替这两段前缀。
- 测试辅助代码放在 `…/testutil/`，由第一个用到它的任务创建，后面的任务只追加。
- 命令：
  - 全部单元测试：`./gradlew :app:testDebugUnitTest`
  - 一个测试类：`./gradlew :app:testDebugUnitTest --tests "<全限定类名>"`
  - 构建：`./gradlew :app:assembleDebug`
  - 安装：`~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`
- 新写的测试第一次运行时应当失败，原因是编译不过（找不到新类或新函数）。如果是别的原因，先弄清楚再继续。
- 每个页面拆成两处：`XxxViewModel.kt` 管状态和事件；`XxxScreen.kt` 里 `XxxScreen(viewModel, 导航回调…)` 负责收集状态、回到前台时刷新“今天”，把回调装进 `XxxActions` 交给 `XxxContent(state, actions: XxxActions)`。`XxxActions` 是全是回调的数据类，每项默认 `{}`；`XxxContent` 不依赖 ViewModel。界面测试只测 `XxxContent`（点开确认框、弹层的那几个直接测 `ConfirmDialog`、`ValueSheet`、`TaskDialog` 或 `ValueSheetContent`）。
- 回到前台刷新：每个页面的 `XxxScreen` 用 `LifecycleResumeEffect(Unit) { viewModel.refreshToday(); onPauseOrDispose { } }`；ViewModel 用注入的 `Clock` 算 `LocalDate.now(clock)`。
- 界面测试分两种，都在 Robolectric 下跑：
  - 只测 `XxxContent`：类上带 `@RunWith(RobolectricTestRunner::class)`、`@GraphicsMode(GraphicsMode.Mode.NATIVE)`、`@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")`；规则用 `createComposeRule()`，`setContent { DailyProgressTheme { XxxContent(state, XxxActions(…)) } }`。
  - 启动整个应用的页面级测试（`AppShellTest`）：同样三行注解，规则用 `createAndroidComposeRule<MainActivity>()`。
  - 两个规则都来自 `androidx.compose.ui.test.junit4`。Compose 1.13 起它们标了弃用、编译有警告，照用（v2 版本改成排队调度协程，测试写法要变，不换）。
  - `ModalBottomSheet`、`AlertDialog`、`DatePickerDialog`、`OutlinedTextField` 在 Robolectric 下都能正常查找、输入和点击（已在本机实测）。只测数据库的类只要 `@RunWith(RobolectricTestRunner::class)`。
- Robolectric 第一次跑测试时会从阿里云下载运行时包 `android-all-instrumented-17-robolectric-16653203-i7.jar`（约 237 MB），存到 `~/.m2/repository`，之后不再下载。镜像慢时第一次测试要等几分钟，不是卡死。
- ViewModel 测试：`@RunWith(RobolectricTestRunner::class)`，规则用 `testutil/MainDispatcherRule`（`StandardTestDispatcher`），测试体是 `runTest(main.dispatcher) { … }`；容器用 `testutil/TestEnv.kt` 的 `createTestContainer(clock)`（内存数据库、注入时钟、Room 的执行器在当前线程直接跑）。每次操作后先 `advanceUntilIdle()` 再断言。ViewModel 的状态用 `SharingStarted.Eagerly`。

## Review Focus

PRD 没有逐条写明、但使用中最容易出问题的五种情况。每一种在这里列一次，测试放到负责它的任务里。

1. **跨零点**：应用开着过了午夜，回到前台时“今天”应当是新的一天，今日页跟着换到新的一天，计划列表里过了截止日期的计划归到“已结束”（PRD 4.6）。→ 第 11 个任务 `TodayViewModelTest`、第 12 个任务 `ObservePlanListTest` 和 `PlanListViewModelTest`。
2. **暂停当天的记录**：早上记了数，下午暂停了计划。这一天的记录不计入任何统计，也不计入累计量（PRD 3.3“暂停当天不计入统计”）。→ 第 4 个任务 `DayStatsTest`、第 5 个任务 `PeriodStatsTest`。
3. **记录值的边界**：0、负数、超过 100000、数量超过两位小数、时长带小数，都要拒绝并给出具体提示，不能写进库（PRD 4.6）。→ 第 9 个任务 `ProgressRepositoryImplTest`、第 11 个任务 `ProgressValueTest`。
4. **同一天改两次计划**（暂停后又恢复，或编辑两次）：按后一次算，两条历史都保留。→ 第 3 个任务 `ScheduleRulesTest`、第 8 个任务 `PlanRepositoryImplTest`。
5. **阶段计划过了截止日期**：自动算作“已结束”，历史照常计入统计；重新继续时必须先改截止日期或去掉截止日期（PRD 3.3）。→ 第 2 个任务 `PlanStatusOnTest`、第 8 个任务 `PlanRepositoryImplTest`、第 13 个任务 `PlanEditorViewModelTest`。

## 里程碑与后续计划

整个 MVP 的实现计划按里程碑分三份，每份完成后都有一个能装到手机上的版本：

| 计划 | 内容 | 状态 |
|---|---|---|
| （一）核心记录闭环 | 工程骨架，计划、今日、统计 | 本文件 |
| （二）工作区与数据 | 记录、搜索、可能相关、回收站、设置、JSON 与 Markdown 的导出导入 | （一）真机验证后，对照实际代码编写 |
| （三）AI 辅助 | 服务商适配、对话、讨论与关联、整理与成果、复盘、教练、AI 制定计划 | （二）完成后编写 |

本计划里为后两份留的接口：

- 数据库一次建满九张表（第 7 个任务），后面两份计划只加 DAO 和仓库，不改表。
- 计划页右下角的“新建”在本计划里直接进入手动填写；第（三）份把它改成“自己填写 / AI 帮我制定”两个选项。
- 今日页底部的“今日复盘”“问教练”，统计周视图底部的“周复盘”，在第（三）份里加上。
- 底部“工作区”页和右上角的“设置”在本计划里是占位页，分别由第（二）份和第（三）份填上。
- 后两份计划要用的 `kotlinx.serialization`：`@Serializable` 类放在单独的纯 Kotlin 模块里（例如 `:model`），不放进 `:app`（原因见第 1 个任务）；导航继续用字符串路由。

## 文件结构

```
~/DailyProgress
├── settings.gradle.kts            仓库与镜像
├── build.gradle.kts               只声明插件版本
├── gradle.properties              JVM 内存、Kotlin 编译方式
├── gradle/libs.versions.toml      版本目录
├── gradle/wrapper/                Gradle wrapper，发行版指向腾讯镜像
├── local.properties               SDK 位置，不进版本库
├── docs/screenshots/              真机验证截图（第 17 个任务）
└── app/
    ├── build.gradle.kts           模块配置与依赖
    ├── schemas/                   Room 导出的表结构
    ├── src/main/AndroidManifest.xml, src/main/res/
    └── src/{main,test}/java/com/dailyprogress/app/
        ├── DailyProgressApp.kt              Application，创建 AppContainer
        ├── MainActivity.kt                   唯一的 Activity
        ├── di/AppContainer.kt               手写的依赖容器：仓库、用例、ViewModel 的创建
        ├── domain/model/                    Enums  PlanConfig  Plan  ProgressLog  Task  DateRange  Text
        ├── domain/stats/                    PlanValidation  ScheduleRules  StatsModels  StatsCalculator  ProgressValue  Periods  Formatting
        ├── domain/repository/               PlanRepository  ProgressRepository  TaskRepository
        ├── domain/usecase/today/            ObserveDay  RecordProgress  ManageTasks
        ├── domain/usecase/plan/             PlanUseCases  ObservePlanList  ObservePlanDetail
        ├── domain/usecase/stats/            ObserveStats
        ├── data/db/                         AppDatabase  Mappers  entity/*  dao/*
        ├── data/repository/                 PlanRepositoryImpl  ProgressRepositoryImpl  TaskRepositoryImpl
        └── ui/
            ├── theme/Theme.kt
            ├── navigation/Routes.kt  navigation/AppNavHost.kt
            ├── placeholder/PlaceholderScreen.kt
            ├── components/                  EmptyState  CircleCheck  ValueSheet  DatePickerField  ConfirmDialog  HistoryHeatmap  HeatmapCalendar  BarChart
            ├── today/                       TodayViewModel  TodayScreen  TaskDialog
            ├── plans/                       PlanListViewModel  PlanListScreen  PlanEditorViewModel  PlanEditorScreen  PlanDetailViewModel  PlanDetailScreen
            └── stats/                       StatsViewModel  StatsScreen
```

每个文件只管一件事：`domain/stats` 的每个文件是一组纯函数，对应 PRD 的一节规则；每个 `XxxViewModel` 只属于一个页面；`XxxContent` 只负责把状态画出来、把点击交回去。测试目录与源码目录同构；`app/src/test/java/com/dailyprogress/app/testutil/` 放测试辅助：`Fixtures`、`MutableClock`、`DbSeeds`、`MainDispatcherRule`、`TestEnv`。

---

### Task 1: 工程骨架与首次构建

空工程，能构建出一个只有一行占位文字的 APK，并且单元测试链路（JVM、Robolectric、Robolectric 下的 Compose 界面测试）跑通。这一套构建配置已在 2026-12-20 于本机用一次性工程完整验证过，照录即可，不要改动版本号。

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `gradle/wrapper/gradle-wrapper.properties`（连同生成出来的 `gradlew`、`gradlew.bat`、`gradle/wrapper/gradle-wrapper.jar`）
- Create: `.gitignore`、`local.properties`（后者不进版本库）
- Create: `app/build.gradle.kts`、`app/proguard-rules.pro`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/strings.xml`、`app/src/main/res/values/themes.xml`、`app/src/main/res/values-night/themes.xml`
- Create: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`、`app/src/main/res/drawable/ic_launcher_foreground.xml`、`app/src/main/res/values/colors.xml`
- Create: `app/src/test/resources/robolectric.properties`
- Create: `app/src/main/java/com/dailyprogress/app/MainActivity.kt`（本任务只有占位文字，第 10 个任务改成导航外壳）
- Test: `app/src/test/java/com/dailyprogress/app/MainActivityTest.kt`（第 10 个任务用 `AppShellTest` 替换）

**Interfaces:**
- Consumes: 无。
- Produces（后面的任务依赖这些事实）:
  - Kotlin 源码目录 `app/src/main/java/com/dailyprogress/app/`，测试目录 `app/src/test/java/com/dailyprogress/app/`。
  - 版本目录 `libs` 里的别名，见下面的 TOML。后面的任务引用时用这些名字。
  - `./gradlew` 可用；Gradle 9.6.1 的发行版已经在本机缓存里。

- [ ] **Step 1: 生成 Gradle wrapper**

发行版从腾讯镜像下载，用官方 SHA-256 校验。下载和解压放在临时目录里，做完就删。

```bash
mkdir -p /tmp/dp-gradle/wrap && cd /tmp/dp-gradle/wrap
curl -fL --retry 3 -o gradle-9.6.1-bin.zip https://mirrors.cloud.tencent.com/gradle/gradle-9.6.1-bin.zip
echo "9c0f7faeeb306cb14e4279a3e084ca6b596894089a0638e68a07c945a32c9e14  gradle-9.6.1-bin.zip" | sha256sum -c -
unzip -q gradle-9.6.1-bin.zip
: > settings.gradle.kts
gradle-9.6.1/bin/gradle wrapper --gradle-version 9.6.1 --no-daemon -q
```

`gradle wrapper` 前必须先放一个空的 `settings.gradle.kts`，Gradle 9 在没有 settings 文件的目录里拒绝执行。

Expected: `sha256sum` 输出 `成功`；目录里出现 `gradlew`、`gradlew.bat`、`gradle/wrapper/gradle-wrapper.jar`、`gradle/wrapper/gradle-wrapper.properties`。

- [ ] **Step 2: 把 wrapper 放进工程，指向镜像并加上校验值**

```bash
cd ~/DailyProgress
cp /tmp/dp-gradle/wrap/gradlew /tmp/dp-gradle/wrap/gradlew.bat .
mkdir -p gradle/wrapper
cp /tmp/dp-gradle/wrap/gradle/wrapper/gradle-wrapper.jar gradle/wrapper/
sed 's|^distributionUrl=.*|distributionUrl=https\\://mirrors.cloud.tencent.com/gradle/gradle-9.6.1-bin.zip|' \
  /tmp/dp-gradle/wrap/gradle/wrapper/gradle-wrapper.properties > gradle/wrapper/gradle-wrapper.properties
echo "distributionSha256Sum=9c0f7faeeb306cb14e4279a3e084ca6b596894089a0638e68a07c945a32c9e14" >> gradle/wrapper/gradle-wrapper.properties
rm -rf /tmp/dp-gradle
```

- [ ] **Step 3: Write the build files**

`settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}
rootProject.name = "DailyProgress"
include(":app")
```

`build.gradle.kts`（只声明插件版本，不在模块里应用 `org.jetbrains.kotlin.android`——AGP 9 自带 Kotlin 支持）:

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
```

`gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx3g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8
org.gradle.parallel=true
org.gradle.caching=true
android.useAndroidX=true
android.nonTransitiveRClass=true
kotlin.code.style=official
kotlin.compiler.execution.strategy=in-process
ksp.classloader.cache.processors=false
```

`MaxMetaspaceSize` 不能小于 1g，`ksp.classloader.cache.processors` 要关掉：验证时空着跑了几十次构建后，KSP 报了 `OutOfMemoryError: Metaspace`。Kotlin 编译放在构建进程内进行（`in-process`），是为了少占一个进程的内存，本机只有 7.6 GB。

`gradle/libs.versions.toml`:

```toml
[versions]
agp = "9.5.3"
kotlin = "2.5.0"
ksp = "2.3.16"
composeBom = "2026.12.00"
coreKtx = "1.20.0"
lifecycle = "2.11.1"
activityCompose = "1.13.1"
navigation = "2.10.2"
room = "2.8.5"
coroutines = "1.11.0"
junit = "4.13.2"
robolectric = "4.18.1"
androidxTest = "1.7.0"
androidxTestExtJunit = "1.3.0"

[libraries]
androidx-core-ktx = { module = "androidx.core:core-ktx", version.ref = "coreKtx" }
androidx-lifecycle-runtime-ktx = { module = "androidx.lifecycle:lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-lifecycle-runtime-compose = { module = "androidx.lifecycle:lifecycle-runtime-compose", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { module = "androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { module = "androidx.compose:compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { module = "androidx.compose.ui:ui" }
androidx-compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }
androidx-compose-ui-tooling-preview = { module = "androidx.compose.ui:ui-tooling-preview" }
androidx-compose-ui-test-junit4 = { module = "androidx.compose.ui:ui-test-junit4" }
androidx-compose-ui-test-manifest = { module = "androidx.compose.ui:ui-test-manifest" }
androidx-compose-material3 = { module = "androidx.compose.material3:material3" }
androidx-compose-material-icons-core = { module = "androidx.compose.material:material-icons-core" }
androidx-navigation-compose = { module = "androidx.navigation:navigation-compose", version.ref = "navigation" }
androidx-room-runtime = { module = "androidx.room:room-runtime", version.ref = "room" }
androidx-room-ktx = { module = "androidx.room:room-ktx", version.ref = "room" }
androidx-room-compiler = { module = "androidx.room:room-compiler", version.ref = "room" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
junit = { module = "junit:junit", version.ref = "junit" }
kotlin-test = { module = "org.jetbrains.kotlin:kotlin-test", version.ref = "kotlin" }
robolectric = { module = "org.robolectric:robolectric", version.ref = "robolectric" }
androidx-test-core = { module = "androidx.test:core", version.ref = "androidxTest" }
androidx-test-runner = { module = "androidx.test:runner", version.ref = "androidxTest" }
androidx-test-junit = { module = "androidx.test.ext:junit", version.ref = "androidxTestExtJunit" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

`app/build.gradle.kts`:

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.dailyprogress.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.dailyprogress.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.runner)
    testImplementation(libs.androidx.test.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
```

- `compileSdkMinor = 2` 不能省：Compose 1.13.1 要求按 37.1 或更高的平台编译，而 `compileSdk = 37` 默认会解析到 37.0，构建会失败。
- **不要给这个模块加 `org.jetbrains.kotlin.plugin.serialization`**。实测 KSP 2.3.16 和 Room 2.8.5 在“同一个模块里既有 Room 数据库又有 `@Serializable` 类”时稳定报 `[MissingType]`。后面需要序列化时，另开一个纯 Kotlin 模块放 `@Serializable` 类。

`app/proguard-rules.pro`: 空文件，只留一行注释 `# 发行版混淆规则，按需添加`。

`.gitignore`:

```gitignore
.gradle/
.kotlin/
build/
local.properties
*.iml
.idea/
```

`local.properties`: 一行 `sdk.dir=/home/lxk/Android/Sdk`。

`app/src/test/resources/robolectric.properties`（Robolectric 的运行时包从阿里云镜像取，直连 Maven Central 太慢）:

```properties
robolectric.dependency.repo.url=https://maven.aliyun.com/repository/public
```

- [ ] **Step 4: Write the failing test**

```kotlin
// app/src/test/java/com/dailyprogress/app/MainActivityTest.kt
package com.dailyprogress.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `the app opens and shows its name`() {
        compose.onNodeWithText("日拱一卒").assertIsDisplayed()
    }
}
```

- [ ] **Step 5: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest`
Expected: FAILED，编译错误 `Unresolved reference: MainActivity`。第一次运行会下载依赖，可能要十几分钟。

- [ ] **Step 6: Implement the manifest, resources, and the placeholder activity**

`app/src/main/AndroidManifest.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.DailyProgress"
        android:usesCleartextTraffic="false">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

资源:

```xml
<!-- app/src/main/res/values/strings.xml -->
<resources>
    <string name="app_name">日拱一卒</string>
</resources>
```

```xml
<!-- app/src/main/res/values/themes.xml -->
<resources>
    <style name="Theme.DailyProgress" parent="android:Theme.Material.Light.NoActionBar" />
</resources>
```

```xml
<!-- app/src/main/res/values-night/themes.xml -->
<resources>
    <style name="Theme.DailyProgress" parent="android:Theme.Material.NoActionBar" />
</resources>
```

```xml
<!-- app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
```

```xml
<!-- app/src/main/res/values/colors.xml -->
<resources>
    <color name="ic_launcher_background">#2E6B5A</color>
</resources>
```

```xml
<!-- app/src/main/res/drawable/ic_launcher_foreground.xml：三级递进的台阶 -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFF" android:pathData="M30,70 h12 v-12 h-12 z" />
    <path android:fillColor="#FFFFFF" android:pathData="M48,70 h12 v-24 h-12 z" />
    <path android:fillColor="#FFFFFF" android:pathData="M66,70 h12 v-36 h-12 z" />
</vector>
```

```kotlin
// app/src/main/java/com/dailyprogress/app/MainActivity.kt
package com.dailyprogress.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Text("日拱一卒") }
    }
}
```

- [ ] **Step 7: Run the test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS（`MainActivityTest` 1 个用例）。这一步是 Robolectric 第一次运行：它会从阿里云下载运行时包 `android-all-instrumented-17-robolectric-16653203-i7.jar`（约 237 MB），存到 `~/.m2/repository`，之后不再下载。镜像慢时这一步要等几分钟到十几分钟，不是卡死。

- [ ] **Step 8: Build the APK**

Run: `./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`，生成 `app/build/outputs/apk/debug/app-debug.apk`。

- [ ] **Step 9: Commit**

第一次提交前先建仓库：`git init -b main`。

```bash
git add -A
git commit -m "chore: 工程骨架与构建配置"
```

---

### Task 2: 领域模型与计划校验

**Files:**
- Create: `…/main/…/domain/model/Enums.kt`
- Create: `…/main/…/domain/model/PlanConfig.kt`
- Create: `…/main/…/domain/model/Plan.kt`
- Create: `…/main/…/domain/model/ProgressLog.kt`
- Create: `…/main/…/domain/model/Task.kt`
- Create: `…/main/…/domain/model/Text.kt`
- Create: `…/main/…/domain/stats/PlanValidation.kt`
- Test: `…/test/…/domain/stats/PlanValidationTest.kt`
- Test: `…/test/…/domain/model/WeekDayBitsTest.kt`
- Test: `…/test/…/domain/model/PlanStatusOnTest.kt`
- Test: `…/test/…/testutil/Fixtures.kt`

**Interfaces:**
- Consumes: 无。
- Produces（后面的任务全靠这些名字）:

```kotlin
package com.dailyprogress.app.domain.model

enum class ScheduleType { DAILY, WEEKLY_DAYS, WEEKLY_TIMES }
enum class ValueType { NONE, COUNT, DURATION }        // 仅打卡、数量、时长
enum class PlanStatus { ACTIVE, PAUSED, ENDED }

// 计划编辑页和 AI 计划建议共用的输入
data class PlanInput(
    val title: String,
    val scheduleType: ScheduleType,
    val weekDays: Set<DayOfWeek> = emptySet(),
    val timesPerWeek: Int? = null,
    val valueType: ValueType,
    val unit: String? = null,
    val targetValue: Double? = null,
    val endDate: LocalDate? = null,
    val totalTarget: Double? = null,
) {
    fun normalized(): PlanInput
}

data class PlanConfig(
    val scheduleType: ScheduleType,
    val weekDays: Set<DayOfWeek>,
    val timesPerWeek: Int?,
    val valueType: ValueType,
    val unit: String?,
    val targetValue: Double?,
    val endDate: LocalDate?,
    val totalTarget: Double?,
    val status: PlanStatus,
) {
    companion object { fun of(input: PlanInput, status: PlanStatus): PlanConfig }
}

object WeekDayBits {                                    // 周一 = 1，周二 = 2 … 周日 = 64
    fun encode(days: Set<DayOfWeek>): Int
    fun decode(bits: Int): Set<DayOfWeek>
}

data class Plan(val id: Long, val title: String, val startDate: LocalDate, val config: PlanConfig, val createdAt: Instant, val updatedAt: Instant)
fun Plan.statusOn(today: LocalDate): PlanStatus         // 进行中但已过截止日期 → ENDED，其余原样
data class PlanRevision(val id: Long, val planId: Long, val effectiveFrom: LocalDate, val config: PlanConfig)
data class PlanHistory(val plan: Plan, val revisions: List<PlanRevision>, val logs: Map<LocalDate, ProgressLog>)
data class ProgressLog(val planId: Long, val date: LocalDate, val value: Double?, val updatedAt: Instant)
data class Task(val id: Long, val title: String, val date: LocalDate, val doneAt: Instant?, val createdAt: Instant, val position: Int)
fun String.charCount(): Int                             // 按码点计数

package com.dailyprogress.app.domain.stats

enum class PlanField { TITLE, SCHEDULE, UNIT, TARGET, END_DATE, TOTAL_TARGET }
data class PlanValidationError(val field: PlanField, val message: String)
object PlanValidation { fun validate(input: PlanInput, today: LocalDate): List<PlanValidationError> }
```

- `normalized()` 的规则：`title` 去掉首尾空白；`weekDays` 只在 `WEEKLY_DAYS` 时保留，其余是空集；`timesPerWeek` 只在 `WEEKLY_TIMES` 时保留，其余是 null；`unit` 去掉首尾空白，记录方式不是 `COUNT` 或者去掉空白后为空，就是 null；记录方式是 `NONE` 时 `targetValue` 和 `totalTarget` 都是 null。
- `PlanConfig.of(input, status)` 先用 `input.normalized()`，再按字段组装配置；`status` 用传入的值。
- `validate` 校验的是 `input.normalized()`，返回所有字段的错误。每个字段按下表从上到下取第一条命中的规则，返回顺序和 `PlanField` 的声明顺序一致。提示语是固定的文案。

| 字段 | 条件 | 提示 |
|---|---|---|
| TITLE | 名称为空 | 名称不能为空 |
| TITLE | 超过 50 字 | 名称最多 50 字 |
| SCHEDULE | 每周固定星期，一天都没选 | 至少选择一天 |
| SCHEDULE | 每周 N 次，N 不在 1–6（包括没填） | 每周次数在 1 到 6 之间，想填 7 请改用“每日” |
| UNIT | 数量类，单位超过 5 个字 | 单位最多 5 个字 |
| TARGET | 不大于 0 | 每次目标要大于 0 |
| TARGET | 超过 100000 | 每次目标不能超过 100000 |
| TARGET | 数量类，超过两位小数 | 最多两位小数 |
| TARGET | 时长类，不是整数 | 时长请填整数分钟 |
| END_DATE | 早于当天 | 截止日期不能早于今天 |
| TOTAL_TARGET | 没有截止日期，或记录方式是仅打卡 | 阶段总量需要先填截止日期，并且记录方式是数量或时长 |
| TOTAL_TARGET | 不大于 0 | 阶段总量要大于 0 |
| TOTAL_TARGET | 时长类，不是整数 | 时长请填整数分钟 |

- [ ] **Step 1: Write the failing tests**

```kotlin
// …/test/…/testutil/Fixtures.kt
package com.dailyprogress.app.testutil

import com.dailyprogress.app.domain.model.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

object Fixtures {
    val t0: Instant = Instant.parse("2026-12-01T08:00:00Z")
    fun d(iso: String): LocalDate = LocalDate.parse(iso)

    fun config(
        scheduleType: ScheduleType = ScheduleType.DAILY,
        weekDays: Set<DayOfWeek> = emptySet(),
        timesPerWeek: Int? = null,
        valueType: ValueType = ValueType.NONE,
        unit: String? = null,
        targetValue: Double? = null,
        endDate: LocalDate? = null,
        totalTarget: Double? = null,
        status: PlanStatus = PlanStatus.ACTIVE,
    ) = PlanConfig(scheduleType, weekDays, timesPerWeek, valueType, unit, targetValue, endDate, totalTarget, status)
}
```

```kotlin
// …/test/…/domain/stats/PlanValidationTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PlanValidationTest {
    private val today = LocalDate.of(2026, 12, 19)

    private fun input(
        title: String = "背单词",
        scheduleType: ScheduleType = ScheduleType.DAILY,
        weekDays: Set<DayOfWeek> = emptySet(),
        timesPerWeek: Int? = null,
        valueType: ValueType = ValueType.COUNT,
        unit: String? = "个",
        targetValue: Double? = 50.0,
        endDate: LocalDate? = null,
        totalTarget: Double? = null,
    ) = PlanInput(title, scheduleType, weekDays, timesPerWeek, valueType, unit, targetValue, endDate, totalTarget)

    private fun fields(input: PlanInput) = PlanValidation.validate(input, today).map { it.field }
    private val none get() = emptyList<PlanField>()

    @Test fun `a valid input has no errors`() = assertEquals(none, fields(input()))

    @Test fun `the title is 1 to 50 characters`() {
        assertEquals(listOf(PlanField.TITLE), fields(input(title = "  ")))
        assertEquals(listOf(PlanField.TITLE), fields(input(title = "字".repeat(51))))
        assertEquals(none, fields(input(title = "字".repeat(50))))
    }

    @Test fun `weekly days needs at least one day`() {
        assertEquals(listOf(PlanField.SCHEDULE), fields(input(scheduleType = ScheduleType.WEEKLY_DAYS)))
        assertEquals(none, fields(input(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY))))
    }

    @Test fun `weekly times must be between 1 and 6`() {
        for (n in listOf(0, 7, -1)) assertEquals("N=$n", listOf(PlanField.SCHEDULE), fields(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = n)))
        assertEquals(listOf(PlanField.SCHEDULE), fields(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = null)))
        for (n in 1..6) assertEquals("N=$n", none, fields(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = n)))
    }

    @Test fun `the unit of a count plan is at most 5 characters, and blank means none`() {
        assertEquals(listOf(PlanField.UNIT), fields(input(unit = "一二三四五六")))
        assertEquals(none, fields(input(unit = "一二三四五")))
        assertEquals(none, fields(input(unit = "   ")))
    }

    @Test fun `the target must be positive, at most 100000, and well formed`() {
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = 0.0)))
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = -1.0)))
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = 100000.01)))
        assertEquals(listOf(PlanField.TARGET), fields(input(targetValue = 1.234)))
        assertEquals(listOf(PlanField.TARGET), fields(input(valueType = ValueType.DURATION, unit = null, targetValue = 30.5)))
        assertEquals(none, fields(input(valueType = ValueType.DURATION, unit = null, targetValue = 30.0)))
        assertEquals(none, fields(input(targetValue = null)))
    }

    @Test fun `the end date cannot be before today`() {
        assertEquals(listOf(PlanField.END_DATE), fields(input(endDate = d("2026-12-18"))))
        assertEquals(none, fields(input(endDate = today)))
    }

    @Test fun `the total target needs an end date and a value type`() {
        assertEquals(listOf(PlanField.TOTAL_TARGET), fields(input(totalTarget = 3600.0)))
        assertEquals(listOf(PlanField.TOTAL_TARGET), fields(input(valueType = ValueType.NONE, unit = null, targetValue = null, endDate = d("2027-01-18"), totalTarget = 3600.0)))
        assertEquals(listOf(PlanField.TOTAL_TARGET), fields(input(endDate = d("2027-01-18"), totalTarget = 0.0)))
        assertEquals(none, fields(input(endDate = d("2027-01-18"), totalTarget = 3600.0)))
    }

    @Test fun `the messages are the fixed wording`() {
        val input = input(title = " ", scheduleType = ScheduleType.WEEKLY_DAYS, unit = "一二三四五六", targetValue = 0.0, endDate = d("2026-12-18"), totalTarget = 0.0)
        assertEquals(
            listOf(
                PlanField.TITLE to "名称不能为空",
                PlanField.SCHEDULE to "至少选择一天",
                PlanField.UNIT to "单位最多 5 个字",
                PlanField.TARGET to "每次目标要大于 0",
                PlanField.END_DATE to "截止日期不能早于今天",
                PlanField.TOTAL_TARGET to "阶段总量要大于 0",
            ),
            PlanValidation.validate(input, today).map { it.field to it.message },
        )
        assertEquals("每周次数在 1 到 6 之间，想填 7 请改用“每日”", PlanValidation.validate(input(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 7), today).single().message)
        assertEquals("阶段总量需要先填截止日期，并且记录方式是数量或时长", PlanValidation.validate(input(totalTarget = 3600.0), today).single().message)
        assertEquals("阶段总量要大于 0", PlanValidation.validate(input(endDate = d("2027-01-18"), totalTarget = 0.0), today).single().message)
    }

    @Test fun `normalization drops fields that do not belong to the schedule or the value type`() {
        val n = input(title = "  背单词  ", weekDays = setOf(DayOfWeek.MONDAY), valueType = ValueType.DURATION, unit = "个", endDate = d("2027-01-18"), totalTarget = 10.0).normalized()
        assertEquals("背单词", n.title)
        assertEquals(emptySet<DayOfWeek>(), n.weekDays)      // 排期是每日，星期被清掉
        assertEquals(null, n.unit)                          // 时长的单位固定是分钟，不存单位
        assertEquals(null, n.timesPerWeek)
        assertEquals(10.0, n.totalTarget!!, 0.0)
    }

    @Test fun `config of uses the normalized input and the given status`() {
        assertEquals(emptySet<DayOfWeek>(), PlanConfig.of(input(weekDays = setOf(DayOfWeek.MONDAY)), PlanStatus.ACTIVE).weekDays)
        assertEquals(PlanStatus.PAUSED, PlanConfig.of(input(), PlanStatus.PAUSED).status)
    }
}
```

```kotlin
// …/test/…/domain/model/WeekDayBitsTest.kt
package com.dailyprogress.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class WeekDayBitsTest {
    @Test fun `monday is 1 and sunday is 64`() {
        assertEquals(1, WeekDayBits.encode(setOf(DayOfWeek.MONDAY)))
        assertEquals(64, WeekDayBits.encode(setOf(DayOfWeek.SUNDAY)))
    }

    @Test fun `encode and decode round trip`() {
        val all = DayOfWeek.entries.toSet()
        assertEquals(127, WeekDayBits.encode(all))
        assertEquals(all, WeekDayBits.decode(127))
        assertEquals(emptySet<DayOfWeek>(), WeekDayBits.decode(0))
    }
}
```

```kotlin
// …/test/…/domain/model/PlanStatusOnTest.kt
package com.dailyprogress.app.domain.model

import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.t0
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PlanStatusOnTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun plan(status: PlanStatus, endDate: LocalDate?) =
        Plan(1, "计划", d("2026-12-01"), config(status = status, endDate = endDate), t0, t0)

    @Test fun `an active plan past its end date counts as ended`() = assertEquals(PlanStatus.ENDED, plan(PlanStatus.ACTIVE, d("2026-12-18")).statusOn(today))

    @Test fun `the end date itself is still active`() = assertEquals(PlanStatus.ACTIVE, plan(PlanStatus.ACTIVE, today).statusOn(today))

    @Test fun `other statuses are unchanged`() {
        assertEquals(PlanStatus.PAUSED, plan(PlanStatus.PAUSED, d("2026-12-18")).statusOn(today))
        assertEquals(PlanStatus.ENDED, plan(PlanStatus.ENDED, null).statusOn(today))
        assertEquals(PlanStatus.ACTIVE, plan(PlanStatus.ACTIVE, null).statusOn(today))
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.*"`
Expected: FAILED，编译错误 `Unresolved reference: PlanValidation`（或 `WeekDayBits`、`statusOn`）。

- [ ] **Step 3: Implement the model types and `PlanValidation`**

按 Interfaces 里的签名创建类型。`WeekDayBits.encode`：周一左移 0 位，周日左移 6 位，按位或。`charCount()` 是 `codePointCount(0, length)`。`validate` 按上面的表逐条判断；判断“超过两位小数”用 `abs(value * 100 - round(value * 100)) > 1e-6`。

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.*"`
Expected: PASS（三个测试类）。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app/domain app/src/test/java/com/dailyprogress/app
git commit -m "feat(domain): 计划模型、星期位掩码与计划校验"
```

### Task 3: 排期规则

PRD 3.3 和 5.2 的口径：某一天是否进行中、是否应做，以及每周 N 次在一段时间里的应做数。

**Files:**
- Create: `…/main/…/domain/stats/ScheduleRules.kt`
- Modify: `…/test/…/testutil/Fixtures.kt`（追加 `history`、`logs`）
- Test: `…/test/…/domain/stats/ScheduleRulesTest.kt`

**Interfaces:**
- Consumes: `PlanHistory`、`PlanRevision`、`PlanConfig`（Task 2）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

object ScheduleRules {
    fun effective(history: PlanHistory, date: LocalDate): PlanRevision?     // 生效日不晚于 date 的最后一条；同一天多条取 id 最大的
    fun isActive(history: PlanHistory, date: LocalDate): Boolean            // 有生效版本，状态 ACTIVE，不早于开始日期，不晚于截止日期
    fun dueOn(config: PlanConfig, date: LocalDate): Boolean                 // DAILY 恒为 true；WEEKLY_DAYS 看星期；WEEKLY_TIMES 恒为 false
    fun activeDays(history: PlanHistory, from: LocalDate, to: LocalDate): Int
    fun weeklyTimesQuota(history: PlanHistory, from: LocalDate, to: LocalDate): Int
}
```

- `weeklyTimesQuota`：把 `[from, to]` 按“哪一条版本生效”切成连续的段，每段算 `floor(N × 这段里进行中的天数 ÷ 7)`，再相加（架构文档第 5 节）。

- [ ] **Step 1: Write the failing test**

先在 `Fixtures` 里追加三个函数（2026-12-19 是周六）:

```kotlin
    /** 每一对是“生效日 到 当天的配置”。版本 id 从 1 开始递增。计划的当前配置取最后一条版本。 */
    fun history(
        vararg revisions: Pair<LocalDate, PlanConfig>,
        planId: Long = 1,
        title: String = "计划",
        startDate: LocalDate = d("2026-12-01"),
        logs: Map<LocalDate, ProgressLog> = emptyMap(),
    ): PlanHistory {
        val list = revisions.mapIndexed { i, (from, config) -> PlanRevision(id = i + 1L, planId = planId, effectiveFrom = from, config = config) }
        val plan = Plan(planId, title, startDate, revisions.last().second, t0, t0)
        return PlanHistory(plan, list, logs)
    }

    fun logs(planId: Long = 1, vararg entries: Pair<LocalDate, Double?>): Map<LocalDate, ProgressLog> =
        entries.associate { (date, value) -> date to ProgressLog(planId, date, value, t0) }
```

```kotlin
// …/test/…/domain/stats/ScheduleRulesTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek

class ScheduleRulesTest {
    private val active = config()
    private val paused = config(status = PlanStatus.PAUSED)
    private val three = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)

    @Test fun `the creation day is active and the day before is not`() {
        val h = history(d("2026-12-01") to active, startDate = d("2026-12-01"))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-01")))
        assertFalse(ScheduleRules.isActive(h, d("2026-11-30")))
    }

    @Test fun `the pause day is excluded and the resume day is included`() {
        val h = history(d("2026-12-01") to active, d("2026-12-10") to paused, d("2026-12-12") to active)
        assertTrue(ScheduleRules.isActive(h, d("2026-12-09")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-10")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-11")))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-12")))
    }

    @Test fun `the end day is excluded and the day before is included`() {
        val h = history(d("2026-12-01") to active, d("2026-12-20") to config(status = PlanStatus.ENDED))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-19")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-20")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-21")))
    }

    @Test fun `the end date is the last active day`() {
        val h = history(d("2026-12-01") to config(endDate = d("2026-12-15")))
        assertTrue(ScheduleRules.isActive(h, d("2026-12-15")))
        assertFalse(ScheduleRules.isActive(h, d("2026-12-16")))
    }

    @Test fun `two revisions on one day take the later one`() {
        val h = history(d("2026-12-01") to active, d("2026-12-10") to paused, d("2026-12-10") to active)
        assertEquals(3L, ScheduleRules.effective(h, d("2026-12-10"))?.id)
        assertTrue(ScheduleRules.isActive(h, d("2026-12-10")))
        assertEquals(1L, ScheduleRules.effective(h, d("2026-12-09"))?.id)
    }

    @Test fun `dueOn follows the schedule`() {
        val monWedFri = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertTrue(ScheduleRules.dueOn(monWedFri, d("2026-12-21")))       // 周一
        assertFalse(ScheduleRules.dueOn(monWedFri, d("2026-12-22")))      // 周二
        assertTrue(ScheduleRules.dueOn(active, d("2026-12-19")))
        assertFalse(ScheduleRules.dueOn(three, d("2026-12-21")))
    }

    @Test fun `the weekly quota of a whole week equals N`() {
        val h = history(d("2026-12-01") to three)
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))
    }

    @Test fun `the weekly quota is prorated by active days and rounded down`() {
        val h = history(d("2026-12-01") to three)
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-16")))   // 7 天：3×7÷7
        assertEquals(1, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-13")))   // 4 天：3×4÷7 = 1.71
        assertEquals(1, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-12")))   // 3 天：9÷7 = 1.28
        assertEquals(0, ScheduleRules.weeklyTimesQuota(h, d("2026-12-10"), d("2026-12-11")))   // 2 天：6÷7
    }

    @Test fun `the weekly quota is split when N changes in the middle of a period`() {
        val five = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 5)
        val h = history(d("2026-12-01") to three, d("2026-12-15") to five)
        assertEquals(4, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 3×1÷7 = 0，加 5×6÷7 = 4.28
    }

    @Test fun `the weekly quota skips paused days`() {
        val h = history(d("2026-12-01") to three, d("2026-12-16") to three.copy(status = PlanStatus.PAUSED))
        assertEquals(0, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 只有 14、15 两天进行中：6÷7
        assertEquals(3, ScheduleRules.weeklyTimesQuota(h, d("2026-12-07"), d("2026-12-13")))
    }

    @Test fun `the weekly quota counts from the creation day`() {
        val h = history(d("2026-12-17") to three, startDate = d("2026-12-17"))
        assertEquals(1, ScheduleRules.weeklyTimesQuota(h, d("2026-12-14"), d("2026-12-20")))   // 17、18、19 三天：9÷7
        assertEquals(2, ScheduleRules.activeDays(h, d("2026-12-14"), d("2026-12-18")))
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.ScheduleRulesTest"`
Expected: FAILED，编译错误 `Unresolved reference: ScheduleRules`。

- [ ] **Step 3: Implement `ScheduleRules`**

`effective`：在按 `(effectiveFrom, id)` 排好序的版本里，取 `effectiveFrom <= date` 的最后一条。`isActive` 就是架构文档第 5 节的伪代码。`weeklyTimesQuota` 遍历 `[from, to]` 里的每一天，用 `effective(history, day)?.id` 分段。

- [ ] **Step 4: Run it to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.ScheduleRulesTest"`
Expected: PASS（11 个用例）。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app/domain/stats app/src/test/java/com/dailyprogress/app
git commit -m "feat(domain): 排期规则与每周 N 次的折算"
```

---

### Task 4: 日统计

某一天的条目和状态、本周目标、当天的累计量。用在今日页和统计的日视图。对应 PRD 4.2、4.3 和 5.2 的“完成”“汇总”。

**Files:**
- Create: `…/main/…/domain/stats/StatsModels.kt`
- Create: `…/main/…/domain/stats/StatsCalculator.kt`（本任务写 `itemState` 和 `dayStats`）
- Modify: `…/test/…/testutil/Fixtures.kt`（追加 `task`）
- Test: `…/test/…/domain/stats/DayStatsTest.kt`

**Interfaces:**
- Consumes: `ScheduleRules`（Task 3）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

enum class ItemKind { PLAN, TASK }
enum class ItemState { DONE, PARTIAL, MISSED }                 // MISSED 就是 PRD 的“未完成”：这一天没有记录
enum class HistoryCellState { DONE, PARTIAL, MISSED, EXCLUDED }
enum class TrendUnit { WEEK, MONTH }

data class DayItem(val kind: ItemKind, val refId: Long, val title: String, val valueType: ValueType, val unit: String?, val targetValue: Double?, val value: Double?, val state: ItemState?)
data class WeeklyGoal(val planId: Long, val title: String, val valueType: ValueType, val unit: String?, val targetValue: Double?, val quota: Int, val doneThisWeek: Int, val todayValue: Double?, val todayRecorded: Boolean)
data class UnitTotal(val unit: String, val value: Double)       // unit 是显示用的单位：“个”“分钟”“次”
data class DayStats(val date: LocalDate, val due: Int, val done: Int, val items: List<DayItem>, val weeklyGoals: List<WeeklyGoal>, val totals: List<UnitTotal>)

fun ValueType.displayUnit(unit: String?): String                // DURATION → “分钟”；COUNT → unit ?: “次”

object StatsCalculator {
    fun itemState(valueType: ValueType, target: Double?, log: ProgressLog?): ItemState?     // 没有记录返回 null
    fun dayStats(date: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>): DayStats
}
```

- `itemState`：没有记录返回 null。仅打卡是 DONE。没有目标：记录值大于 0 是 DONE，否则 MISSED。有目标：记录值不小于目标是 DONE；大于 0 但不到目标是 PARTIAL。
- `dayStats` 的 `items`：先排“这一天进行中并且应做”的计划，再排这一天的临时任务。计划按 `plan.id` 升序（创建顺序），任务按 `(position, id)` 升序。`date` 晚于 `today` 时，每个条目的 `state` 是 null（未来只读）。
- `due` 和 `done` 只数 `items`。每周 N 次的计划不进当日清单（PRD 5.2）。
- `weeklyGoals`：这一天进行中、排期是每周 N 次的计划。`quota` 是计划里的每周次数 N（不折算，每周折算只用在统计口径里）；`doneThisWeek` 是这一周里进行中的日子上的记录条数，不设上限；`todayValue` 是 `date` 这一天的记录值（仅打卡的记录、没有记录都是 null）；`todayRecorded` 是 `date` 这一天有没有记录。
- `totals`：这一天进行中的计划在 `date` 的记录值，按 `displayUnit` 求和，按首次出现的顺序排列。落在不进行中的日子上的记录不算。

- [ ] **Step 1: Write the failing test**

先在 `Fixtures` 里追加:

```kotlin
    fun task(id: Long, title: String, date: LocalDate, done: Boolean = false, position: Int = 0) =
        Task(id, title, date, if (done) t0 else null, t0, position)
```

```kotlin
// …/test/…/domain/stats/DayStatsTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DayStatsTest {
    private val today = d("2026-12-19")        // 周六
    private val started = d("2026-12-01") to config()
    private val count50 = d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)
    private val countNoTarget = d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个")
    private val duration = d("2026-12-01") to config(valueType = ValueType.DURATION)
    private val weekly3 = d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)

    private fun day(date: LocalDate = today, histories: List<PlanHistory>, tasks: List<Task> = emptyList()) =
        StatsCalculator.dayStats(date, today, histories, tasks)

    @Test fun `due items are the plans due that day in creation order, then the tasks`() {
        val monWedFri = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        val a = history(started, planId = 1, title = "A")
        val b = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = monWedFri), planId = 2, title = "B")
        val c = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.SATURDAY)), planId = 3, title = "C")
        val s = day(histories = listOf(a, b, c), tasks = listOf(task(10, "T", today, position = 0), task(11, "U", today, position = 1)))
        assertEquals(listOf("A", "C", "T", "U"), s.items.map { it.title })
        assertEquals(listOf(ItemKind.PLAN, ItemKind.PLAN, ItemKind.TASK, ItemKind.TASK), s.items.map { it.kind })
        assertEquals(listOf(1L, 3L, 10L, 11L), s.items.map { it.refId })
        assertEquals(4, s.due)
        assertEquals(0, s.done)
    }

    @Test fun `a check-in plan is done only when the day has a record`() {
        assertEquals(ItemState.DONE, day(listOf(history(started, logs = logs(1, today to null))))).items.single().state)
        assertEquals(ItemState.MISSED, day(listOf(history(started))).items.single().state)
    }

    @Test fun `a value plan without a target is done when the value is greater than zero`() {
        assertEquals(ItemState.DONE, day(listOf(history(countNoTarget, logs = logs(1, today to 30.0)))).items.single().state)
        assertEquals(ItemState.MISSED, day(listOf(history(countNoTarget, logs = logs(1, today to 0.0)))).items.single().state)
    }

    @Test fun `a value plan with a target is done at the target and partial below it`() {
        val atTarget = day(listOf(history(count50, logs = logs(1, today to 50.0))))
        assertEquals(ItemState.DONE, atTarget.items.single().state)
        assertEquals(1, atTarget.done)
        val below = day(listOf(history(count50, logs = logs(1, today to 30.0))))
        assertEquals(ItemState.PARTIAL, below.items.single().state)
        assertEquals(30.0, below.items.single().value!!, 0.0)
        assertEquals(1, below.due)
        assertEquals(0, below.done)
    }

    @Test fun `a partial record counts in the totals but not in the rate`() {
        val s = day(listOf(history(count50, logs = logs(1, today to 30.0))))
        assertEquals(listOf(UnitTotal("个", 30.0)), s.totals)
    }

    @Test fun `a paused plan is not due`() {
        val s = day(listOf(history(started, d("2026-12-19") to config(status = PlanStatus.PAUSED))))
        assertEquals(0, s.due)
        assertTrue(s.items.isEmpty())
    }

    @Test fun `a weekly times plan is a weekly goal and not a due item`() {
        val h = history(weekly3)
        val none = day(listOf(h))
        assertTrue(none.items.isEmpty())
        assertEquals(listOf(WeeklyGoal(1, "计划", ValueType.NONE, null, null, 3, 0, null, false)), none.weeklyGoals)
        assertFalse(none.weeklyGoals.single().todayRecorded)
        val twice = day(listOf(history(weekly3, logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))))
        assertEquals(2, twice.weeklyGoals.single().doneThisWeek)
        assertNull(twice.weeklyGoals.single().todayValue)
        assertFalse(twice.weeklyGoals.single().todayRecorded)
    }

    @Test fun `a weekly goal keeps counting past the quota and shows today's value`() {
        val h = history(weekly3, logs = logs(1, d("2026-12-14") to 10.0, d("2026-12-15") to 10.0, d("2026-12-16") to 10.0, d("2026-12-19") to 10.0))
        val goal = day(listOf(h)).weeklyGoals.single()
        assertEquals(4, goal.doneThisWeek)
        assertEquals(10.0, goal.todayValue!!, 0.0)
        assertTrue(goal.todayRecorded)
    }

    @Test fun `totals are summed per unit, duration is in minutes, unitless counts are 次`() {
        val x = history(countNoTarget, planId = 1, logs = logs(1, today to 30.0))
        val y = history(duration, planId = 2, logs = logs(2, today to 45.0))
        val z = history(d("2026-12-01") to config(valueType = ValueType.COUNT), planId = 3, logs = logs(3, today to 2.0))
        assertEquals(listOf(UnitTotal("个", 30.0), UnitTotal("分钟", 45.0), UnitTotal("次", 2.0)), day(listOf(x, y, z)).totals)
    }

    @Test fun `tasks count toward the day rate`() {
        val open = day(tasks = listOf(task(10, "T", today)))
        assertEquals(1, open.due)
        assertEquals(0, open.done)
        assertEquals(ItemState.MISSED, open.items.single().state)
        val finished = day(tasks = listOf(task(10, "T", today, done = true)))
        assertEquals(1, finished.done)
        assertEquals(ItemState.DONE, finished.items.single().state)
    }

    @Test fun `items on a future date have no state`() {
        val s = day(today.plusDays(1), listOf(history(started)))
        assertEquals("计划", s.items.single().title)
        assertNull(s.items.single().state)
    }

    @Test fun `a record on an inactive day is ignored`() {
        val h = history(started, d("2026-12-19") to config(valueType = ValueType.COUNT, unit = "个", status = PlanStatus.PAUSED), logs = logs(1, today to 10.0))
        val s = day(listOf(h))
        assertTrue(s.items.isEmpty())
        assertTrue(s.totals.isEmpty())
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.DayStatsTest"`
Expected: FAILED，编译错误 `Unresolved reference: StatsCalculator`。

- [ ] **Step 3: Implement `StatsModels.kt` and the two functions in `StatsCalculator.kt`**

`dayStats` 里，这一周的周一用 `date.with(DayOfWeek.MONDAY)`，周日用 `date.with(DayOfWeek.SUNDAY)`。

- [ ] **Step 4: Run it to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.DayStatsTest"`
Expected: PASS（12 个用例）。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app/domain/stats app/src/test/java/com/dailyprogress/app
git commit -m "feat(domain): 日统计"
```

### Task 5: 周期统计与趋势

一段时间（周或月）的总体完成率、每个计划的完成情况和累计量、临时任务、阶段进度，以及趋势用的逐周期数字。对应 PRD 5.2 的全部口径和 5.3 的“周、月”。

**Files:**
- Modify: `…/main/…/domain/stats/StatsCalculator.kt`（追加 `periodStats`、`stageProgress`、`completionRate`、`trend`）
- Modify: `…/main/…/domain/stats/StatsModels.kt`（追加 `TrendPoint`）
- Create: `…/main/…/domain/model/DateRange.kt`
- Create: `…/main/…/domain/stats/Periods.kt`
- Test: `…/test/…/domain/stats/PeriodStatsTest.kt`
- Test: `…/test/…/domain/stats/TrendTest.kt`
- Test: `…/test/…/domain/stats/PeriodsTest.kt`

**Interfaces:**
- Consumes: `ScheduleRules`、`itemState`（Task 3、4）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

data class PlanStats(val planId: Long, val title: String, val scheduleType: ScheduleType, val valueType: ValueType, val unit: String?, val targetValue: Double?,
                     val due: Int, val done: Int, val partial: Int, val totalValue: Double?, val stageProgress: Double?)   // stageProgress 是 0..1
data class PeriodStats(val from: LocalDate, val to: LocalDate, val due: Int, val done: Int, val plans: List<PlanStats>, val tasksDue: Int, val tasksDone: Int, val totals: List<UnitTotal>)

object StatsCalculator {
    fun periodStats(from: LocalDate, to: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>): PeriodStats
    fun stageProgress(history: PlanHistory, today: LocalDate): Double?       // 没有阶段总量返回 null
    fun completionRate(due: Int, done: Int): Int?                             // 0..100 的整数；应做为 0 返回 null
    fun trend(unit: TrendUnit, count: Int, end: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>, planId: Long? = null): List<TrendPoint>
}

data class TrendPoint(val from: LocalDate, val to: LocalDate, val due: Int, val done: Int)

package com.dailyprogress.app.domain.model

data class DateRange(val from: LocalDate, val to: LocalDate)

package com.dailyprogress.app.domain.stats

object Periods {
    fun weekOf(date: LocalDate): DateRange                     // 周一到周日
    fun monthOf(date: LocalDate): DateRange                    // 自然月
    fun rangeOf(unit: TrendUnit, date: LocalDate): DateRange
    fun shift(date: LocalDate, unit: TrendUnit, amount: Long): LocalDate     // 周按 7 天平移；月平移后超出月末时取月末
    fun historyWindowStart(today: LocalDate): LocalDate        // 近三个月：两个月前那个月的 1 号
}
```

- `periodStats` 的时间范围：按天计的排期只算到 `min(to, today)`，未来的日子不算未完成；每周 N 次按整个 `[from, to]` 的应做计（PRD 5.2“进行中的周和月”）。
- 按天计的计划：`due` 是这段时间里“进行中且应做”的天数；`done` 是其中 DONE 的天数；`partial` 是 PARTIAL 的天数。
- 每周 N 次的计划：`due` 是 `weeklyTimesQuota(from, to)`；`done` 是这段时间里进行中的日子上的记录条数，最多到 `due`；`partial` 是 0；`totalValue` 按真实值求和，不设上限（PRD 5.2）。
- `totalValue`：只累加进行中的日子上的记录。仅打卡的计划是 null。
- `stageProgress`：有阶段总量时，从开始日期到 `today` 的记录值之和除以阶段总量，最多 1.0。
- `plans` 里只放这段时间里 `due > 0` 或者 `totalValue > 0` 的计划，按 `plan.id` 升序。
- `tasksDue` 是日期落在 `[from, min(to, today)]` 的任务数，`tasksDone` 是其中已完成的。`due`、`done`、`totals` 都是全部计划加临时任务的总和。
- `completionRate` 四舍五入到整数。
- `trend`：返回以 `end` 所在的那个周期结尾的最近 `count` 个完整周期（周：周一到周日；月：自然月），按时间先后排列。`planId` 为 null 时是总体数字，否则只取这个计划。

- [ ] **Step 1: Write the failing tests**

```kotlin
// …/test/…/domain/stats/PeriodStatsTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PeriodStatsTest {
    private val thursday = d("2026-12-17")
    private val started = d("2026-12-01") to config()
    private val weekly3 = d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)

    private fun period(from: LocalDate, to: LocalDate, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task> = emptyList()) =
        StatsCalculator.periodStats(from, to, today, histories, tasks)

    @Test fun `a daily plan is due on each active day up to today`() {
        val h = history(started, logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(4, s.due)
        assertEquals(2, s.done)
        assertEquals(PlanStats(1, "计划", ScheduleType.DAILY, ValueType.NONE, null, null, 4, 2, 0, null, null), s.plans.single())
    }

    @Test fun `a finished plan keeps its history`() {
        val h = history(started, d("2026-12-16") to config(status = PlanStatus.ENDED))
        assertEquals(2, period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(h)).plans.single().due)      // 14、15
    }

    @Test fun `a weekly days plan is due only on the selected weekdays`() {
        val monWedFri = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(3, period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(history(d("2026-12-01") to monWedFri))).due)      // 14、16、18
    }

    @Test fun `a weekly times plan is due for the whole period even in the current week`() {
        val h = history(weekly3, logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(3, s.due)
        assertEquals(2, s.done)
    }

    @Test fun `a weekly times plan caps done at the quota but sums real totals`() {
        val h = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.COUNT, unit = "个"),
            logs = logs(1, d("2026-12-14") to 10.0, d("2026-12-15") to 10.0, d("2026-12-16") to 10.0, d("2026-12-17") to 10.0))
        val plan = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h)).plans.single()
        assertEquals(3, plan.due)
        assertEquals(3, plan.done)
        assertEquals(40.0, plan.totalValue!!, 0.0)
    }

    @Test fun `a period crossing a month boundary is prorated by active days`() {
        assertEquals(2, period(d("2026-11-30"), d("2026-12-06"), thursday, listOf(history(weekly3))).plans.single().due)      // 进行中 6 天：3×6÷7
    }

    @Test fun `partial records count in totals but not in the rate`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), logs = logs(1, d("2026-12-14") to 30.0, d("2026-12-15") to 30.0))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertEquals(PlanStats(1, "计划", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 4, 0, 2, 60.0, null), s.plans.single())
        assertEquals(0, s.done)
        assertEquals(listOf(UnitTotal("个", 60.0)), s.totals)
    }

    @Test fun `tasks are counted on their own and in the total`() {
        val tasks = listOf(task(1, "a", d("2026-12-14"), done = true), task(2, "b", d("2026-12-15"), done = true), task(3, "c", d("2026-12-16")))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, emptyList(), tasks)
        assertEquals(3, s.tasksDue)
        assertEquals(2, s.tasksDone)
        assertEquals(3, s.due)
        assertEquals(2, s.done)
    }

    @Test fun `stage progress is the share of the total target, capped at 100 percent`() {
        fun stage(vararg minutes: Double) = history(
            d("2026-12-01") to config(valueType = ValueType.DURATION, endDate = d("2026-12-31"), totalTarget = 100.0),
            logs = logs(1, *minutes.mapIndexed { i, m -> d("2026-12-0${i + 1}") to m }.toTypedArray()),
        )
        assertEquals(0.45, StatsCalculator.stageProgress(stage(45.0), thursday)!!, 1e-9)
        assertEquals(1.0, StatsCalculator.stageProgress(stage(45.0, 45.0, 30.0), thursday)!!, 1e-9)
        assertNull(StatsCalculator.stageProgress(history(started), thursday))
    }

    @Test fun `stage progress counts from the start date, whatever the period`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.DURATION, totalTarget = 100.0), logs = logs(1, d("2026-12-02") to 40.0, d("2026-12-10") to 20.0))
        val plan = period(d("2026-12-10"), thursday, thursday, listOf(h)).plans.single()
        assertEquals(20.0, plan.totalValue!!, 0.0)
        assertEquals(0.6, plan.stageProgress!!, 1e-9)
    }

    @Test fun `plans with nothing due in the period are not listed`() {
        val h = history(started, d("2026-12-10") to config(status = PlanStatus.PAUSED))
        val s = period(d("2026-12-14"), d("2026-12-20"), thursday, listOf(h))
        assertTrue(s.plans.isEmpty())
        assertEquals(0, s.due)
    }

    @Test fun `completion rate is a whole percent and absent when nothing is due`() {
        assertEquals(80, StatsCalculator.completionRate(15, 12))
        assertEquals(0, StatsCalculator.completionRate(3, 0))
        assertEquals(67, StatsCalculator.completionRate(3, 2))
        assertNull(StatsCalculator.completionRate(0, 0))
    }

    @Test fun `the end date is the last active day`() {
        val h = history(d("2026-12-01") to config(endDate = d("2026-12-15")))
        assertEquals(2, period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(h)).due)      // 14、15
    }

    @Test fun `a config change applies from its effective date`() {
        val mon = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY))
        val monTue = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY))
        val h = history(d("2026-12-01") to mon, d("2026-12-16") to monTue)
        assertEquals(3, period(d("2026-12-14"), d("2026-12-27"), d("2026-12-27"), listOf(h)).due)      // 14、21、22；15 日还是旧配置
    }

    @Test fun `a target change applies from its effective date`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-16") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 30.0),
            logs = logs(1, d("2026-12-15") to 40.0, d("2026-12-17") to 40.0))
        val plan = period(d("2026-12-14"), d("2026-12-20"), d("2026-12-20"), listOf(h)).plans.single()
        assertEquals(7, plan.due)
        assertEquals(1, plan.done)       // 17 日：新目标 30
        assertEquals(1, plan.partial)    // 15 日：旧目标 50
    }
}
```

```kotlin
// …/test/…/domain/stats/TrendTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.assertEquals
import org.junit.Test

class TrendTest {
    private val today = d("2026-12-19")      // 周六

    @Test fun `the week trend covers the last n weeks ending with the week of the end date`() {
        val points = StatsCalculator.trend(TrendUnit.WEEK, 8, d("2026-12-16"), today, emptyList(), emptyList())
        assertEquals(8, points.size)
        assertEquals(d("2026-10-26"), points.first().from)
        assertEquals(d("2026-11-01"), points.first().to)
        assertEquals(d("2026-12-14"), points.last().from)
        assertEquals(d("2026-12-20"), points.last().to)
    }

    @Test fun `the month trend covers the last n months`() {
        val points = StatsCalculator.trend(TrendUnit.MONTH, 6, today, today, emptyList(), emptyList())
        assertEquals(6, points.size)
        assertEquals(d("2026-07-01"), points.first().from)
        assertEquals(d("2026-12-01"), points.last().from)
        assertEquals(d("2026-12-31"), points.last().to)
    }

    @Test fun `a plan trend leaves out the other plans and the tasks`() {
        val a = history(d("2026-11-30") to config(), startDate = d("2026-11-30"))
        val tasks = listOf(task(1, "a", d("2026-12-14"), done = true), task(2, "b", d("2026-12-15"), done = true))
        val last = StatsCalculator.trend(TrendUnit.WEEK, 2, today, today, listOf(a), tasks, planId = 1).last()
        assertEquals(d("2026-12-14"), last.from)
        assertEquals(6, last.due)       // 14 到 19
        assertEquals(0, last.done)
    }
}
```

```kotlin
// …/test/…/domain/stats/PeriodsTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodsTest {
    @Test fun `a week runs from Monday to Sunday`() {
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), Periods.weekOf(d("2026-12-19")))
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), Periods.weekOf(d("2026-12-14")))
    }

    @Test fun `a month is the calendar month`() {
        assertEquals(DateRange(d("2026-12-01"), d("2026-12-31")), Periods.monthOf(d("2026-12-19")))
        assertEquals(DateRange(d("2027-02-01"), d("2027-02-28")), Periods.monthOf(d("2027-02-10")))
    }

    @Test fun `shift moves whole weeks and months`() {
        assertEquals(d("2026-12-12"), Periods.shift(d("2026-12-19"), TrendUnit.WEEK, -1))
        assertEquals(d("2027-01-19"), Periods.shift(d("2026-12-19"), TrendUnit.MONTH, 1))
        assertEquals(d("2027-02-28"), Periods.shift(d("2027-01-31"), TrendUnit.MONTH, 1))
    }

    @Test fun `the history window starts on the first of the month two months back`() {
        assertEquals(d("2026-10-01"), Periods.historyWindowStart(d("2026-12-19")))
        assertEquals(d("2025-11-01"), Periods.historyWindowStart(d("2026-01-05")))
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.PeriodStatsTest" --tests "com.dailyprogress.app.domain.stats.TrendTest" --tests "com.dailyprogress.app.domain.stats.PeriodsTest"`
Expected: FAILED，编译错误 `Unresolved reference: periodStats`（或 `trend`、`Periods`）。

- [ ] **Step 3: Implement `Periods`, then the four functions**

`trend` 的第 `i` 个周期（`i` 从 `count - 1` 到 0）是 `Periods.rangeOf(unit, Periods.shift(end, unit, -i))`，数字直接调用 `periodStats`。`planId` 不为 null 时取 `plans` 里那个计划的 `due` 和 `done`，找不到就是 0。

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.PeriodStatsTest" --tests "com.dailyprogress.app.domain.stats.TrendTest" --tests "com.dailyprogress.app.domain.stats.PeriodsTest"`
Expected: PASS（15、3、4 个用例）。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app/domain/stats app/src/test/java/com/dailyprogress/app
git commit -m "feat(domain): 周期统计、阶段进度、周期计算与趋势"
```

---

### Task 6: 热力图、计划历史与格式化

统计日视图用的月热力图，计划详情用的逐日四态历史，以及各处显示文字的统一格式。对应 PRD 3.6 和 5.3 的“日”。

**Files:**
- Modify: `…/main/…/domain/stats/StatsCalculator.kt`（追加 `monthHeatmap`、`historyCells`）
- Modify: `…/main/…/domain/stats/StatsModels.kt`（追加 `HeatmapCell`、`PlanHistoryCell`）
- Create: `…/main/…/domain/stats/Formatting.kt`
- Test: `…/test/…/domain/stats/HeatmapTest.kt`
- Test: `…/test/…/domain/stats/FormattingTest.kt`

**Interfaces:**
- Consumes: `dayStats`、`itemState`、`ScheduleRules`、`completionRate`、`DateRange`。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

data class HeatmapCell(val date: LocalDate, val due: Int, val done: Int, val isFuture: Boolean)
data class PlanHistoryCell(val date: LocalDate, val state: HistoryCellState)

object StatsCalculator {
    fun monthHeatmap(month: YearMonth, today: LocalDate, histories: List<PlanHistory>, tasks: List<Task>): List<HeatmapCell>       // 当月每一天，按日期升序
    fun historyCells(history: PlanHistory, from: LocalDate, to: LocalDate, today: LocalDate): List<PlanHistoryCell>                 // [from, min(to, today)] 的每一天
}

object Formatting {
    fun scheduleSummary(config: PlanConfig): String            // “每天 · 50 个”“每周一三五”“每周 3 次”“每天”
    fun rate(due: Int, done: Int): String                      // “12/15 · 80%”；应做为 0 时 “本期没有应做项”
    fun duration(minutes: Double): String                      // “1 小时 30 分钟”“45 分钟”
    fun value(value: Double, unit: String): String             // “50 个”“45 分钟”“3 次”
    fun number(value: Double): String                          // 只去掉末尾的 .0：50.0 → “50”，12.5 → “12.5”
    fun dateLabel(date: LocalDate): String                     // “12月19日”
    fun dayTitle(date: LocalDate, today: LocalDate): String    // “今天 · 12月19日 周六”“12月18日 周五”
    fun rangeLabel(range: DateRange): String                   // “12月14日–12月20日”
    fun monthLabel(month: YearMonth): String                   // “2026年12月”
}
```

- `monthHeatmap`：当月每一天一格。`due`、`done` 取那一天 `dayStats` 的数字。晚于 `today` 的日子 `isFuture = true`，`due` 和 `done` 都是 0。
- `historyCells`：`[from, min(to, today)]` 的每一天一格，四种状态（PRD 3.6）。不进行中的日子（未开始、暂停中、已结束）是 EXCLUDED。每周 N 次的计划：有记录是 DONE 或 PARTIAL，没有记录是 EXCLUDED，没有 MISSED。按天计的排期：不应做的日子是 EXCLUDED；应做的日子有记录按 `itemState`，没有记录是 MISSED。
- `Formatting` 的规则：星期写作“一二三四五六日”，按周一到周日排列。`number` 和 `value` 里的数字去掉末尾的 `.0`（50.0 写作“50”，12.5 写作“12.5”）。时长：整小时只写小时，否则写“X 小时 Y 分钟”，不满一小时只写分钟。`rate` 的百分比就是 `completionRate`，四舍五入到整数。

- [ ] **Step 1: Write the failing tests**

```kotlin
// …/test/…/domain/stats/HeatmapTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.HistoryCellState.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

class HeatmapTest {
    @Test fun `history cells have four states`() {
        val monWed = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val cells = StatsCalculator.historyCells(history(d("2026-12-01") to monWed, logs = logs(1, d("2026-12-14") to null)), d("2026-12-14"), d("2026-12-20"), d("2026-12-20"))
        assertEquals(listOf(DONE, EXCLUDED, MISSED, EXCLUDED, EXCLUDED, EXCLUDED, EXCLUDED), cells.map { it.state })
        assertEquals(d("2026-12-14"), cells.first().date)
    }

    @Test fun `days before creation and paused days are excluded`() {
        val h = history(d("2026-12-16") to config(), d("2026-12-18") to config(status = PlanStatus.PAUSED), startDate = d("2026-12-16"))
        val cells = StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-20"), d("2026-12-19"))
        assertEquals(listOf(EXCLUDED, EXCLUDED, MISSED, MISSED, EXCLUDED, EXCLUDED), cells.map { it.state })
    }

    @Test fun `a weekly times plan has no missed days`() {
        val h = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3), logs = logs(1, d("2026-12-15") to null))
        val cells = StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-20"), d("2026-12-20"))
        assertEquals(DONE, cells[1].state)
        assertEquals(6, cells.count { it.state == EXCLUDED })
    }

    @Test fun `a value below the target is partial`() {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), logs = logs(1, d("2026-12-14") to 20.0))
        assertEquals(PARTIAL, StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-14"), d("2026-12-19")).single().state)
    }

    @Test fun `future days are not returned`() {
        assertEquals(4, StatsCalculator.historyCells(history(d("2026-12-01") to config()), d("2026-12-14"), d("2026-12-20"), d("2026-12-17")).size)
    }

    @Test fun `a record on a day that is not due is ignored`() {
        val mondayOnly = config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY))
        val h = history(d("2026-12-01") to mondayOnly, logs = logs(1, d("2026-12-15") to null))       // 12-15 是周二
        assertEquals(listOf(MISSED, EXCLUDED), StatsCalculator.historyCells(h, d("2026-12-14"), d("2026-12-15"), d("2026-12-19")).map { it.state })
    }

    @Test fun `the month heatmap covers every day and marks the future`() {
        val h = history(d("2026-12-01") to config(), logs = logs(1, *(1..10).map { d("2026-12-%02d".format(it)) to null }.toTypedArray()))
        val cells = StatsCalculator.monthHeatmap(YearMonth.of(2026, 12), d("2026-12-19"), listOf(h), emptyList())
        assertEquals(31, cells.size)
        assertEquals(HeatmapCell(d("2026-12-01"), 1, 1, false), cells.first())
        assertEquals(HeatmapCell(d("2026-12-11"), 1, 0, false), cells[10])
        assertFalse(cells[18].isFuture)
        assertEquals(HeatmapCell(d("2026-12-20"), 0, 0, true), cells[19])
    }

    @Test fun `a day with nothing due has zero due`() {
        val mondayOnly = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY)))
        val cells = StatsCalculator.monthHeatmap(YearMonth.of(2026, 12), d("2026-12-19"), listOf(mondayOnly), emptyList())
        assertEquals(1, cells[13].due)      // 12-14 周一
        assertEquals(0, cells[14].due)
    }
}
```

```kotlin
// …/test/…/domain/stats/FormattingTest.kt
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

class FormattingTest {
    private val today = d("2026-12-19")      // 周六

    @Test fun `schedule summaries`() {
        val monWedFri = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        assertEquals("每天 · 50 个", Formatting.scheduleSummary(config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)))
        assertEquals("每周一三五", Formatting.scheduleSummary(config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = monWedFri)))
        assertEquals("每周 3 次", Formatting.scheduleSummary(config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)))
        assertEquals("每天", Formatting.scheduleSummary(config()))
        assertEquals("每天 · 30 分钟", Formatting.scheduleSummary(config(valueType = ValueType.DURATION, targetValue = 30.0)))
        assertEquals("每天", Formatting.scheduleSummary(config(valueType = ValueType.COUNT, unit = "个")))
    }

    @Test fun `rate text shows counts and percent, or that nothing is due`() {
        assertEquals("12/15 · 80%", Formatting.rate(15, 12))
        assertEquals("2/3 · 67%", Formatting.rate(3, 2))
        assertEquals("0/3 · 0%", Formatting.rate(3, 0))
        assertEquals("本期没有应做项", Formatting.rate(0, 0))
    }

    @Test fun `durations are shown as hours and minutes`() {
        assertEquals("45 分钟", Formatting.duration(45.0))
        assertEquals("1 小时", Formatting.duration(60.0))
        assertEquals("1 小时 30 分钟", Formatting.duration(90.0))
        assertEquals("2 小时", Formatting.duration(120.0))
        assertEquals("0 分钟", Formatting.duration(0.0))
        assertEquals("45.5 分钟", Formatting.duration(45.5))
    }

    @Test fun `values carry their unit`() {
        assertEquals("50 个", Formatting.value(50.0, "个"))
        assertEquals("45 分钟", Formatting.value(45.0, "分钟"))
        assertEquals("3 次", Formatting.value(3.0, "次"))
        assertEquals("12.5 个", Formatting.value(12.5, "个"))
        assertEquals("50", Formatting.number(50.0))
        assertEquals("12.5", Formatting.number(12.5))
    }

    @Test fun `the day title names today`() {
        assertEquals("今天 · 12月19日 周六", Formatting.dayTitle(today, today))
        assertEquals("12月18日 周五", Formatting.dayTitle(d("2026-12-18"), today))
        assertEquals("12月19日", Formatting.dateLabel(d("2026-12-19")))
    }

    @Test fun `week and month labels`() {
        assertEquals("12月14日–12月20日", Formatting.rangeLabel(DateRange(d("2026-12-14"), d("2026-12-20"))))
        assertEquals("2026年12月", Formatting.monthLabel(YearMonth.of(2026, 12)))
        assertEquals("2027年1月", Formatting.monthLabel(YearMonth.of(2027, 1)))
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.HeatmapTest" --tests "com.dailyprogress.app.domain.stats.FormattingTest"`
Expected: FAILED，编译错误 `Unresolved reference: monthHeatmap`（或 `Formatting`）。

- [ ] **Step 3: Implement the two functions and `Formatting`**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.HeatmapTest" --tests "com.dailyprogress.app.domain.stats.FormattingTest"`
Expected: PASS（8 个和 6 个用例）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app/domain/stats app/src/test/java/com/dailyprogress/app
git commit -m "feat(domain): 月热力图、计划历史与显示格式"
```

---

### Task 7: 数据库骨架

九张表一次建齐（架构文档第 4 节）。本计划只用前四张，后五张给第（二）（三）份计划用，到时候只加 DAO，不改表。

**Files:**
- Create: `…/main/…/data/db/entity/PlanEntity.kt`（含 `PlanConfigColumns`）
- Create: `…/main/…/data/db/entity/PlanRevisionEntity.kt`
- Create: `…/main/…/data/db/entity/ProgressLogEntity.kt`
- Create: `…/main/…/data/db/entity/TaskEntity.kt`
- Create: `…/main/…/data/db/entity/WorkspaceEntryEntity.kt`
- Create: `…/main/…/data/db/entity/AiConversationEntity.kt`
- Create: `…/main/…/data/db/entity/AiMessageEntity.kt`
- Create: `…/main/…/data/db/entity/AiArtifactEntity.kt`
- Create: `…/main/…/data/db/entity/AiProviderEntity.kt`
- Create: `…/main/…/data/db/AppDatabase.kt`
- Create: `…/main/…/data/db/Mappers.kt`
- Test: `…/test/…/data/db/AppDatabaseTest.kt`

**Interfaces:**
- Consumes: `PlanConfig`、`WeekDayBits`（Task 2）。
- Produces（Kotlin 属性名如下；列名是对应的 snake_case，一律用 `@ColumnInfo(name = …)` 指定）:

```kotlin
package com.dailyprogress.app.data.db.entity

// plan 和 plan_revision 共用的配置列
data class PlanConfigColumns(
    val scheduleType: String,        // ScheduleType.name
    val weekDays: Int,               // WeekDayBits，其他排期为 0
    val timesPerWeek: Int?,
    val valueType: String,           // ValueType.name
    val unit: String?,
    val targetValue: Double?,
    val endDate: Long?,              // epoch day
    val totalTarget: Double?,
    val status: String,              // PlanStatus.name
)

@Entity(tableName = "plan")
data class PlanEntity(val id: Long = 0 /* 主键，自增 */, val title: String, val startDate: Long, @Embedded val config: PlanConfigColumns, val createdAt: Long, val updatedAt: Long)

@Entity(tableName = "plan_revision")     // plan_id 外键指向 plan.id，删除时级联；索引 (plan_id, effective_from)
data class PlanRevisionEntity(val id: Long = 0 /* 主键，自增 */, val planId: Long, val effectiveFrom: Long, @Embedded val config: PlanConfigColumns)

@Entity(tableName = "progress_log")      // 主键 (plan_id, date)；plan_id 外键指向 plan.id，删除时级联；索引 (date)
data class ProgressLogEntity(val planId: Long, val date: Long, val value: Double?, val updatedAt: Long)

@Entity(tableName = "task")              // 索引 (date, position)
data class TaskEntity(val id: Long = 0 /* 主键，自增 */, val title: String, val date: Long, val doneAt: Long?, val createdAt: Long, val position: Int)

@Entity(tableName = "workspace_entry")   // 索引 (deleted_at, created_at)
data class WorkspaceEntryEntity(val id: Long = 0 /* 主键，自增 */, val title: String?, val content: String, val category: String?, val tags: String /* JSON 数组文本 */, val createdAt: Long, val updatedAt: Long, val deletedAt: Long?)

@Entity(tableName = "ai_conversation")   // 索引 (entry_id)，(kind, ref_date)；entry_id 和 ref_date 不设外键
data class AiConversationEntity(val id: Long = 0 /* 主键，自增 */, val kind: String, val title: String, val entryId: Long?, val refDate: Long?, val createdAt: Long, val updatedAt: Long)

@Entity(tableName = "ai_message")        // conversation_id 外键指向 ai_conversation.id，删除时级联；索引 (conversation_id)
data class AiMessageEntity(val id: Long = 0 /* 主键，自增 */, val conversationId: Long, val role: String, val content: String, val attachments: String? /* JSON 文本 */, val status: String /* OK 或 INTERRUPTED */, val createdAt: Long)

@Entity(tableName = "ai_artifact")       // conversation_id 外键指向 ai_conversation.id，删除时置空；索引 (artifact_type, created_at)；source_entry_ids 不设外键
data class AiArtifactEntity(val id: Long = 0 /* 主键，自增 */, val title: String, val content: String, val artifactType: String, val sourceEntryIds: String? /* JSON 数组文本 */, val sourceStart: Long?, val sourceEnd: Long?, val conversationId: Long?, val createdAt: Long, val updatedAt: Long, val deletedAt: Long?)

@Entity(tableName = "ai_provider")
data class AiProviderEntity(val id: Long = 0 /* 主键，自增 */, val name: String, val protocol: String, val baseUrl: String, val encryptedApiKey: String?, val models: String /* JSON 数组文本 */, val defaultModel: String?, val createdAt: Long)

package com.dailyprogress.app.data.db

@Database(
    entities = [PlanEntity::class, PlanRevisionEntity::class, ProgressLogEntity::class, TaskEntity::class, WorkspaceEntryEntity::class,
        AiConversationEntity::class, AiMessageEntity::class, AiArtifactEntity::class, AiProviderEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase()

fun PlanConfig.toColumns(): PlanConfigColumns
fun PlanConfigColumns.toDomain(): PlanConfig
```

- [ ] **Step 1: Write the failing test**

```kotlin
// …/test/…/data/db/AppDatabaseTest.kt
package com.dailyprogress.app.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private lateinit var db: AppDatabase
    private val day = LocalDate.of(2026, 12, 19).toEpochDay()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun tearDown() { db.close() }

    private val sqlite get() = db.openHelper.writableDatabase

    private fun plan(id: Long) = ContentValues().apply {
        put("id", id); put("title", "计划 $id"); put("start_date", day)
        put("schedule_type", "DAILY"); put("week_days", 0); put("value_type", "NONE"); put("status", "ACTIVE")
        put("created_at", 1L); put("updated_at", 1L)
    }
    private fun revision(id: Long, planId: Long) = ContentValues().apply {
        put("id", id); put("plan_id", planId); put("effective_from", day)
        put("schedule_type", "DAILY"); put("week_days", 0); put("value_type", "NONE"); put("status", "ACTIVE")
    }
    private fun log(planId: Long, date: Long, value: Double? = null) = ContentValues().apply {
        put("plan_id", planId); put("date", date); put("updated_at", 1L)
        if (value == null) putNull("value") else put("value", value)
    }
    private fun conversation(id: Long) = ContentValues().apply {
        put("id", id); put("kind", "COACH"); put("title", "教练"); put("created_at", 1L); put("updated_at", 1L)
    }
    private fun message(id: Long, conversationId: Long) = ContentValues().apply {
        put("id", id); put("conversation_id", conversationId); put("role", "USER"); put("content", "你好"); put("status", "OK"); put("created_at", 1L)
    }
    private fun artifact(id: Long, conversationId: Long) = ContentValues().apply {
        put("id", id); put("title", "笔记"); put("content", "正文"); put("artifact_type", "TECH_NOTE")
        put("conversation_id", conversationId); put("created_at", 1L); put("updated_at", 1L)
    }
    private fun count(table: String) = sqlite.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    @Test fun `the database has the nine tables`() {
        val tables = mutableListOf<String>()
        sqlite.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor -> while (cursor.moveToNext()) tables += cursor.getString(0) }
        assertEquals(
            setOf("plan", "plan_revision", "progress_log", "task", "workspace_entry", "ai_conversation", "ai_message", "ai_artifact", "ai_provider", "android_metadata", "room_master_table"),
            tables.toSet(),
        )
    }

    @Test fun `deleting a plan removes its revisions and records`() {
        sqlite.insert("plan", SQLiteDatabase.CONFLICT_ABORT, plan(1))
        sqlite.insert("plan", SQLiteDatabase.CONFLICT_ABORT, plan(2))
        sqlite.insert("plan_revision", SQLiteDatabase.CONFLICT_ABORT, revision(1, 1))
        sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(1, day))
        sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(2, day))
        sqlite.execSQL("DELETE FROM plan WHERE id = 1")
        assertEquals(1, count("plan"))
        assertEquals(0, count("plan_revision"))
        assertEquals(1, count("progress_log"))
    }

    @Test fun `deleting a conversation removes its messages and detaches its artifacts`() {
        sqlite.insert("ai_conversation", SQLiteDatabase.CONFLICT_ABORT, conversation(1))
        sqlite.insert("ai_message", SQLiteDatabase.CONFLICT_ABORT, message(1, 1))
        sqlite.insert("ai_artifact", SQLiteDatabase.CONFLICT_ABORT, artifact(1, 1))
        sqlite.execSQL("DELETE FROM ai_conversation WHERE id = 1")
        assertEquals(0, count("ai_message"))
        assertEquals(1, count("ai_artifact"))
        sqlite.query("SELECT conversation_id FROM ai_artifact").use { assertTrue(it.moveToFirst()); assertTrue(it.isNull(0)) }
    }

    @Test fun `a plan has at most one record per day`() {
        sqlite.insert("plan", SQLiteDatabase.CONFLICT_ABORT, plan(1))
        sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(1, day))
        assertThrows(android.database.sqlite.SQLiteConstraintException::class.java) {
            sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(1, day))
        }
    }

    @Test fun `a record cannot point to a missing plan`() {
        assertThrows(android.database.sqlite.SQLiteConstraintException::class.java) {
            sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(99, day))
        }
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.data.db.AppDatabaseTest"`
Expected: FAILED，编译错误 `Unresolved reference: AppDatabase`。

- [ ] **Step 3: Implement the entities, `AppDatabase`, and the two mappings**

外键用 `ForeignKey(entity = …, parentColumns = ["id"], childColumns = […], onDelete = ForeignKey.CASCADE)` 和 `ForeignKey.SET_NULL`。

- [ ] **Step 4: Run it to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.data.db.AppDatabaseTest"`
Expected: PASS（5 个用例）。

- [ ] **Step 5: Check the exported schema**

Run: `ls app/schemas/com.dailyprogress.app.data.db.AppDatabase/`
Expected: 有 `1.json`。这个文件要进版本库。

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app/data app/src/test/java/com/dailyprogress/app app/schemas
git commit -m "feat(data): 数据库九张表"
```

### Task 8: 计划仓库

计划和版本的读写。所有写操作在同一个事务里同时维护 `plan` 和 `plan_revision`（架构文档第 5 节）。对应 PRD 3.2、3.3、3.8。

**Files:**
- Modify: `…/main/…/data/db/AppDatabase.kt`（加 `planDao()` 和 `progressDao()`）
- Create: `…/main/…/data/db/dao/PlanDao.kt`
- Create: `…/main/…/data/db/dao/ProgressDao.kt`
- Modify: `…/main/…/data/db/Mappers.kt`（追加三个映射）
- Create: `…/main/…/domain/repository/PlanRepository.kt`
- Create: `…/main/…/data/repository/PlanRepositoryImpl.kt`
- Test: `…/test/…/data/repository/PlanRepositoryImplTest.kt`
- Test: `…/test/…/testutil/MutableClock.kt`

**Interfaces:**
- Consumes: `AppDatabase` 及三个实体（Task 7），`PlanValidation`、`PlanConfig.of`、`ScheduleRules.effective`（Task 2、3）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.repository

interface PlanRepository {
    fun observePlans(): Flow<List<Plan>>                       // 按 id 升序
    fun observeHistories(): Flow<List<PlanHistory>>            // 全部计划，连同全部版本和全部执行记录
    suspend fun get(planId: Long): Plan?                       // 没有这个计划时是 null
    suspend fun getHistory(planId: Long): PlanHistory?
    suspend fun create(input: PlanInput, today: LocalDate): Long
    suspend fun update(planId: Long, input: PlanInput, today: LocalDate, reactivate: Boolean)
    suspend fun setStatus(planId: Long, status: PlanStatus, today: LocalDate)
    suspend fun countLogs(planId: Long): Int
    suspend fun delete(planId: Long)
}
```

```kotlin
package com.dailyprogress.app.data.db

fun PlanEntity.toDomain(): Plan
fun PlanRevisionEntity.toDomain(): PlanRevision
fun ProgressLogEntity.toDomain(): ProgressLog
```

```kotlin
package com.dailyprogress.app.data.db.dao

@Dao
interface PlanDao {
    @Insert suspend fun insert(plan: PlanEntity): Long
    @Update suspend fun update(plan: PlanEntity)
    @Query("SELECT * FROM plan WHERE id = :id") suspend fun get(id: Long): PlanEntity?
    @Query("DELETE FROM plan WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM plan ORDER BY id") fun observeAll(): Flow<List<PlanEntity>>
    @Query("SELECT * FROM plan_revision WHERE plan_id = :planId ORDER BY effective_from, id") suspend fun revisions(planId: Long): List<PlanRevisionEntity>
    @Query("SELECT * FROM plan_revision ORDER BY plan_id, effective_from, id") fun observeAllRevisions(): Flow<List<PlanRevisionEntity>>
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress_log ORDER BY date") fun observeAll(): Flow<List<ProgressLogEntity>>
    @Query("SELECT * FROM progress_log WHERE plan_id = :planId AND date = :date") suspend fun get(planId: Long, date: Long): ProgressLogEntity?
    @Upsert suspend fun upsert(log: ProgressLogEntity)
    @Query("DELETE FROM progress_log WHERE plan_id = :planId AND date = :date") suspend fun delete(planId: Long, date: Long)
    @Query("SELECT COUNT(*) FROM progress_log WHERE plan_id = :planId") suspend fun count(planId: Long): Int
}
```

- 构造函数：`PlanRepositoryImpl(db: AppDatabase, clock: Clock)`。
- 写操作先调 `PlanValidation.validate(input, today)`。有错误就抛 `IllegalArgumentException`，消息是全部提示用“；”连起来。
- `create`：开始日期是 `today`。写 `plan` 一行和第一条版本（生效日 `today`），状态 ACTIVE。同一个事务（`db.withTransaction { }`）。
- `update`：新配置是 `PlanConfig.of(input, status)`，`status` 在 `reactivate` 为 true 时是 ACTIVE，否则是计划当前的状态。更新 `plan` 的 `title`、配置、`updated_at`，追加一条生效日为 `today` 的版本。同一个事务。
- `setStatus`：配置只改状态，追加版本。目标状态和当前一样时不写任何东西。目标是 ACTIVE 而截止日期早于 `today` 时，抛 `IllegalArgumentException("截止日期已过，请先修改截止日期或去掉截止日期")`。
- 计划不存在时抛 `IllegalArgumentException("计划不存在")`。
- `delete` 只删 `plan` 行，版本和记录由外键级联删除。
- `get` 返回 `planDao.get(planId)?.toDomain()`。

- [ ] **Step 1: Write the failing test**

先建测试用的时钟:

```kotlin
// …/test/…/testutil/MutableClock.kt
package com.dailyprogress.app.testutil

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class MutableClock(private var current: Instant, private val zone: ZoneId = ZoneOffset.UTC) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MutableClock(current, zone)
    override fun instant(): Instant = current
    fun advance(duration: Duration) { current = current.plus(duration) }
}
```

```kotlin
// …/test/…/data/repository/PlanRepositoryImplTest.kt
package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.stats.ScheduleRules
import com.dailyprogress.app.testutil.MutableClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class PlanRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: PlanRepository
    private val clock = MutableClock(Instant.parse("2026-12-19T08:00:00Z"))
    private val today = LocalDate.of(2026, 12, 19)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = PlanRepositoryImpl(db, clock)
    }
    @After fun tearDown() { db.close() }

    private fun input(title: String = "背单词", targetValue: Double? = 50.0, endDate: LocalDate? = null) =
        PlanInput(title, ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = targetValue, endDate = endDate)

    private suspend fun plans() = repo.observePlans().first()
    private suspend fun history(id: Long) = repo.getHistory(id)!!

    @Test fun `create writes the plan and its first revision`() = runTest {
        val id = repo.create(input(), today)
        val plan = plans().single()
        assertEquals(id, plan.id)
        assertEquals(PlanStatus.ACTIVE, plan.config.status)
        assertEquals(today, plan.startDate)
        assertEquals(listOf(today), history(id).revisions.map { it.effectiveFrom })
        assertEquals(id, repo.get(id)?.id)
    }

    @Test fun `update appends a revision and keeps the earlier one`() = runTest {
        val id = repo.create(input(), today)
        clock.advance(Duration.ofDays(2))
        repo.update(id, input(title = "新名称", targetValue = 60.0), today.plusDays(2), reactivate = false)
        val h = history(id)
        assertEquals("新名称", h.plan.title)
        assertEquals(60.0, h.plan.config.targetValue!!, 0.0)
        assertEquals(listOf(today, today.plusDays(2)), h.revisions.map { it.effectiveFrom })
        assertEquals(50.0, h.revisions[0].config.targetValue!!, 0.0)
        assertTrue(h.plan.updatedAt.isAfter(h.plan.createdAt))
    }

    @Test fun `update of an ended plan reactivates it`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.ENDED, today)
        repo.update(id, input(), today.plusDays(1), reactivate = true)
        assertEquals(PlanStatus.ACTIVE, plans().single().config.status)
    }

    @Test fun `update without reactivation keeps the status`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        repo.update(id, input(title = "新名称"), today, reactivate = false)
        assertEquals(PlanStatus.PAUSED, plans().single().config.status)
    }

    @Test fun `pause and resume change only the status`() = runTest {
        val id = repo.create(input(), today)
        val before = history(id).plan.config
        repo.setStatus(id, PlanStatus.PAUSED, today)
        assertEquals(before.copy(status = PlanStatus.PAUSED), history(id).plan.config)
        repo.setStatus(id, PlanStatus.ACTIVE, today.plusDays(1))
        assertEquals(PlanStatus.ACTIVE, plans().single().config.status)
        assertEquals(3, history(id).revisions.size)
    }

    @Test fun `two changes on one day keep both revisions in order`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        repo.setStatus(id, PlanStatus.ACTIVE, today)
        val revisions = history(id).revisions
        assertEquals(listOf(PlanStatus.ACTIVE, PlanStatus.PAUSED, PlanStatus.ACTIVE), revisions.map { it.config.status })
        assertEquals(PlanStatus.ACTIVE, ScheduleRules.effective(history(id), today)?.config?.status)
    }

    @Test fun `delete removes the plan with its revisions and records`() = runTest {
        val id = repo.create(input(), today)
        db.progressDao().upsert(ProgressLogEntity(id, today.toEpochDay(), 50.0, clock.millis()))
        repo.delete(id)
        assertTrue(plans().isEmpty())
        assertTrue(repo.observeHistories().first().isEmpty())
        assertEquals(0, db.progressDao().count(id))
    }

    @Test fun `the current config always equals the latest revision`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        repo.update(id, input(title = "新名称", targetValue = 70.0), today, reactivate = true)
        repo.setStatus(id, PlanStatus.ENDED, today.plusDays(1))
        val h = history(id)
        assertEquals(h.revisions.last().config, h.plan.config)
        assertEquals(4, h.revisions.size)
    }

    @Test fun `invalid input is refused`() = runTest {
        val error = assertFailsWith<IllegalArgumentException> { repo.create(input(title = " "), today) }
        assertEquals("名称不能为空", error.message)
        assertTrue(plans().isEmpty())
    }

    @Test fun `an expired stage plan cannot be resumed`() = runTest {
        val id = repo.create(input(endDate = today), today)
        repo.setStatus(id, PlanStatus.PAUSED, today)
        val error = assertFailsWith<IllegalArgumentException> { repo.setStatus(id, PlanStatus.ACTIVE, today.plusDays(1)) }
        assertEquals("截止日期已过，请先修改截止日期或去掉截止日期", error.message)
        assertEquals(PlanStatus.PAUSED, plans().single().config.status)
    }

    @Test fun `setting the same status writes nothing`() = runTest {
        val id = repo.create(input(), today)
        repo.setStatus(id, PlanStatus.ACTIVE, today)
        assertEquals(1, history(id).revisions.size)
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.data.repository.PlanRepositoryImplTest"`
Expected: FAILED，编译错误 `Unresolved reference: PlanRepositoryImpl`。

- [ ] **Step 3: Implement the two DAOs, the mappings, and `PlanRepositoryImpl`**

`observeHistories` 用 `combine(planDao.observeAll(), planDao.observeAllRevisions(), progressDao.observeAll())` 把三个表合成 `PlanHistory`，`logs` 按日期做键。

- [ ] **Step 4: Run it to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.data.repository.PlanRepositoryImplTest"`
Expected: PASS（11 个用例）。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app app/src/test/java/com/dailyprogress/app
git commit -m "feat(data): 计划仓库，改动同时写历史"
```

### Task 9: 执行记录与临时任务仓库

**Files:**
- Modify: `…/main/…/data/db/AppDatabase.kt`（加 `taskDao()`）
- Create: `…/main/…/data/db/dao/TaskDao.kt`
- Modify: `…/main/…/data/db/Mappers.kt`（追加 `TaskEntity.toDomain()`）
- Create: `…/main/…/domain/repository/ProgressRepository.kt`
- Create: `…/main/…/domain/repository/TaskRepository.kt`
- Create: `…/main/…/data/repository/ProgressRepositoryImpl.kt`
- Create: `…/main/…/data/repository/TaskRepositoryImpl.kt`
- Test: `…/test/…/testutil/DbSeeds.kt`
- Test: `…/test/…/data/repository/ProgressRepositoryImplTest.kt`
- Test: `…/test/…/data/repository/TaskRepositoryImplTest.kt`

**Interfaces:**
- Consumes: `AppDatabase`、`ProgressDao`（Task 7、8）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.repository

interface ProgressRepository {
    fun observeLogs(): Flow<List<ProgressLog>>                        // 按日期升序
    suspend fun save(planId: Long, date: LocalDate, value: Double?)  // 同一天已有记录就覆盖；value 为 null 表示仅打卡
    suspend fun get(planId: Long, date: LocalDate): ProgressLog?     // 没有记录时是 null
    suspend fun delete(planId: Long, date: LocalDate)
}

interface TaskRepository {
    fun observeTasks(): Flow<List<Task>>                              // 按 (date, position, id) 升序
    suspend fun get(taskId: Long): Task?
    suspend fun add(title: String, date: LocalDate, done: Boolean = false): Long
    suspend fun update(taskId: Long, title: String, date: LocalDate)
    suspend fun setDone(taskId: Long, done: Boolean)
    suspend fun delete(taskId: Long)
    suspend fun restore(task: Task)                                  // 把删掉的任务按原 id、位置、完成时间放回去
}
```

```kotlin
// …/main/…/data/db/dao/TaskDao.kt
@Dao
interface TaskDao {
    @Insert suspend fun insert(task: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(task: TaskEntity): Long
    @Update suspend fun update(task: TaskEntity)
    @Query("SELECT * FROM task WHERE id = :id") suspend fun get(id: Long): TaskEntity?
    @Query("DELETE FROM task WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM task ORDER BY date, position, id") fun observeAll(): Flow<List<TaskEntity>>
    @Query("SELECT COALESCE(MAX(position), -1) FROM task WHERE date = :date") suspend fun maxPosition(date: Long): Int
}
```

- 构造函数：`ProgressRepositoryImpl(dao: ProgressDao, clock: Clock)`、`TaskRepositoryImpl(dao: TaskDao, clock: Clock)`。
- `ProgressRepository.save`：`value` 不是 null 时，必须大于 0 且不超过 100000，否则抛 `IllegalArgumentException("数值要大于 0")` 或 `IllegalArgumentException("数值不能超过 100000")`。`updated_at` 取时钟的当前时间。
- `TaskRepository.add`：标题去掉首尾空白后必须是 1–100 字，否则抛 `IllegalArgumentException("任务标题不能为空")` 或 `IllegalArgumentException("任务标题最多 100 字")`。`position` 是这一天的最大 `position` 加 1，这一天还没有任务就是 0。`done` 为 true 时写 `doneAt`。
- 任务不存在时抛 `IllegalArgumentException("任务不存在")`。
- `TaskRepository.restore`：`dao.insertIgnore(task.toEntity())`，id、位置、完成时间都用传进来的任务。

- [ ] **Step 1: Write the failing tests**

```kotlin
// …/test/…/testutil/DbSeeds.kt
package com.dailyprogress.app.testutil

import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.PlanConfigColumns
import com.dailyprogress.app.data.db.entity.PlanEntity
import java.time.LocalDate

/** 插一条进行中的“每天 · 仅打卡”计划。执行记录有外键，必须指向一条存在的计划。 */
suspend fun AppDatabase.seedPlan(id: Long = 1, title: String = "计划", startDate: LocalDate = LocalDate.of(2026, 12, 1)) {
    planDao().insert(
        PlanEntity(
            id = id, title = title, startDate = startDate.toEpochDay(),
            config = PlanConfigColumns("DAILY", 0, null, "NONE", null, null, null, null, "ACTIVE"),
            createdAt = 1L, updatedAt = 1L,
        ),
    )
}
```

```kotlin
// …/test/…/data/repository/ProgressRepositoryImplTest.kt
package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.repository.ProgressRepository
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.seedPlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class ProgressRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ProgressRepository
    private val clock = MutableClock(Instant.parse("2026-12-19T08:00:00Z"))
    private val day = LocalDate.of(2026, 12, 19)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        runBlocking { db.seedPlan() }
        repo = ProgressRepositoryImpl(db.progressDao(), clock)
    }
    @After fun tearDown() { db.close() }

    private suspend fun logs() = repo.observeLogs().first()

    @Test fun `saving twice on one day replaces the value`() = runTest {
        repo.save(1, day, 30.0)
        clock.advance(Duration.ofMinutes(1))
        repo.save(1, day, 45.0)
        val log = logs().single()
        assertEquals(45.0, log.value!!, 0.0)
        assertEquals(clock.millis(), log.updatedAt.toEpochMilli())
    }

    @Test fun `a check-in record has no value`() = runTest {
        repo.save(1, day, null)
        assertNull(logs().single().value)
    }

    @Test fun `deleting removes only that day`() = runTest {
        repo.save(1, day, 10.0)
        repo.save(1, day.plusDays(1), 10.0)
        repo.delete(1, day)
        assertEquals(listOf(day.plusDays(1)), logs().map { it.date })
    }

    @Test fun `a value must be greater than zero and at most 100000`() = runTest {
        for ((bad, message) in listOf(0.0 to "数值要大于 0", -1.0 to "数值要大于 0", 100000.01 to "数值不能超过 100000")) {
            assertEquals(message, assertFailsWith<IllegalArgumentException> { repo.save(1, day, bad) }.message)
        }
        assertTrue(logs().isEmpty())
    }

    @Test fun `get returns the record of that day or null`() = runTest {
        repo.save(1, day, 10.0)
        assertEquals(10.0, repo.get(1, day)!!.value!!, 0.0)
        assertNull(repo.get(1, day.plusDays(1)))
    }
}
```

```kotlin
// …/test/…/data/repository/TaskRepositoryImplTest.kt
package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.testutil.MutableClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class TaskRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TaskRepository
    private val clock = MutableClock(Instant.parse("2026-12-19T08:00:00Z"))
    private val day = LocalDate.of(2026, 12, 19)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TaskRepositoryImpl(db.taskDao(), clock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `tasks are ordered by date then position`() = runTest {
        repo.add("A", day)
        repo.add("B", day)
        repo.add("C", day.plusDays(1))
        val tasks = repo.observeTasks().first()
        assertEquals(listOf("A", "B", "C"), tasks.map { it.title })
        assertEquals(listOf(0, 1, 0), tasks.map { it.position })
    }

    @Test fun `a new task continues the positions of its day`() = runTest {
        val first = repo.add("A", day)
        repo.add("B", day)
        repo.delete(first)
        assertEquals(2, repo.get(repo.add("C", day))!!.position)
    }

    @Test fun `setDone sets and clears the time`() = runTest {
        val id = repo.add("A", day, done = true)
        assertEquals(clock.millis(), repo.get(id)!!.doneAt!!.toEpochMilli())
        repo.setDone(id, false)
        assertNull(repo.get(id)!!.doneAt)
    }

    @Test fun `update changes the title and the date`() = runTest {
        val id = repo.add("A", day)
        repo.update(id, "改过的", day.plusDays(2))
        assertEquals("改过的", repo.get(id)!!.title)
        assertEquals(day.plusDays(2), repo.get(id)!!.date)
    }

    @Test fun `the title is 1 to 100 characters`() = runTest {
        assertEquals("任务标题不能为空", assertFailsWith<IllegalArgumentException> { repo.add("  ", day) }.message)
        assertEquals("任务标题最多 100 字", assertFailsWith<IllegalArgumentException> { repo.add("字".repeat(101), day) }.message)
        assertEquals(100, repo.get(repo.add("字".repeat(100), day))!!.title.length)
    }

    @Test fun `restore puts a deleted task back in its place`() = runTest {
        val id = repo.add("A", day)
        repo.add("B", day)
        val task = repo.get(id)!!
        repo.delete(id)
        assertNull(repo.get(id))
        repo.restore(task)
        assertEquals(task, repo.get(id))
        assertEquals(listOf("A", "B"), repo.observeTasks().first().map { it.title })
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.data.repository.*"`
Expected: FAILED，编译错误 `Unresolved reference: ProgressRepositoryImpl`。

- [ ] **Step 3: Implement `TaskDao`, the mappings, and the two repositories**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.data.repository.*"`
Expected: PASS（`PlanRepositoryImplTest` 11 个、`ProgressRepositoryImplTest` 5 个、`TaskRepositoryImplTest` 6 个用例）。

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/dailyprogress/app app/src/test/java/com/dailyprogress/app
git commit -m "feat(data): 执行记录与临时任务仓库"
```

---

### Task 10: 导航外壳、主题与依赖容器

底部四个入口（今日、计划、工作区、统计）能切换，每个入口右上角的设置图标能打开设置页。工作区和设置在本计划里是占位页。页面里暂时都是占位内容，真正的页面在第 11–16 个任务里逐个换掉。

**Files:**
- Create: `…/main/…/DailyProgressApp.kt`
- Create: `…/main/…/di/AppContainer.kt`
- Create: `…/main/…/ui/theme/Theme.kt`
- Create: `…/main/…/ui/navigation/Routes.kt`
- Create: `…/main/…/ui/navigation/AppNavHost.kt`（`AppShell`、`AppNavHost`、底部导航）
- Create: `…/main/…/ui/placeholder/PlaceholderScreen.kt`
- Modify: `…/main/…/MainActivity.kt`
- Modify: `app/src/main/AndroidManifest.xml`（`<application>` 加 `android:name=".DailyProgressApp"`）
- Delete: `…/test/…/MainActivityTest.kt`
- Test: `…/test/…/ArchitectureBoundaryTest.kt`
- Test: `…/test/…/ui/AppShellTest.kt`

**Interfaces:**
- Consumes: `AppDatabase`（Task 7），`PlanRepositoryImpl`、`ProgressRepositoryImpl`、`TaskRepositoryImpl`（Task 8、9）。
- Produces（后面的任务都靠这些）：

```kotlin
package com.dailyprogress.app.di

class AppContainer(val database: AppDatabase, val clock: Clock = Clock.systemDefaultZone()) {
    val planRepository: PlanRepository
    val progressRepository: ProgressRepository
    val taskRepository: TaskRepository
    // 后面的任务在这里加用例和 ViewModel 的创建函数，例如 fun todayViewModel(): TodayViewModel
}

package com.dailyprogress.app

class DailyProgressApp : Application() {
    val container: AppContainer      // 懒加载：AppContainer(Room.databaseBuilder(this, AppDatabase::class.java, "daily-progress.db").build())
}

package com.dailyprogress.app.ui.navigation

object Routes {
    const val TODAY = "today"
    const val PLANS = "plans"
    const val PLAN_NEW = "plans/edit"
    const val PLAN_EDIT = "plans/edit/{planId}"          // 参数 planId: Long
    const val PLAN_DETAIL = "plans/detail/{planId}"      // 参数 planId: Long
    const val STATS = "stats"
    const val WORKSPACE = "workspace"
    const val SETTINGS = "settings"
    fun planDetail(planId: Long): String                 // "plans/detail/$planId"
    fun planEdit(planId: Long): String                   // "plans/edit/$planId"
}

@Composable fun AppShell(container: AppContainer)
@Composable fun AppNavHost(navController: NavHostController, container: AppContainer, modifier: Modifier = Modifier)

package com.dailyprogress.app.ui.theme

@Composable fun DailyProgressTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)

package com.dailyprogress.app.ui.placeholder

@Composable fun PlaceholderScreen(title: String, text: String?, tag: String, onOpenSettings: (() -> Unit)? = null, onBack: (() -> Unit)? = null)
```

- 路由用字符串，不用类型安全路由：本模块不应用 kotlinx.serialization 插件（Task 1 的说明）。
- `ui` 可以 import `di.AppContainer`，用它取 ViewModel；`ui` 不能 import `data`。ViewModel 只拿用例，不拿仓库。
- `AppContainer` 暴露 `database` 和 `clock` 是为了测试：测试用 `AppContainer(内存数据库, MutableClock)` 造出来，再调用和正式代码一样的 `container.xxxViewModel()`。用例的字段在用到它们的任务里加（第 11 个任务加 `observeDay`、`recordProgress`、`manageTasks` 等），一律 `val`，由构造函数参数或 `database` 的 DAO 创建。
- ViewModel 的状态用 `stateIn(viewModelScope, SharingStarted.Eagerly, 初始值)`：ViewModel 随页面存活，不存在浪费；测试里不用先订阅。

- [ ] **Step 1: Write the failing tests**

```kotlin
// …/test/…/ArchitectureBoundaryTest.kt
package com.dailyprogress.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchitectureBoundaryTest {
    private val root = File("src/main/java/com/dailyprogress/app")

    private fun sources(pkg: String): List<File> {
        val files = File(root, pkg).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("$pkg 下没有源码: ${root.absolutePath}", files.isNotEmpty())
        return files
    }

    private fun imports(file: File): List<String> =
        file.readLines().filter { it.startsWith("import ") }.map { it.removePrefix("import ").trim().substringBefore(' ') }

    private fun forbidden(pkg: String, prefixes: List<String>): List<String> =
        sources(pkg).flatMap { file ->
            imports(file).filter { imp -> prefixes.any { imp == it || imp.startsWith("$it.") } }.map { "${file.name}: $it" }
        }

    @Test fun `ui does not depend on data`() {
        assertEquals(emptyList<String>(), forbidden("ui", listOf("com.dailyprogress.app.data")))
    }

    @Test fun `domain depends only on the standard library, java time, and coroutines`() {
        val allowed = listOf("kotlin.", "kotlinx.coroutines.", "java.", "javax.", "com.dailyprogress.app.domain.")
        val violations = sources("domain").flatMap { file ->
            imports(file).filter { imp -> allowed.none { imp.startsWith(it) } }.map { "${file.name}: $imp" }
        }
        assertEquals(emptyList<String>(), violations)
    }

    @Test fun `data does not depend on ui or di`() {
        assertEquals(emptyList<String>(), forbidden("data", listOf("com.dailyprogress.app.ui", "com.dailyprogress.app.di")))
    }
}
```

```kotlin
// …/test/…/ui/AppShellTest.kt
package com.dailyprogress.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class AppShellTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `the four tabs switch pages`() {
        compose.onNodeWithTag("page-today").assertIsDisplayed()
        compose.onNodeWithTag("tab-plans").performClick()
        compose.onNodeWithTag("page-plans").assertIsDisplayed()
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.onNodeWithTag("page-workspace").assertIsDisplayed()
        compose.onNodeWithTag("tab-stats").performClick()
        compose.onNodeWithTag("page-stats").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()
    }

    @Test fun `the settings icon opens the settings page without the tabs`() {
        compose.onNodeWithContentDescription("设置").performClick()
        compose.onNodeWithTag("page-settings").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ArchitectureBoundaryTest" --tests "com.dailyprogress.app.ui.AppShellTest"`
Expected: FAILED。`AppShellTest` 报找不到 `testTag = 'page-today'` 的节点；`ArchitectureBoundaryTest` 报 `ui 下没有源码`（`ui` 目录还不存在）。

- [ ] **Step 3: Implement the container, application, activity, theme, routes, navigation, and placeholders**

`di/AppContainer.kt`：

```kotlin
package com.dailyprogress.app.di

import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.repository.PlanRepositoryImpl
import com.dailyprogress.app.data.repository.ProgressRepositoryImpl
import com.dailyprogress.app.data.repository.TaskRepositoryImpl
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.repository.ProgressRepository
import com.dailyprogress.app.domain.repository.TaskRepository
import java.time.Clock

class AppContainer(val database: AppDatabase, val clock: Clock = Clock.systemDefaultZone()) {
    val planRepository: PlanRepository = PlanRepositoryImpl(database, clock)
    val progressRepository: ProgressRepository = ProgressRepositoryImpl(database.progressDao(), clock)
    val taskRepository: TaskRepository = TaskRepositoryImpl(database.taskDao(), clock)
}
```

`DailyProgressApp.kt`：

```kotlin
package com.dailyprogress.app

import android.app.Application
import androidx.room.Room
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.di.AppContainer

class DailyProgressApp : Application() {
    val container: AppContainer by lazy {
        AppContainer(Room.databaseBuilder(this, AppDatabase::class.java, "daily-progress.db").build())
    }
}
```

`MainActivity.kt`（替换第 1 个任务的占位内容）：

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as DailyProgressApp).container
        setContent { DailyProgressTheme { AppShell(container) } }
    }
}
```

`ui/theme/Theme.kt`：浅色 `primary = Color(0xFF2E6B5A)`、`onPrimary = Color.White`；深色 `primary = Color(0xFF8FD3BD)`、`onPrimary = Color(0xFF00382B)`；其余用 `lightColorScheme()` / `darkColorScheme()` 的默认值，不启用动态取色。`DailyProgressTheme` 按 `darkTheme` 选色板并套 `MaterialTheme`。深浅跟随系统（PRD 10）。

`ui/navigation/Routes.kt`：按 Interfaces 里的定义。

`ui/placeholder/PlaceholderScreen.kt`：`Scaffold(modifier = Modifier.testTag(tag), topBar = { TopAppBar(...) })`。顶栏标题是 `title`；`onBack != null` 时左侧放 `IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }`；`onOpenSettings != null` 时右侧放 `IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "设置") }`；`text != null` 时在内容区居中显示。`TopAppBar` 需要 `@OptIn(ExperimentalMaterial3Api::class)`。

`ui/navigation/AppNavHost.kt`：

```kotlin
private data class Tab(val route: String, val label: String, val icon: ImageVector, val tag: String)

private val tabs = listOf(
    Tab(Routes.TODAY, "今日", Icons.Filled.Home, "tab-today"),
    Tab(Routes.PLANS, "计划", Icons.AutoMirrored.Filled.List, "tab-plans"),
    Tab(Routes.WORKSPACE, "工作区", Icons.Filled.Edit, "tab-workspace"),
    Tab(Routes.STATS, "统计", Icons.Filled.DateRange, "tab-stats"),
)

@Composable
fun AppShell(container: AppContainer) {
    val navController = rememberNavController()
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    val showTabs = tabs.any { it.route == route }
    Scaffold(bottomBar = {
        if (showTabs) {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(Routes.TODAY) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag(tab.tag),
                    )
                }
            }
        }
    }) { padding -> AppNavHost(navController, container, Modifier.padding(padding)) }
}
```

图标都取自 `material-icons-core`（没有 extended 包）：Home、AutoMirrored.Filled.List、Edit、DateRange、Settings、AutoMirrored.Filled.ArrowBack。

`AppNavHost` 的每个目的地先用 `PlaceholderScreen`，注释写明由哪个任务替换：

| 路由 | 占位参数（title / text / tag） | 回调 | 替换它的任务 |
|---|---|---|---|
| `TODAY` | 今日 / null / `page-today` | `onOpenSettings` → `navigate(Routes.SETTINGS)` | 第 11 个 |
| `PLANS` | 计划 / null / `page-plans` | `onOpenSettings` | 第 12 个 |
| `PLAN_NEW` | 新建计划 / null / `page-plan-editor` | `onBack` → `popBackStack()` | 第 13 个 |
| `PLAN_EDIT` | 编辑计划 / null / `page-plan-editor` | `onBack` | 第 13 个 |
| `PLAN_DETAIL` | 计划详情 / null / `page-plan-detail` | `onBack` | 第 14 个 |
| `STATS` | 统计 / null / `page-stats` | `onOpenSettings` | 第 15 个 |
| `WORKSPACE` | 工作区 / 记录与成果将在后续版本提供。 / `page-workspace` | `onOpenSettings` | 计划（二） |
| `SETTINGS` | 设置 / AI 服务、数据与关于将在后续版本提供。 / `page-settings` | `onBack` | 计划（三） |

`PLAN_EDIT` 和 `PLAN_DETAIL` 用 `arguments = listOf(navArgument("planId") { type = NavType.LongType })` 声明参数。路由字符串互不冲突：`plans/edit` 是两段路径，`plans/edit/{planId}` 是三段，`plans/detail/{planId}` 也是三段但第二段不同，`plans/edit` 不会被 `{planId}` 规则吃掉。

- [ ] **Step 4: Run the two test classes to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ArchitectureBoundaryTest" --tests "com.dailyprogress.app.ui.AppShellTest"`
Expected: PASS（3 个和 2 个用例）。`AppShellTest` 第一次运行会从阿里云下载 Robolectric 的运行时包 `android-all-instrumented-17-robolectric-16653203-i7.jar`（约 237 MB），存到 `~/.m2/repository/org/robolectric/android-all-instrumented/…`，之后每次测试直接复用，不再下载。镜像慢的时候这一步可能要十几分钟，不是卡死。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过（`MainActivityTest` 已删），BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(ui): 导航外壳、主题与依赖容器"
```

---

### Task 11: 今日页

某一天该做的事和完成情况，打卡、记数值、补记、临时任务。对应 PRD 第 4 节。这一页的 `TodayViewModelTest` 同时钉住 Review Focus 第 1、3 条。

**Files:**
- Create: `…/main/…/domain/stats/ProgressValue.kt`
- Create: `…/main/…/domain/usecase/today/ObserveDay.kt`
- Create: `…/main/…/domain/usecase/today/RecordProgress.kt`
- Create: `…/main/…/domain/usecase/today/ManageTasks.kt`
- Create: `…/main/…/ui/components/EmptyState.kt`
- Create: `…/main/…/ui/components/CircleCheck.kt`
- Create: `…/main/…/ui/components/ValueSheet.kt`
- Create: `…/main/…/ui/components/DatePickerField.kt`
- Create: `…/main/…/ui/today/TodayViewModel.kt`
- Create: `…/main/…/ui/today/TodayScreen.kt`
- Create: `…/main/…/ui/today/TaskDialog.kt`
- Modify: `…/main/…/di/AppContainer.kt`（加用例和 `todayViewModel()`）
- Modify: `…/main/…/ui/navigation/AppNavHost.kt`（`TODAY` 换成 `TodayScreen`）
- Test: `…/test/…/testutil/MainDispatcherRule.kt`
- Test: `…/test/…/testutil/TestEnv.kt`
- Test: `…/test/…/domain/stats/ProgressValueTest.kt`
- Test: `…/test/…/ui/today/TodayViewModelTest.kt`
- Test: `…/test/…/ui/today/TodayScreenTest.kt`

**Interfaces:**
- Consumes: `StatsCalculator.dayStats`、`WeeklyGoal`（Task 4，本任务给 `WeeklyGoal` 加了 `todayRecorded`、`quota` 改为计划里的每周次数 N，见 Task 4 的接口）、`Formatting`（Task 6）、`ProgressRepository.get`（Task 9）、`TaskRepository.restore`（Task 9）、`AppContainer`、`Routes`（Task 10）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

sealed interface ProgressInput {
    data class Valid(val value: Double) : ProgressInput
    data class Invalid(val message: String) : ProgressInput
}

object ProgressValue {
    /** 解析数值输入框的文本；不合法时给出要显示在输入框下的提示 */
    fun parse(text: String, valueType: ValueType): ProgressInput
}

package com.dailyprogress.app.domain.usecase.today

data class DayData(val stats: DayStats, val histories: List<PlanHistory>, val tasks: List<Task>)

class ObserveDay(planRepository: PlanRepository, taskRepository: TaskRepository) {
    fun day(date: LocalDate, today: LocalDate): Flow<DayData>
}

class RecordProgress(progressRepository: ProgressRepository) {
    suspend fun toggleCheckIn(planId: Long, date: LocalDate): Result<Unit>                 // 有记录就清除，没有就打卡
    suspend fun saveText(planId: Long, date: LocalDate, text: String, valueType: ValueType): Result<Unit>
    suspend fun saveNumber(planId: Long, date: LocalDate, value: Double): Result<Unit>
    suspend fun clear(planId: Long, date: LocalDate): Result<Unit>
}

class ManageTasks(taskRepository: TaskRepository) {
    suspend fun add(title: String, date: LocalDate): Result<Long>
    suspend fun update(taskId: Long, title: String, date: LocalDate): Result<Unit>
    suspend fun setDone(taskId: Long, done: Boolean, today: LocalDate): Result<Unit>
    suspend fun delete(taskId: Long): Result<Unit>
    suspend fun restore(task: Task): Result<Unit>
}

package com.dailyprogress.app.ui.components

data class ValueSheetState(val planId: Long, val date: LocalDate, val title: String, val valueType: ValueType, val unit: String, val target: Double?, val hasRecord: Boolean, val input: String, val error: String?)
@Composable fun ValueSheet(state: ValueSheetState, onInput: (String) -> Unit, onSave: () -> Unit, onQuick: (Double) -> Unit, onFillTarget: () -> Unit, onClear: () -> Unit, onDismiss: () -> Unit)
@Composable fun ValueSheetContent(state: ValueSheetState, onInput: (String) -> Unit, onSave: () -> Unit, onQuick: (Double) -> Unit, onFillTarget: () -> Unit, onClear: () -> Unit)
@Composable fun EmptyState(text: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier)
@Composable fun CircleCheck(state: ItemState?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier)
@Composable fun DatePickerField(label: String, date: LocalDate?, onChange: (LocalDate?) -> Unit, modifier: Modifier = Modifier, clearable: Boolean = false)

package com.dailyprogress.app.ui.today

data class TaskFormState(val taskId: Long?, val title: String, val date: LocalDate, val error: String?)

class TodayViewModel(observeDay: ObserveDay, recordProgress: RecordProgress, manageTasks: ManageTasks, clock: Clock) : ViewModel()
```

- **Task 4 的改动**（在 Task 4 的代码上直接改）：`WeeklyGoal` 改为 `WeeklyGoal(planId, title, valueType, unit, targetValue, quota, doneThisWeek, todayValue, todayRecorded)`。`quota` 是计划里的每周次数 N，不折算；`todayValue` 是 `date` 这一天的记录值（仅打卡的记录、没有记录都是 null）；`todayRecorded` 是 `date` 这一天有没有记录。Task 4 的 `DayStatsTest` 里对应地改：`WeeklyGoal(1, "计划", ValueType.NONE, null, null, 3, 0, null, false)`；`a weekly goal keeps counting past the quota and shows today's value` 加 `assertTrue(goal.todayRecorded)`；`a weekly times plan is a weekly goal and not a due item` 加 `assertFalse(none.weeklyGoals.single().todayRecorded)` 和 `assertFalse(twice.weeklyGoals.single().todayRecorded)`。
- `ProgressValue.parse`：去掉首尾空白；`toDoubleOrNull()` 为 null 或不是有限数（NaN、Infinity）→ `Invalid("请输入数字")`；不大于 0 → `Invalid("数值要大于 0")`；超过 100000 → `Invalid("数值不能超过 100000")`；数量类小数超过两位（`abs(v * 100 - round(v * 100)) > 1e-6`）→ `Invalid("最多两位小数")`；时长类不是整数（`abs(v - round(v)) > 1e-6`）→ `Invalid("时长请填整数分钟")`；否则 `Valid(v)`。只接收小数点是“.”的写法（“1,5”算格式不对）。
- 用例：仓库抛出的 `IllegalArgumentException` 都在用例里用 `runCatching` 变成失败的 `Result`，消息原样保留。`RecordProgress.saveText` 先调 `ProgressValue.parse`，`Invalid` 时返回 `Result.failure(IllegalArgumentException(message))`。`ManageTasks.setDone` 在 `done` 为 true 且任务日期晚于 `today` 时返回 `Result.failure(IllegalArgumentException("还没到这一天，暂时不能完成"))`；任务不存在时失败消息是 `"任务不存在"`。
- `AppContainer` 加：`val observeDay = ObserveDay(planRepository, taskRepository)`、`val recordProgress = RecordProgress(progressRepository)`、`val manageTasks = ManageTasks(taskRepository)`、`fun todayViewModel(): TodayViewModel = TodayViewModel(observeDay, recordProgress, manageTasks, clock)`。

`TodayViewModel` 的状态和操作：

```kotlin
data class TodayItem(
    val kind: ItemKind, val refId: Long, val title: String,
    val subtitle: String,          // 见下
    val state: ItemState?,         // 未来日期为 null
    val recorded: Boolean,         // state 是 DONE 或 PARTIAL
    val value: Double?,            // 计划在这一天的记录值；仅打卡、任务、没有记录为 null
)
data class WeeklyItem(
    val planId: Long, val title: String,
    val progressText: String,      // “本周 2/3”；达到后 “本周 3/3 · 已达成”
    val todayText: String?,        // 这一天有记录时：“今天已记”（仅打卡）、“今天 30/50 个”（有目标）、“今天 10 个”（无目标）；没有记录为 null
    val state: ItemState?,         // 仅打卡且有记录是 DONE；有目标：记录值达到目标 DONE，否则 PARTIAL；无目标且有记录 DONE；没有记录 null
)
data class TodayUiState(
    val date: LocalDate, val today: LocalDate,
    val dayTitle: String,          // Formatting.dayTitle(date, today)
    val isToday: Boolean, val isFuture: Boolean,
    val summary: String,           // “3/5 已完成”（当日清单的 done/due）；当日清单为空时是 ""
    val items: List<TodayItem>, val weeklyGoals: List<WeeklyItem>,
    val sheet: ValueSheetState?, val taskForm: TaskFormState?, val undoTask: Task?,
)

class TodayViewModel(...) : ViewModel() {
    val uiState: StateFlow<TodayUiState>
    fun refreshToday()                       // 重读时钟；选中的是旧“今天”时跟到新“今天”，选的是别的日期则不动
    fun previousDay(); fun nextDay(); fun goToToday()
    fun onItemClick(item: TodayItem)         // 未来日期不响应且不弹弹层；任务：切换完成；仅打卡计划：切换打卡；数量或时长计划：打开数值弹层
    fun onWeeklyClick(goal: WeeklyItem)      // 同上，记录的日期是选中的日期
    fun openSheet(planId: Long)              // 日期是选中的日期
    fun onSheetInput(text: String)           // 更新输入并清掉 error
    fun onSheetSave()                        // 保存成功关闭弹层，失败把消息写进 sheet.error
    fun onSheetQuick(minutes: Double)        // 15、30、45、60 分钟快捷按钮：直接按该数值保存并关闭
    fun onSheetFillTarget()                  // 按 sheet.target 保存并关闭
    fun onSheetClear()                       // 清除这一天的记录并关闭弹层
    fun onSheetDismiss()
    fun openAddTask()                        // 日期默认是选中的日期
    fun openEditTask(item: TodayItem)
    fun onTaskTitleChange(text: String)      // 同时清掉 error
    fun onTaskDateChange(date: LocalDate)
    fun saveTask()                           // 失败（标题不合法）时把消息写进 taskForm.error；成功关闭
    fun dismissTaskForm()
    fun deleteTask(item: TodayItem)          // 删除，并把删掉的任务放进 undoTask
    fun undoDelete()                         // 恢复 undoTask 指向的任务并清掉它
    fun clearUndo()
}
```

- `TodayItem.subtitle`：仅打卡是 `""`；任务也是 `""`。数量或时长、没有目标：有记录是 `"已记 " + Formatting.value(value, displayUnit)`，没有记录是 `""`。有目标：有记录是 `Formatting.number(value) + "/" + Formatting.value(target, displayUnit)`（如“30/50 个”），没有记录是 `Formatting.value(target, displayUnit)`（如“50 个”）。`displayUnit` 是 `valueType.displayUnit(config.unit)`。
- 弹层打开时 `input` 预填已有数值：`Formatting.number(value)`；仅打卡记录或没有记录是 `""`。`hasRecord` 是这一天有没有记录（仅打卡记录也算）。
- ViewModel 内部：`_today`、`_date`、`_data: MutableStateFlow<DayData?>`、`_overlay: MutableStateFlow<Overlay>`（同时装 `sheet`、`form`、`undo`）；`init` 里 `viewModelScope.launch { _date.flatMapLatest { date -> _today.flatMapLatest { today -> observeDay.day(date, today) } }.collect { _data.value = it } }`；`uiState = combine(_data, _date, _today, _overlay) { … }.stateIn(viewModelScope, SharingStarted.Eagerly, …)`。写操作都放在 `viewModelScope.launch { … }` 里，失败结果写回对应字段。
- `AppNavHost` 的 `TODAY`：`val vm: TodayViewModel = viewModel(factory = viewModelFactory { initializer { container.todayViewModel() } })`；`TodayScreen(vm, onOpenSettings = { navController.navigate(Routes.SETTINGS) }, onNewPlan = { navController.navigate(Routes.PLAN_NEW) })`。
- `TodayScreen`：`val state by viewModel.uiState.collectAsStateWithLifecycle()`；`LifecycleResumeEffect(Unit) { viewModel.refreshToday(); onPauseOrDispose { } }`；把回调装进 `TodayActions` 交给 `TodayContent`。

界面（`TodayContent(state: TodayUiState, actions: TodayActions)`，`TodayActions` 是全是回调的数据类，每项默认 `{}`）：

- 根 `Scaffold` 带 `Modifier.testTag("page-today")`。顶栏 `TopAppBar`：标题是一个 `Row`：`IconButton`（`Icons.AutoMirrored.Filled.ArrowBack`，`contentDescription = "前一天"`）、`Text(state.dayTitle)`、`IconButton`（`Icons.AutoMirrored.Filled.ArrowForward`，`contentDescription = "后一天"`）；右侧动作是 `Icons.Filled.Add`（“添加临时任务”）和 `Icons.Filled.Settings`（“设置”）。
- 不在今天时，顶栏下显示 `TextButton("回到今天")`，`testTag("back-to-today")`。
- 当日清单为空且没有本周目标时显示 `EmptyState("这一天没有要做的事。", "新建计划", …)`。否则用 `LazyColumn`：先一行 `Text(state.summary)`（`testTag("today-summary")`），再是条目行，再是 `"本周目标"` 标题和本周目标行。
- 条目行 `TodayItemRow(item, enabled, onClick)`：左边 `CircleCheck(item.state, enabled, onClick, Modifier.testTag("check-" + kind.name.lowercase() + "-" + refId))`，右边标题和副标题；`state == DONE` 时标题用 `onSurfaceVariant`（弱化）。本周目标行 `WeeklyGoalRow` 同样有 `CircleCheck`（`testTag("check-weekly-" + planId)`），文字是标题、`progressText`、`todayText`（非 null 时）。
- `CircleCheck`：`IconToggleButton(checked = state == DONE || state == PARTIAL, …)`。DONE 画 `Icons.Filled.CheckCircle`（着色 `primary`，`contentDescription = "已完成"`）；PARTIAL 画一个 24.dp 的 `primary` 色圆环加 12.dp 实心圆点；其余（null、MISSED）画 24.dp 的 `outline` 色圆环。未完成不使用红色。
- `state.undoTask != null` 时，内容区底部显示一条 `Row`（`testTag("undo-bar")`）：`Text("已删除“" + title + "”")`、`TextButton("撤销")`（`testTag("undo-button")`）、`TextButton("关闭")`。
- `state.sheet != null` 时显示 `ValueSheet`；`state.taskForm != null` 时显示 `TaskDialog`。

`ValueSheet`：`ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { ValueSheetContent(…) }`。`ValueSheetContent` 是一个 `Column`（`fillMaxWidth`，内边距 16.dp，`navigationBarsPadding()`、`imePadding()`）：标题；`OutlinedTextField`（`testTag("value-input")`，`singleLine`，`isError = error != null`，键盘类型：时长为 `KeyboardType.Number`，数量为 `KeyboardType.Decimal`）；`error != null` 时下方 `Text(error, color = error)`（`testTag("value-error")`）；时长的四个快捷按钮 `OutlinedButton`：`"15 分钟"`…`"60 分钟"`（`testTag("value-quick-15")` 等）；按钮行：`Button("保存")`（`testTag("value-save")`）、`target != null` 时 `OutlinedButton("记满目标")`（`testTag("value-fill")`）、`hasRecord` 时 `TextButton("清除")`（`testTag("value-clear")`）。

`TaskDialog(state, onTitleChange, onDateChange, onSave, onDismiss)`：`AlertDialog`（`Modifier.testTag("task-dialog")`）。标题：`taskId == null` 时“添加临时任务”，否则“编辑临时任务”。内容是：`OutlinedTextField`（`label = Text("任务标题")`，`singleLine`，`isError`，`testTag("task-title")`）；`error != null` 时下方 `Text(error, color = error)`（`testTag("task-error")`）；`DatePickerField("日期", state.date, onDateChange)`。确认按钮“保存”（`testTag("task-save")`），取消按钮“取消”。

`DatePickerField`：一行里一个 `TextButton`（`testTag("date-field")`，文字是 `label + "：未设置"` 或 `label + "：" + Formatting.dateLabel(date)`），`clearable` 且 `date != null` 时另有 `TextButton("清除")`（`testTag("date-clear")`）。点日期按钮弹出 `DatePickerDialog`（Material 3 `DatePicker`），`initialSelectedDateMillis` 是 `(date ?: 今天)` 当天 UTC 零点的毫秒数；确定（`testTag("date-confirm")`）时把 `selectedDateMillis` 用 `Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()` 转成日期回调 `onChange`。`DatePickerField` 和 `DatePickerDialog` 需要 `@OptIn(ExperimentalMaterial3Api::class)`。

- [ ] **Step 1: Write the failing tests**

`testutil/MainDispatcherRule.kt`：

```kotlin
package com.dailyprogress.app.testutil

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    val dispatcher: TestDispatcher = StandardTestDispatcher()
    override fun starting(description: Description) { Dispatchers.setMain(dispatcher) }
    override fun finished(description: Description) { Dispatchers.resetMain() }
}
```

`testutil/TestEnv.kt`：

```kotlin
package com.dailyprogress.app.testutil

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.di.AppContainer
import java.time.Clock
import java.util.concurrent.Executor

/** 内存数据库 + 注入的时钟。Room 的查询和事务都在调用线程直接执行，测试里好断言。 */
fun createTestContainer(clock: Clock): AppContainer {
    val direct = Executor { it.run() }
    val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(direct)
        .setTransactionExecutor(direct)
        .build()
    return AppContainer(db, clock)
}
```

`domain/stats/ProgressValueTest.kt`：

```kotlin
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.ValueType
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressValueTest {
    private fun parse(text: String, type: ValueType = ValueType.COUNT) = ProgressValue.parse(text, type)

    @Test fun `a valid number gives its value`() {
        assertEquals(ProgressInput.Valid(50.0), parse("50"))
        assertEquals(ProgressInput.Valid(12.5), parse(" 12.5 "))
        assertEquals(ProgressInput.Valid(100000.0), parse("100000"))
        assertEquals(ProgressInput.Valid(30.0), parse("30", ValueType.DURATION))
    }

    @Test fun `blank or non-numeric text is rejected`() {
        for (text in listOf("", "  ", "abc", "12.3.4", "NaN", "Infinity", "1,5")) assertEquals(text, ProgressInput.Invalid("请输入数字"), parse(text))
    }

    @Test fun `zero and negative numbers are rejected`() {
        assertEquals(ProgressInput.Invalid("数值要大于 0"), parse("0"))
        assertEquals(ProgressInput.Invalid("数值要大于 0"), parse("-3"))
        assertEquals(ProgressInput.Invalid("数值要大于 0"), parse("0.0", ValueType.DURATION))
    }

    @Test fun `values above 100000 are rejected`() {
        assertEquals(ProgressInput.Invalid("数值不能超过 100000"), parse("100000.01"))
        assertEquals(ProgressInput.Invalid("数值不能超过 100000"), parse("999999", ValueType.DURATION))
    }

    @Test fun `a count has at most two decimals`() {
        assertEquals(ProgressInput.Invalid("最多两位小数"), parse("1.234"))
        assertEquals(ProgressInput.Valid(1.23), parse("1.23"))
        assertEquals(ProgressInput.Valid(1.23), parse("1.230"))
    }

    @Test fun `a duration is whole minutes`() {
        assertEquals(ProgressInput.Invalid("时长请填整数分钟"), parse("30.5", ValueType.DURATION))
        assertEquals(ProgressInput.Valid(45.0), parse("45", ValueType.DURATION))
    }
}
```

`ui/today/TodayViewModelTest.kt`：

```kotlin
package com.dailyprogress.app.ui.today

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.d
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class TodayViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))   // 上海 12-19 10:00，周六
    private lateinit var container: AppContainer
    private lateinit var vm: TodayViewModel

    @Before fun setUp() {
        container = createTestContainer(clock)
        vm = container.todayViewModel()
    }
    @After fun tearDown() { container.database.close() }

    private val today = d("2026-12-19")
    private fun state() = vm.uiState.value
    private fun count50(title: String = "背单词") = PlanInput(title, ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)

    @Test fun `the list shows due plans then tasks with states`() = runTest(main.dispatcher) {
        container.planRepository.create(count50(), today)
        container.planRepository.create(PlanInput("跑步", ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.TUESDAY), valueType = ValueType.NONE), today)
        container.planRepository.create(PlanInput("健身", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.NONE), today)
        container.taskRepository.add("取快递", today)
        advanceUntilIdle()

        val s = state()
        assertEquals(today, s.today)
        assertEquals("今天 · 12月19日 周六", s.dayTitle)
        assertEquals(listOf("背单词", "取快递"), s.items.map { it.title })
        assertEquals(listOf("50 个", ""), s.items.map { it.subtitle })
        assertEquals(listOf(ItemState.MISSED, ItemState.MISSED), s.items.map { it.state })
        assertEquals("0/2 已完成", s.summary)
        assertEquals(listOf("健身"), s.weeklyGoals.map { it.title })
        assertEquals("本周 0/3", s.weeklyGoals.single().progressText)
        assertNull(s.weeklyGoals.single().todayText)
    }

    @Test fun `checking in a check-in plan toggles the record`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), today)
        advanceUntilIdle()
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.DONE, state().items.single().state)
        assertTrue(state().items.single().recorded)
        assertEquals("1/1 已完成", state().summary)
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.MISSED, state().items.single().state)
        assertNull(container.progressRepository.get(id, today))
    }

    @Test fun `a count plan is recorded through the value sheet`() = runTest(main.dispatcher) {
        container.planRepository.create(count50(), today)
        advanceUntilIdle()

        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals("", state().sheet!!.input)
        assertEquals(ValueType.COUNT, state().sheet!!.valueType)
        vm.onSheetInput("30"); vm.onSheetSave(); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals(ItemState.PARTIAL, state().items.single().state)
        assertEquals("30/50 个", state().items.single().subtitle)

        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals("30", state().sheet!!.input)
        assertTrue(state().sheet!!.hasRecord)
        vm.onSheetFillTarget(); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals(ItemState.DONE, state().items.single().state)
        assertEquals("50/50 个", state().items.single().subtitle)

        vm.onItemClick(state().items.single()); advanceUntilIdle()
        vm.onSheetClear(); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals(ItemState.MISSED, state().items.single().state)
    }

    @Test fun `an invalid value shows the message under the field and saves nothing`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50(), today)
        advanceUntilIdle()
        vm.openSheet(id); advanceUntilIdle()
        val cases = listOf("abc" to "请输入数字", "0" to "数值要大于 0", "-5" to "数值要大于 0", "100000.5" to "数值不能超过 100000", "1.234" to "最多两位小数")
        for ((text, message) in cases) {
            vm.onSheetInput(text); vm.onSheetSave(); advanceUntilIdle()
            assertEquals(text, message, state().sheet?.error)
        }
        assertNull(container.progressRepository.get(id, today))
    }

    @Test fun `a duration plan can use quick buttons and go past the target`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("阅读", ScheduleType.DAILY, valueType = ValueType.DURATION, targetValue = 30.0), today)
        advanceUntilIdle()
        vm.openSheet(id); advanceUntilIdle()
        vm.onSheetQuick(15.0); advanceUntilIdle()
        assertNull(state().sheet)
        assertEquals("15/30 分钟", state().items.single().subtitle)
        assertEquals(ItemState.PARTIAL, state().items.single().state)
        vm.openSheet(id); advanceUntilIdle()
        vm.onSheetInput("45"); vm.onSheetSave(); advanceUntilIdle()
        assertEquals("45/30 分钟", state().items.single().subtitle)
        assertEquals(ItemState.DONE, state().items.single().state)
    }

    @Test fun `a weekly goal is recorded on the selected day and keeps counting past the quota`() = runTest(main.dispatcher) {
        container.planRepository.create(PlanInput("健身", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.NONE), d("2026-12-14"))
        advanceUntilIdle()
        vm.onWeeklyClick(state().weeklyGoals.single()); advanceUntilIdle()
        assertEquals("本周 1/3", state().weeklyGoals.single().progressText)
        assertEquals("今天已记", state().weeklyGoals.single().todayText)
        assertEquals(ItemState.DONE, state().weeklyGoals.single().state)
        for (expected in listOf("本周 2/3", "本周 3/3 · 已达成", "本周 4/3 · 已达成")) {
            vm.previousDay(); advanceUntilIdle()
            vm.onWeeklyClick(state().weeklyGoals.single()); advanceUntilIdle()
            assertEquals(expected, state().weeklyGoals.single().progressText)
        }
    }

    @Test fun `the day arrows switch dates and future days are read-only`() = runTest(main.dispatcher) {
        container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), today)
        advanceUntilIdle()
        vm.previousDay(); advanceUntilIdle()
        assertEquals("12月18日 周五", state().dayTitle)
        assertFalse(state().isToday)
        vm.onItemClick(state().items.single()); advanceUntilIdle()      // 补记
        assertEquals(ItemState.DONE, state().items.single().state)
        vm.goToToday(); advanceUntilIdle()
        assertEquals("今天 · 12月19日 周六", state().dayTitle)
        vm.nextDay(); advanceUntilIdle()
        assertTrue(state().isFuture)
        assertNull(state().items.single().state)
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertNull(state().items.single().state)
    }

    @Test fun `midnight rollover moves today and the selected date forward when viewing today`() = runTest(main.dispatcher) {
        advanceUntilIdle()
        clock.advance(Duration.ofHours(14))                              // 上海 12-20 00:00
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), state().today)
        assertEquals(d("2026-12-20"), state().date)
        assertEquals("今天 · 12月20日 周日", state().dayTitle)
        assertTrue(state().isToday)
    }

    @Test fun `midnight rollover keeps a past date the user was viewing`() = runTest(main.dispatcher) {
        vm.previousDay(); advanceUntilIdle()
        clock.advance(Duration.ofHours(14))
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), state().today)
        assertEquals(d("2026-12-18"), state().date)
        assertEquals("12月18日 周五", state().dayTitle)
    }

    @Test fun `tasks can be added, completed, edited, and deleted with undo`() = runTest(main.dispatcher) {
        container.taskRepository.add("取快递", today)
        advanceUntilIdle()
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.DONE, state().items.single().state)
        vm.onItemClick(state().items.single()); advanceUntilIdle()
        assertEquals(ItemState.MISSED, state().items.single().state)

        vm.openAddTask(); advanceUntilIdle()
        assertEquals(today, state().taskForm!!.date)
        vm.onTaskTitleChange("   "); vm.onTaskSave(); advanceUntilIdle()
        assertEquals("任务标题不能为空", state().taskForm!!.error)
        vm.onTaskTitleChange("买牛奶"); vm.onTaskDateChange(d("2026-12-21")); vm.onTaskSave(); advanceUntilIdle()
        assertNull(state().taskForm)

        vm.nextDay(); vm.nextDay(); advanceUntilIdle()
        assertEquals("买牛奶", state().items.last().title)
        assertNull(state().items.last().state)
        vm.onItemClick(state().items.last()); advanceUntilIdle()
        assertNull(state().items.last().state)                            // 未来日期不能勾选
        vm.goToToday(); advanceUntilIdle()

        vm.deleteTask(state().items.single()); advanceUntilIdle()
        assertEquals("取快递", state().undoTask!!.title)
        assertTrue(state().items.isEmpty())
        vm.undoDelete(); advanceUntilIdle()
        assertNull(state().undoTask)
        assertEquals("取快递", state().items.single().title)

        vm.openEditTask(state().items.single()); advanceUntilIdle()
        assertEquals("取快递", state().taskForm!!.title)
        vm.onTaskTitleChange("取快递（改）"); vm.onTaskSave(); advanceUntilIdle()
        assertEquals("取快递（改）", state().items.single().title)
    }

    @Test fun `a day with nothing to do has an empty list`() = runTest(main.dispatcher) {
        advanceUntilIdle()
        assertTrue(state().items.isEmpty())
        assertTrue(state().weeklyGoals.isEmpty())
        assertEquals("", state().summary)
    }
}
```

`ui/today/TodayScreenTest.kt`：

```kotlin
package com.dailyprogress.app.ui.today

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.dailyprogress.app.domain.model.ItemKind
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.testutil.d
import com.dailyprogress.app.ui.components.ValueSheetContent
import com.dailyprogress.app.ui.components.ValueSheetState
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayScreenTest {
    @get:Rule val compose = createComposeRule()

    private val day = d("2026-12-19")
    private fun item(title: String, state: ItemState?, subtitle: String = "", refId: Long = 1) =
        TodayItem(ItemKind.PLAN, refId, title, subtitle, state, state == ItemState.DONE || state == ItemState.PARTIAL, null)
    private fun state(items: List<TodayItem>, weekly: List<WeeklyItem> = emptyList(), isFuture: Boolean = false) =
        TodayUiState(date = day, today = day, dayTitle = "今天 · 12月19日 周六", isToday = true, isFuture = isFuture,
            summary = if (items.isEmpty() && weekly.isEmpty()) "" else "1/2 已完成", items = items, weeklyGoals = weekly,
            sheet = null, taskForm = null, undoTask = null)

    @Test fun `items and weekly goals are shown with their states`() {
        val s = state(listOf(item("背单词", ItemState.PARTIAL, "30/50 个"), item("早起", ItemState.DONE, refId = 2)),
            listOf(WeeklyItem(3, "健身", "本周 2/3", "今天已记", ItemState.DONE)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions()) } }
        compose.onNodeWithText("今天 · 12月19日 周六").assertIsDisplayed()
        compose.onNodeWithText("1/2 已完成").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("30/50 个").assertIsDisplayed()
        compose.onNodeWithText("本周目标").assertIsDisplayed()
        compose.onNodeWithText("本周 2/3").assertIsDisplayed()
        compose.onNodeWithText("今天已记").assertIsDisplayed()
    }

    @Test fun `clicking an item and a weekly goal calls back`() {
        var clicked: TodayItem? = null
        var weekly: WeeklyItem? = null
        val s = state(listOf(item("早起", ItemState.MISSED)), listOf(WeeklyItem(3, "健身", "本周 0/3", null, null)))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onItemClick = { clicked = it }, onWeeklyClick = { weekly = it })) } }
        compose.onNodeWithTag("check-plan-1").performClick()
        assertEquals("早起", clicked?.title)
        compose.onNodeWithTag("check-weekly-3").performClick()
        assertEquals("健身", weekly?.title)
        compose.onNodeWithTag("undo-bar").assertDoesNotExist()
    }

    @Test fun `an empty day shows the empty state and the new plan button`() {
        var newPlan = 0
        compose.setContent { DailyProgressTheme { TodayContent(state(emptyList()), TodayActions(onNewPlan = { newPlan++ })) } }
        compose.onNodeWithText("这一天没有要做的事。").assertIsDisplayed()
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, newPlan)
    }

    @Test fun `a future day disables the check circles`() {
        compose.setContent { DailyProgressTheme { TodayContent(state(listOf(item("背单词", null)), isFuture = true), TodayActions()) } }
        compose.onNodeWithTag("check-plan-1").assertIsNotEnabled()
    }

    @Test fun `the undo bar shows the deleted task and calls back`() {
        var undone = 0
        val s = state(emptyList()).copy(undoTask = com.dailyprogress.app.domain.model.Task(5, "取快递", day, null, day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), 0))
        compose.setContent { DailyProgressTheme { TodayContent(s, TodayActions(onUndoDelete = { undone++ })) } }
        compose.onNodeWithText("已删除“取快递”").assertIsDisplayed()
        compose.onNodeWithTag("undo-button").performClick()
        assertEquals(1, undone)
    }

    @Test fun `the value sheet shows the input, the error, and the buttons`() {
        var saved = 0; var filled = 0; var cleared = 0
        val sheet = ValueSheetState(1, day, "背单词", ValueType.COUNT, "个", 50.0, hasRecord = true, input = "0", error = "数值要大于 0")
        compose.setContent { DailyProgressTheme { ValueSheetContent(sheet, onInput = {}, onSave = { saved++ }, onQuick = {}, onFillTarget = { filled++ }, onClear = { cleared++ }) } }
        compose.onNodeWithTag("value-input").assertIsDisplayed()
        compose.onNodeWithText("数值要大于 0").assertIsDisplayed()
        compose.onNodeWithTag("value-fill").performClick()
        compose.onNodeWithTag("value-clear").performClick()
        compose.onNodeWithTag("value-save").performClick()
        assertEquals(1, filled); assertEquals(1, cleared); assertEquals(1, saved)
    }

    @Test fun `a duration sheet has the four quick buttons and no fill button without a target`() {
        val quick = mutableListOf<Double>()
        val sheet = ValueSheetState(2, day, "阅读", ValueType.DURATION, "分钟", target = null, hasRecord = false, input = "", error = null)
        compose.setContent { DailyProgressTheme { ValueSheetContent(sheet, onInput = {}, onSave = {}, onQuick = { quick += it }, onFillTarget = {}, onClear = {}) } }
        for (m in listOf(15, 30, 45, 60)) compose.onNodeWithTag("value-quick-$m").performClick()
        assertEquals(listOf(15.0, 30.0, 45.0, 60.0), quick)
        compose.onNodeWithTag("value-fill").assertDoesNotExist()
        compose.onNodeWithTag("value-clear").assertDoesNotExist()
    }

    @Test fun `the task dialog shows the title, the error, and passes input and save back`() {
        var saved = 0
        var typed = ""
        compose.setContent { DailyProgressTheme { TaskDialog(TaskFormState(null, "", day, "任务标题不能为空"), onTitleChange = { typed = it }, onDateChange = {}, onSave = { saved++ }, onDismiss = {}) } }
        compose.onNodeWithText("添加临时任务").assertIsDisplayed()
        compose.onNodeWithText("任务标题不能为空").assertIsDisplayed()
        compose.onNodeWithTag("task-title").performTextInput("买牛奶")
        assertEquals("买牛奶", typed)
        compose.onNodeWithTag("task-save").performClick()
        assertEquals(1, saved)
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.ProgressValueTest" --tests "com.dailyprogress.app.ui.today.*"`
Expected: FAILED，编译错误 `Unresolved reference: ProgressValue`、`TodayViewModel` 等。

- [ ] **Step 3: Implement the domain pieces, then the components, then the ViewModel and the screen**

按 Interfaces 和上面的说明写。`ObserveDay.day` 用 `combine(planRepository.observeHistories(), taskRepository.observeTasks())`。

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.ProgressValueTest" --tests "com.dailyprogress.app.ui.today.*" --tests "com.dailyprogress.app.domain.stats.DayStatsTest"`
Expected: PASS（`ProgressValueTest` 6 个、`TodayViewModelTest` 11 个、`TodayScreenTest` 8 个用例；`DayStatsTest` 按 Task 4 的改动仍然通过）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL（`ArchitectureBoundaryTest` 也要过：`ui` 不 import `data`）。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(today): 今日页：打卡、记数值、本周目标与临时任务"
```

---

### Task 12: 计划列表

进行中、已暂停、已结束三段的列表，每行的排期摘要、本周进度、阶段进度，右下角“新建”。对应 PRD 3.4。`ObservePlanListTest` 和 `PlanListViewModelTest` 钉住 Review Focus 第 1 条里计划列表这一半。

**Files:**
- Modify: `…/main/…/domain/stats/StatsModels.kt`（Task 4 的文件，加 `WeekProgress`）
- Modify: `…/main/…/domain/stats/StatsCalculator.kt`（Task 5 的文件，加 `weekProgress`）
- Modify: `…/main/…/domain/stats/Formatting.kt`（Task 6 的文件，加 `weekProgress`、`stage`、常量 `WEEK_PROGRESS_INACTIVE`）
- Create: `…/main/…/domain/usecase/plan/ObservePlanList.kt`
- Create: `…/main/…/ui/plans/PlanListViewModel.kt`
- Create: `…/main/…/ui/plans/PlanListScreen.kt`
- Modify: `…/main/…/di/AppContainer.kt`（加 `observePlanList`、`planListViewModel()`）
- Modify: `…/main/…/ui/navigation/AppNavHost.kt`（`PLANS` 换成 `PlanListScreen`）
- Test: `…/test/…/domain/stats/WeekProgressTest.kt`
- Modify: `…/test/…/domain/stats/FormattingTest.kt`（加一个测试方法）
- Test: `…/test/…/domain/usecase/plan/ObservePlanListTest.kt`
- Test: `…/test/…/ui/plans/PlanListViewModelTest.kt`
- Test: `…/test/…/ui/plans/PlanListScreenTest.kt`

**Interfaces:**
- Consumes: `PlanRepository.setStatus`、`create`（Task 8），`ProgressRepository.save`（Task 9），`StatsCalculator.periodStats`（Task 5），`Formatting.scheduleSummary`（Task 6），`TestEnv`、`MutableClock`（Task 11、8）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

data class WeekProgress(val done: Int, val due: Int)

object StatsCalculator {
    /** 计划列表和详情用的“本周进度”：done 是本周已记的次数，due 是本周到今天的应做数（每周 N 次就是 N）。今天不进行中时是 WeekProgress(0, 0) */
    fun weekProgress(history: PlanHistory, today: LocalDate): WeekProgress
}

object Formatting {
    const val WEEK_PROGRESS_INACTIVE: String = "本周不计入"
    fun weekProgress(done: Int, due: Int, active: Boolean): String     // active 为 false 时是 WEEK_PROGRESS_INACTIVE；否则 “本周 已记 1/3”
    fun stage(progress: Double): String                                // “阶段 45%”，四舍五入到整数百分比
}

package com.dailyprogress.app.domain.usecase.plan

data class PlanRow(val id: Long, val title: String, val scheduleSummary: String, val weekProgress: String, val stage: String?)
data class PlanListData(val active: List<PlanRow>, val paused: List<PlanRow>, val ended: List<PlanRow>)

class ObservePlanList(planRepository: PlanRepository) {
    fun observe(today: Flow<LocalDate>): Flow<PlanListData>
    fun build(histories: List<PlanHistory>, today: LocalDate): PlanListData        // 纯函数
}

package com.dailyprogress.app.ui.plans

data class PlanListUiState(val today: LocalDate, val data: PlanListData?, val endedExpanded: Boolean)

class PlanListViewModel(observePlanList: ObservePlanList, clock: Clock) : ViewModel() {
    val uiState: StateFlow<PlanListUiState>
    fun refreshToday()
    fun toggleEnded()
}
```

- `StatsCalculator.weekProgress`：`ScheduleRules.isActive(history, today)` 为 false → `WeekProgress(0, 0)`。排期是 `WEEKLY_TIMES` → `done` 是本周（周一到周日）里进行中的日子上的记录条数，不设上限；`due` 是计划里的每周次数 N。其他排期 → `periodStats(weekOf(today).from, weekOf(today).to, today, listOf(history), emptyList()).plans.singleOrNull()` 的 `done` 和 `due`，没有这一项时 `WeekProgress(0, 0)`。
- `ObservePlanList.build`：按 `plan.id` 升序，按 `plan.statusOn(today)` 分三组。`scheduleSummary = Formatting.scheduleSummary(plan.config)`；`weekProgress`：状态是 ACTIVE 时 `Formatting.weekProgress(w.done, w.due, active = true)`，否则 `Formatting.WEEK_PROGRESS_INACTIVE`；`stage = StatsCalculator.stageProgress(history, today)?.let { Formatting.stage(it) }`（没有阶段总量时为 null）。
- `PlanListViewModel`：`_today = MutableStateFlow(LocalDate.now(clock))`、`_expanded = MutableStateFlow(false)`；`uiState = combine(_today, _expanded, observePlanList.observe(_today)) { … }.stateIn(viewModelScope, SharingStarted.Eagerly, …)`。`refreshToday()` 把 `_today` 设为 `LocalDate.now(clock)`。
- `AppContainer` 加：`val observePlanList = ObservePlanList(planRepository)`、`fun planListViewModel() = PlanListViewModel(observePlanList, clock)`。
- `AppNavHost` 的 `PLANS`：`val vm: PlanListViewModel = viewModel(factory = viewModelFactory { initializer { container.planListViewModel() } })`；`PlanListScreen(vm, onOpenPlan = { navController.navigate(Routes.planDetail(it)) }, onNewPlan = { navController.navigate(Routes.PLAN_NEW) }, onOpenSettings = { navController.navigate(Routes.SETTINGS) })`。

界面（`PlanListContent(state: PlanListUiState, actions: PlanListActions)`）：

- `PlanListActions(onNewPlan, onOpenPlan: (Long) -> Unit, onToggleEnded, onOpenSettings)`，都是回调、默认 `{}`。
- `PlanListScreen` 同 `TodayScreen` 的写法：`collectAsStateWithLifecycle` + `LifecycleResumeEffect(Unit) { viewModel.refreshToday(); onPauseOrDispose { } }`。
- 根 `Scaffold`（`testTag("page-plans")`）。顶栏标题“计划”，右侧设置图标（`contentDescription = "设置"`）。右下角 `ExtendedFloatingActionButton`（`testTag("plan-new")`）：`Icons.Filled.Add` 加文字“新建”。
- `data == null` 时内容区为空。三段都空时显示 `EmptyState("还没有计划。新建一个，从今天开始。", "新建计划", onNewPlan)`。
- 否则 `LazyColumn`：
  - `active` 非空：小标题“进行中”，下面是行。
  - `paused` 非空：小标题“已暂停”，下面是行，行的 `Modifier.alpha(0.6f)`。
  - `ended` 非空：一行可点击的小标题 `"已结束 (${ended.size})"`（`testTag("ended-header")`，点击调 `onToggleEnded`，右侧 `Icons.Filled.KeyboardArrowDown` / `KeyboardArrowUp`）；`state.endedExpanded` 为 true 时下面显示已结束的行。
- 行 `PlanRowItem(row, dimmed = false, onClick)`：`Column`，`fillMaxWidth`，`clickable(onClick)`，`testTag("plan-row-" + row.id)`，内边距里放标题（`titleMedium`）、排期摘要、本周进度、`stage`（非 null 时）。点击调 `onOpenPlan(row.id)`。

- [ ] **Step 1: Write the failing tests**

`domain/stats/WeekProgressTest.kt`：

```kotlin
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class WeekProgressTest {
    private val thursday = d("2026-12-17")

    @Test fun `a daily plan counts the active days up to today`() {
        val h = history(d("2026-12-15") to config(), logs = logs(1, d("2026-12-16") to null))
        assertEquals(WeekProgress(1, 3), StatsCalculator.weekProgress(h, thursday))       // 15、16、17
    }

    @Test fun `a weekly times plan has N as its due and no cap on done`() {
        val h = history(d("2026-12-14") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3),
            logs = logs(1, d("2026-12-14") to null, d("2026-12-15") to null, d("2026-12-16") to null, d("2026-12-17") to null))
        assertEquals(WeekProgress(4, 3), StatsCalculator.weekProgress(h, thursday))
    }

    @Test fun `a weekly days plan counts only its selected days`() {
        val h = history(d("2026-12-14") to config(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), logs = logs(1, d("2026-12-14") to null))
        assertEquals(WeekProgress(1, 2), StatsCalculator.weekProgress(h, thursday))       // 14、16
    }

    @Test fun `a plan that is not active today has no week progress`() {
        assertEquals(WeekProgress(0, 0), StatsCalculator.weekProgress(history(d("2026-12-01") to config(status = PlanStatus.PAUSED)), thursday))
        assertEquals(WeekProgress(0, 0), StatsCalculator.weekProgress(history(d("2026-12-01") to config(endDate = d("2026-12-16"))), thursday))
    }

    @Test fun `a plan started later this week counts from its start date`() {
        val h = history(d("2026-12-17") to config(), startDate = d("2026-12-17"))
        assertEquals(WeekProgress(0, 1), StatsCalculator.weekProgress(h, thursday))
    }
}
```

`FormattingTest` 里追加一个方法（放在类里）：

```kotlin
    @Test fun `week progress and stage texts`() {
        assertEquals("本周 已记 1/3", Formatting.weekProgress(1, 3, active = true))
        assertEquals("本周 已记 0/3", Formatting.weekProgress(0, 3, active = true))
        assertEquals("本周不计入", Formatting.weekProgress(1, 3, active = false))
        assertEquals("阶段 45%", Formatting.stage(0.45))
        assertEquals("阶段 100%", Formatting.stage(1.0))
        assertEquals("阶段 0%", Formatting.stage(0.0))
    }
```

`domain/usecase/plan/ObservePlanListTest.kt`：

```kotlin
package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.d
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ObservePlanListTest {
    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private fun daily(title: String) = PlanInput(title, ScheduleType.DAILY, valueType = ValueType.NONE)

    @Test fun `plans are grouped by their status on today`() = runTest {
        val repo = container.planRepository
        repo.create(daily("每天"), d("2026-12-01"))
        val paused = repo.create(daily("暂停"), d("2026-12-01"))
        repo.setStatus(paused, PlanStatus.PAUSED, d("2026-12-10"))
        val ended = repo.create(daily("结束"), d("2026-12-01"))
        repo.setStatus(ended, PlanStatus.ENDED, d("2026-12-10"))

        val data = container.observePlanList.observe(flowOf(d("2026-12-19"))).first()
        assertEquals(listOf("每天"), data.active.map { it.title })
        assertEquals(listOf("暂停"), data.paused.map { it.title })
        assertEquals(listOf("结束"), data.ended.map { it.title })
        assertEquals(Formatting.WEEK_PROGRESS_INACTIVE, data.paused.single().weekProgress)
        assertEquals(Formatting.WEEK_PROGRESS_INACTIVE, data.ended.single().weekProgress)
    }

    @Test fun `a stage plan past its end date moves to ended when the day changes`() = runTest {
        container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, endDate = d("2026-12-19")),
            d("2026-12-01"),
        )
        val today = MutableStateFlow(d("2026-12-19"))
        val first = container.observePlanList.observe(today).first()
        assertEquals(listOf("背单词"), first.active.map { it.title })
        assertTrue(first.ended.isEmpty())

        today.value = d("2026-12-20")
        val second = container.observePlanList.observe(today).first()
        assertTrue(second.active.isEmpty())
        assertEquals(listOf("背单词"), second.ended.map { it.title })
        assertEquals(Formatting.WEEK_PROGRESS_INACTIVE, second.ended.single().weekProgress)
    }

    @Test fun `rows show the schedule summary and this week's progress`() = runTest {
        val repo = container.planRepository
        repo.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-15"))
        val weekly = repo.create(PlanInput("健身", ScheduleType.WEEKLY_TIMES, timesPerWeek = 3, valueType = ValueType.NONE), d("2026-12-14"))
        container.progressRepository.save(weekly, d("2026-12-14"), null)
        container.progressRepository.save(weekly, d("2026-12-15"), null)

        val data = container.observePlanList.observe(flowOf(d("2026-12-17"))).first()      // 周四
        assertEquals("每天 · 50 个", data.active[0].scheduleSummary)
        assertEquals("本周 已记 0/3", data.active[0].weekProgress)                         // 15、16、17 应做
        assertEquals("每周 3 次", data.active[1].scheduleSummary)
        assertEquals("本周 已记 2/3", data.active[1].weekProgress)
    }

    @Test fun `a stage plan shows its progress and others have none`() = runTest {
        val id = container.planRepository.create(
            PlanInput("读书", ScheduleType.DAILY, valueType = ValueType.DURATION, endDate = d("2027-01-31"), totalTarget = 100.0),
            d("2026-12-01"),
        )
        container.progressRepository.save(id, d("2026-12-18"), 25.0)
        container.progressRepository.save(id, d("2026-12-19"), 20.0)
        container.planRepository.create(daily("早起"), d("2026-12-01"))

        val data = container.observePlanList.observe(flowOf(d("2026-12-19"))).first()
        assertEquals("阶段 45%", data.active[0].stage)
        assertEquals("每天", data.active[0].scheduleSummary)
        assertNull(data.active[1].stage)
    }
}
```

`ui/plans/PlanListViewModelTest.kt`：

```kotlin
package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.d
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PlanListViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    @Test fun `the list is loaded and the ended section toggles`() = runTest(main.dispatcher) {
        val repo = container.planRepository
        repo.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-19"))
        val ended = repo.create(PlanInput("阅读", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-19"))
        repo.setStatus(ended, com.dailyprogress.app.domain.model.PlanStatus.ENDED, d("2026-12-19"))
        val vm = container.planListViewModel()
        advanceUntilIdle()
        assertEquals(listOf("背单词"), vm.uiState.value.data!!.active.map { it.title })
        assertEquals(listOf("阅读"), vm.uiState.value.data!!.ended.map { it.title })
        assertFalse(vm.uiState.value.endedExpanded)
        vm.toggleEnded()
        assertTrue(vm.uiState.value.endedExpanded)
    }

    @Test fun `midnight rollover moves an expired stage plan to ended after refresh`() = runTest(main.dispatcher) {
        container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.NONE, endDate = d("2026-12-19")),
            d("2026-12-19"),
        )
        val vm = container.planListViewModel()
        advanceUntilIdle()
        assertEquals(listOf("背单词"), vm.uiState.value.data!!.active.map { it.title })

        clock.advance(Duration.ofHours(14))                                   // 上海 12-20 00:00
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), vm.uiState.value.today)
        assertTrue(vm.uiState.value.data!!.active.isEmpty())
        assertEquals(listOf("背单词"), vm.uiState.value.data!!.ended.map { it.title })
    }
}
```

`ui/plans/PlanListScreenTest.kt`：

```kotlin
package com.dailyprogress.app.ui.plans

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.usecase.plan.PlanListData
import com.dailyprogress.app.domain.usecase.plan.PlanRow
import com.dailyprogress.app.testutil.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanListScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun row(id: Long, title: String, summary: String = "每天 · 50 个", week: String = "本周 已记 0/3", stage: String? = null) =
        PlanRow(id, title, summary, week, stage)
    private fun state(active: List<PlanRow> = emptyList(), paused: List<PlanRow> = emptyList(), ended: List<PlanRow> = emptyList(), expanded: Boolean = false) =
        PlanListUiState(d("2026-12-19"), PlanListData(active, paused, ended), expanded)

    @Test fun `plans are grouped into active, paused, and a collapsed ended section`() {
        val s = state(
            active = listOf(row(1, "背单词", stage = "阶段 45%")),
            paused = listOf(row(2, "跑步", summary = "每周一三五", week = "本周不计入")),
            ended = listOf(row(3, "阅读", summary = "每天 · 30 分钟", week = "本周不计入")),
        )
        var toggled = 0
        compose.setContent { DailyProgressTheme { PlanListContent(s, PlanListActions(onToggleEnded = { toggled++ })) } }
        compose.onNodeWithText("进行中").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("阶段 45%").assertIsDisplayed()
        compose.onNodeWithText("已暂停").assertIsDisplayed()
        compose.onNodeWithText("跑步").assertIsDisplayed()
        compose.onNodeWithText("已结束 (1)").assertIsDisplayed()
        compose.onNodeWithText("阅读").assertDoesNotExist()
        compose.onNodeWithTag("ended-header").performClick()
        assertEquals(1, toggled)
    }

    @Test fun `the expanded ended section shows its rows`() {
        val s = state(ended = listOf(row(3, "阅读", summary = "每天 · 30 分钟", week = "本周不计入")), expanded = true)
        compose.setContent { DailyProgressTheme { PlanListContent(s, PlanListActions()) } }
        compose.onNodeWithText("阅读").assertIsDisplayed()
        compose.onNodeWithText("本周不计入").assertIsDisplayed()
    }

    @Test fun `clicking a plan row and the new button calls back`() {
        var opened: Long? = null
        var created = 0
        compose.setContent { DailyProgressTheme { PlanListContent(state(active = listOf(row(7, "背单词"))), PlanListActions(onOpenPlan = { opened = it }, onNewPlan = { created++ })) } }
        compose.onNodeWithTag("plan-row-7").performClick()
        assertEquals(7L, opened)
        compose.onNodeWithTag("plan-new").performClick()
        assertEquals(1, created)
    }

    @Test fun `an empty list shows the empty state`() {
        var created = 0
        compose.setContent { DailyProgressTheme { PlanListContent(state(), PlanListActions(onNewPlan = { created++ })) } }
        compose.onNodeWithText("还没有计划。新建一个，从今天开始。").assertIsDisplayed()
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, created)
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.WeekProgressTest" --tests "com.dailyprogress.app.domain.usecase.plan.ObservePlanListTest" --tests "com.dailyprogress.app.ui.plans.*"`
Expected: FAILED，编译错误 `Unresolved reference: WeekProgress`、`ObservePlanList`、`PlanListViewModel` 等。

- [ ] **Step 3: Implement the domain additions, then the ViewModel, the screen, and the wiring**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.*" --tests "com.dailyprogress.app.domain.usecase.plan.*" --tests "com.dailyprogress.app.ui.plans.*"`
Expected: PASS（`WeekProgressTest` 5 个、`ObservePlanListTest` 4 个、`PlanListViewModelTest` 2 个、`PlanListScreenTest` 4 个用例）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(plans): 计划列表：三段分组、本周进度与阶段进度"
```

---

### Task 13: 计划编辑

新建和修改共用一个表单页：名称、排期、记录方式、单位、每次目标、截止日期、阶段总量；保存时校验，提示显示在对应字段下面；改动从当天起生效。对应 PRD 3.2、3.5、3.7、3.8。`PlanEditorViewModelTest` 钉住 Review Focus 第 5 条。

**Files:**
- Create: `…/main/…/domain/usecase/plan/PlanUseCases.kt`
- Create: `…/main/…/ui/plans/PlanEditorViewModel.kt`
- Create: `…/main/…/ui/plans/PlanEditorScreen.kt`
- Modify: `…/main/…/di/AppContainer.kt`（加 `planUseCases`、`planEditorViewModel(planId: Long?)`）
- Modify: `…/main/…/ui/navigation/AppNavHost.kt`（`PLAN_NEW`、`PLAN_EDIT` 换成 `PlanEditorScreen`）
- Test: `…/test/…/ui/plans/PlanEditorViewModelTest.kt`
- Test: `…/test/…/ui/plans/PlanEditorScreenTest.kt`

**Interfaces:**
- Consumes: `PlanRepository.get`、`create`、`update`、`setStatus`（Task 8），`Plan.statusOn`、`PlanConfig.of`、`PlanInput.normalized`（Task 2），`PlanValidation`（Task 2），`DatePickerField`（Task 11）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.usecase.plan

class PlanUseCases(planRepository: PlanRepository) {
    suspend fun get(planId: Long): Plan?
    suspend fun create(input: PlanInput, today: LocalDate): Result<Long>
    suspend fun update(planId: Long, input: PlanInput, today: LocalDate, reactivate: Boolean): Result<Unit>
    suspend fun setStatus(planId: Long, status: PlanStatus, today: LocalDate): Result<Unit>
    suspend fun countLogs(planId: Long): Int
    suspend fun delete(planId: Long): Result<Unit>
}

package com.dailyprogress.app.ui.plans

data class PlanEditorUiState(
    val isNew: Boolean,
    val loading: Boolean,                  // 编辑已有计划：正在读
    val notFound: Boolean,                 // 计划不存在
    val title: String,
    val scheduleType: ScheduleType,
    val weekDays: Set<DayOfWeek>,
    val timesPerWeek: String,              // 输入框的文本
    val valueType: ValueType,
    val unit: String,
    val target: String,
    val endDate: LocalDate?,
    val totalTarget: String,
    val reactivate: Boolean,               // 保存后回到进行中
    val errors: List<PlanValidationError>,
    val notice: String?,
    val formError: String?,                // 不属于某个字段的失败消息
    val saved: Boolean,
) {
    fun errorFor(field: PlanField): String?   // errors 里第一个属于这个字段的提示，没有为 null
}

class PlanEditorViewModel(planId: Long?, planUseCases: PlanUseCases, clock: Clock) : ViewModel() {
    val uiState: StateFlow<PlanEditorUiState>
    fun onTitleChange(text: String)
    fun onScheduleTypeChange(type: ScheduleType)
    fun onToggleDay(day: DayOfWeek)
    fun onTimesChange(text: String)
    fun onValueTypeChange(type: ValueType)
    fun onUnitChange(text: String)
    fun onTargetChange(text: String)
    fun onEndDateChange(date: LocalDate?)      // 传 null 是去掉截止日期
    fun onTotalTargetChange(text: String)
    fun save()
}
```

- `PlanUseCases` 的 `create`、`update`、`setStatus`、`delete` 都是 `runCatching { planRepository.xxx(…) }`。
- `PlanEditorViewModel` 初始状态（新建）：`isNew = true`、`title = ""`、`scheduleType = DAILY`、`weekDays = emptySet()`、`timesPerWeek = ""`、`valueType = NONE`、`unit = ""`、`target = ""`、`endDate = null`、`totalTarget = ""`、`reactivate = false`、`errors = emptyList()`、`notice = null`、`formError = null`、`saved = false`。
- 编辑已有计划：`init` 里 `viewModelScope.launch { planUseCases.get(planId) }`。为 null 时 `notFound = true`。否则填充表单：`title` 用 `plan.title`；`scheduleType`、`valueType` 用当前配置；`weekDays` 用 `config.weekDays`；`timesPerWeek` 是 `config.timesPerWeek?.toString() ?: ""`；`unit` 是 `config.unit ?: ""`；`target` 是 `config.targetValue?.let { Formatting.number(it) } ?: ""`；`endDate` 是 `config.endDate`；`totalTarget` 是 `config.totalTarget?.let { Formatting.number(it) } ?: ""`；`reactivate = plan.statusOn(LocalDate.now(clock)) == PlanStatus.ENDED`（手动结束的、已过截止日期的都是 true；进行中、暂停中是 false）；`loading` 读完后是 false。
- 各输入回调只改对应字段，并把该字段（或全部，简单起见）的 `errors`、`formError` 清空。`onScheduleTypeChange` 不动 `weekDays` 和 `timesPerWeek` 的文本（`normalized()` 会按排期取舍）。`onValueTypeChange(NONE)` 时把 `totalTarget` 清成 `""`。
- `onEndDateChange(null)`：如果 `totalTarget` 不是空白，就把它清成 `""`，`notice = "已去掉截止日期，阶段总量随之清空"`；否则只清 `notice`。`onEndDateChange(非 null)` 清掉 `notice`。`onTotalTargetChange` 清掉 `notice`。
- `save()`：`saved`、`loading`、`notFound` 为 true 时直接返回。先解析数字文本（去掉首尾空白；空串是 null；`toIntOrNull()` / `toDoubleOrNull()` 为 null 或不是有限数时记一条解析错误 `PlanValidationError(字段, "请输入数字")`）：
  - `timesPerWeek` 只在排期是 `WEEKLY_TIMES` 时解析，字段 `SCHEDULE`；
  - `target` 只在记录方式不是 `NONE` 时解析，字段 `TARGET`；
  - `totalTarget` 只在 `endDate != null` 且记录方式不是 `NONE` 时解析，字段 `TOTAL_TARGET`。
  
  再用解析出的值组 `PlanInput(title, scheduleType, weekDays, times, valueType, unit, target, endDate, totalTarget)`，调 `PlanValidation.validate(input, LocalDate.now(clock))`，把字段和解析错误相同的校验结果去掉。两者合起来非空就写进 `errors` 并返回。
  
  没有错误时，`viewModelScope.launch` 调 `planUseCases.create(input, today)`（新建）或 `planUseCases.update(planId, input, today, reactivate)`（编辑）。成功：`saved = true`、`errors = emptyList()`。失败：`formError = 异常消息`。
- `AppContainer` 加：`val planUseCases = PlanUseCases(planRepository)`、`fun planEditorViewModel(planId: Long?) = PlanEditorViewModel(planId, planUseCases, clock)`。
- `AppNavHost`：`PLAN_NEW` 用 `container.planEditorViewModel(null)`；`PLAN_EDIT` 从 `entry.arguments` 取 `planId`（`Long`），用 `container.planEditorViewModel(planId)`。两者都 `PlanEditorScreen(vm, onDone = { navController.popBackStack() })`。

界面（`PlanEditorContent(state: PlanEditorUiState, actions: PlanEditorActions)`）：

```kotlin
data class PlanEditorActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onScheduleTypeChange: (ScheduleType) -> Unit = {},
    val onToggleDay: (DayOfWeek) -> Unit = {},
    val onTimesChange: (String) -> Unit = {},
    val onValueTypeChange: (ValueType) -> Unit = {},
    val onUnitChange: (String) -> Unit = {},
    val onTargetChange: (String) -> Unit = {},
    val onEndDateChange: (LocalDate?) -> Unit = {},
    val onTotalTargetChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
)
```

- `PlanEditorScreen(viewModel, onDone)`：`collectAsStateWithLifecycle`；`LaunchedEffect(state.saved, state.notFound) { if (state.saved || state.notFound) onDone() }`。
- 根 `Scaffold`（`testTag("page-plan-editor")`）。顶栏标题：`state.isNew` 时“新建计划”，否则“编辑计划”；左侧返回图标（`contentDescription = "返回"`）。
- 内容是一个可滚动的 `Column`（`verticalScroll(rememberScrollState())`，内边距 16.dp），从上到下：
  1. 名称：`OutlinedTextField`（label“名称”，`testTag("editor-title")`，`singleLine`，`isError = errorFor(TITLE) != null`）；下面有错误时 `Text(message, color = error, testTag("editor-title-error")`。
  2. 排期：`Text("排期")` + `SingleChoiceSegmentedButtonRow`，三个 `SegmentedButton`：“每日”“每周固定星期”“每周 N 次”，分别 `testTag("editor-schedule-DAILY")` 等，点击调 `onScheduleTypeChange`。`scheduleType == WEEKLY_DAYS` 时下面一行 7 个 `FilterChip`，文字依次是“一”“二”“三”“四”“五”“六”“日”（对应周一到周日），`testTag("editor-day-" + day.name)`，选中状态是 `day in state.weekDays`，点击调 `onToggleDay(day)`。`WEEKLY_TIMES` 时下面一个 `OutlinedTextField`（label“每周次数（1–6）”，`testTag("editor-times")`，`KeyboardType.Number`）。排期错误显示在排期控件下面（`testTag("editor-schedule-error")`），文字取自 `errorFor(SCHEDULE)`。
  3. 记录方式：`Text("记录方式")` + `SingleChoiceSegmentedButtonRow`：三个 `SegmentedButton`“仅打卡”“数量”“时长”，`testTag("editor-value-NONE")` 等，点击调 `onValueTypeChange`。
  4. 单位（仅 `COUNT`）：`OutlinedTextField`（label“单位（可不填）”，`testTag("editor-unit")`）；错误 `errorFor(UNIT)` 在下面（`testTag("editor-unit-error")`）。
  5. 每次目标（`COUNT`、`DURATION`）：`OutlinedTextField`（label“每次目标（可不填）”，`testTag("editor-target")`，`KeyboardType.Decimal`；`suffix` 显示 `state.valueType.displayUnit(state.unit)` 的结果，即“个”或“分钟”）；错误 `errorFor(TARGET)` 在下面（`testTag("editor-target-error")`）。
  6. 截止日期：`DatePickerField("截止日期", state.endDate, actions.onEndDateChange, clearable = true)`；错误 `errorFor(END_DATE)` 在下面（`testTag("editor-end-date-error")`）。`notice != null` 时在截止日期这一项下面显示 `Text(notice, testTag("editor-notice"))`（不管阶段总量这一项是否显示）。
  7. 阶段总量（`state.endDate != null` 且记录方式不是 `NONE`）：`OutlinedTextField`（label“阶段总量（可不填）”，`testTag("editor-total-target")`，`KeyboardType.Decimal`）；错误 `errorFor(TOTAL_TARGET)` 在下面（`testTag("editor-total-target-error")`）。
  8. `formError != null` 时 `Text(formError, color = error, testTag("editor-error"))`。
  9. `Button(onClick = actions.onSave, Modifier.fillMaxWidth().testTag("editor-save")) { Text("保存") }`。
- 各错误标签按 Interfaces 的 `errorFor` 取。`SingleChoiceSegmentedButtonRow`、`SegmentedButton`、`TopAppBar` 需要 `@OptIn(ExperimentalMaterial3Api::class)` 时照加。
- 字段错误的标签用同一个规则：`"editor-" + 字段名的小写加连字符 + "-error"`，即 `editor-title-error`、`editor-schedule-error`、`editor-unit-error`、`editor-target-error`、`editor-end-date-error`、`editor-total-target-error`。

- [ ] **Step 1: Write the failing tests**

`ui/plans/PlanEditorViewModelTest.kt`：

```kotlin
package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.d
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PlanEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private fun state(vm: PlanEditorViewModel) = vm.uiState.value
    private fun fillValidCount(vm: PlanEditorViewModel) {
        vm.onTitleChange("背单词"); vm.onValueTypeChange(ValueType.COUNT); vm.onUnitChange("个"); vm.onTargetChange("50")
    }
    private fun errors(vm: PlanEditorViewModel) = state(vm).errors.map { it.field to it.message }

    @Test fun `a new plan is created from the form and saved`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        assertTrue(state(vm).isNew)
        assertEquals("", state(vm).title)
        assertFalse(state(vm).saved)

        fillValidCount(vm)
        vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val h = container.planRepository.observeHistories().first().single()
        assertEquals("背单词", h.plan.title)
        assertEquals(PlanStatus.ACTIVE, h.plan.config.status)
        assertEquals(PlanConfig.of(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), PlanStatus.ACTIVE), h.plan.config)
        assertEquals(d("2026-12-19"), h.plan.startDate)
    }

    @Test fun `an invalid form shows per-field errors and saves nothing`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        vm.save(); advanceUntilIdle()
        assertEquals(listOf(PlanField.TITLE to "名称不能为空"), errors(vm))
        assertFalse(state(vm).saved)
        assertTrue(container.planRepository.observePlans().first().isEmpty())
    }

    @Test fun `non-numeric numbers are rejected with a message`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        fillValidCount(vm); vm.onTargetChange("abc"); vm.save(); advanceUntilIdle()
        assertEquals(listOf(PlanField.TARGET to "请输入数字"), errors(vm))

        vm.onTargetChange("50"); vm.onScheduleTypeChange(ScheduleType.WEEKLY_TIMES); vm.onTimesChange("abc"); vm.save(); advanceUntilIdle()
        assertEquals(listOf(PlanField.SCHEDULE to "请输入数字"), errors(vm))
    }

    @Test fun `weekly times of 7 is refused with the advice to use daily`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        fillValidCount(vm); vm.onScheduleTypeChange(ScheduleType.WEEKLY_TIMES); vm.onTimesChange("7"); vm.save(); advanceUntilIdle()
        assertEquals("每周次数在 1 到 6 之间，想填 7 请改用“每日”", state(vm).errorFor(PlanField.SCHEDULE))
        assertFalse(state(vm).saved)
    }

    @Test fun `editing loads the plan and saving appends a revision from today`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"))
        val vm = container.planEditorViewModel(id); advanceUntilIdle()
        assertFalse(state(vm).isNew)
        assertEquals("背单词", state(vm).title)
        assertEquals("50", state(vm).target)
        assertEquals("个", state(vm).unit)
        assertEquals(ValueType.COUNT, state(vm).valueType)
        assertFalse(state(vm).reactivate)

        vm.onTitleChange("新名称"); vm.onTargetChange("60"); vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val h = container.planRepository.getHistory(id)!!
        assertEquals("新名称", h.plan.title)
        assertEquals(60.0, h.plan.config.targetValue!!, 0.0)
        assertEquals(listOf(d("2026-12-01"), d("2026-12-19")), h.revisions.map { it.effectiveFrom })
    }

    @Test fun `an expired stage plan can be resumed only after its end date is fixed`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("读书", ScheduleType.DAILY, valueType = ValueType.DURATION, endDate = d("2026-12-05"), totalTarget = 100.0), d("2026-12-01"))
        val vm = container.planEditorViewModel(id); advanceUntilIdle()
        assertTrue(state(vm).reactivate)

        vm.save(); advanceUntilIdle()
        assertEquals("截止日期不能早于今天", state(vm).errorFor(PlanField.END_DATE))
        assertFalse(state(vm).saved)
        assertEquals(1, container.planRepository.getHistory(id)!!.revisions.size)

        vm.onEndDateChange(null); advanceUntilIdle()
        assertEquals("", state(vm).totalTarget)
        assertEquals("已去掉截止日期，阶段总量随之清空", state(vm).notice)
        vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val h = container.planRepository.getHistory(id)!!
        assertEquals(PlanStatus.ACTIVE, h.plan.statusOn(d("2026-12-19")))
        assertNull(h.plan.config.endDate)
        assertNull(h.plan.config.totalTarget)
        assertEquals(2, h.revisions.size)
    }

    @Test fun `editing an ended plan makes it active again, editing a paused plan keeps it paused`() = runTest(main.dispatcher) {
        val ended = container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        container.planRepository.setStatus(ended, PlanStatus.ENDED, d("2026-12-10"))
        val endedVm = container.planEditorViewModel(ended); advanceUntilIdle()
        assertTrue(state(endedVm).reactivate)
        endedVm.onTitleChange("早起（改）"); endedVm.save(); advanceUntilIdle()
        assertTrue(state(endedVm).saved)
        assertEquals(PlanStatus.ACTIVE, container.planRepository.get(ended)!!.config.status)

        val paused = container.planRepository.create(PlanInput("跑步", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        container.planRepository.setStatus(paused, PlanStatus.PAUSED, d("2026-12-10"))
        val pausedVm = container.planEditorViewModel(paused); advanceUntilIdle()
        assertFalse(state(pausedVm).reactivate)
        pausedVm.onTitleChange("跑步（改）"); pausedVm.save(); advanceUntilIdle()
        assertTrue(state(pausedVm).saved)
        assertEquals(PlanStatus.PAUSED, container.planRepository.get(paused)!!.config.status)
    }

    @Test fun `switching the schedule to weekly days requires at least one day`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(null); advanceUntilIdle()
        fillValidCount(vm); vm.onScheduleTypeChange(ScheduleType.WEEKLY_DAYS); vm.save(); advanceUntilIdle()
        assertEquals("至少选择一天", state(vm).errorFor(PlanField.SCHEDULE))

        vm.onToggleDay(DayOfWeek.MONDAY); vm.save(); advanceUntilIdle()
        assertTrue(state(vm).saved)
        val plan = container.planRepository.observePlans().first().single()
        assertEquals(setOf(DayOfWeek.MONDAY), plan.config.weekDays)
    }

    @Test fun `a missing plan is reported as not found`() = runTest(main.dispatcher) {
        val vm = container.planEditorViewModel(999L); advanceUntilIdle()
        assertTrue(state(vm).notFound)
    }
}
```

`ui/plans/PlanEditorScreenTest.kt`：

```kotlin
package com.dailyprogress.app.ui.plans

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.PlanField
import com.dailyprogress.app.domain.stats.PlanValidationError
import com.dailyprogress.app.testutil.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanEditorScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun state(
        scheduleType: ScheduleType = ScheduleType.DAILY,
        valueType: ValueType = ValueType.NONE,
        endDate: java.time.LocalDate? = null,
        errors: List<PlanValidationError> = emptyList(),
        notice: String? = null,
    ) = PlanEditorUiState(isNew = true, loading = false, notFound = false, title = "", scheduleType = scheduleType,
        weekDays = emptySet(), timesPerWeek = "", valueType = valueType, unit = "", target = "", endDate = endDate,
        totalTarget = "", reactivate = false, errors = errors, notice = notice, formError = null, saved = false)

    @Test fun `weekly days shows the weekday chips and weekly times shows the times field`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(scheduleType = ScheduleType.WEEKLY_DAYS), PlanEditorActions()) } }
        compose.onNodeWithText("新建计划").assertIsDisplayed()
        compose.onNodeWithTag("editor-day-MONDAY").assertIsDisplayed()
        compose.onNodeWithTag("editor-times").assertDoesNotExist()
        compose.onNodeWithTag("editor-unit").assertDoesNotExist()
        compose.onNodeWithTag("editor-target").assertDoesNotExist()
    }

    @Test fun `weekly times shows the times field and no weekday chips`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(scheduleType = ScheduleType.WEEKLY_TIMES), PlanEditorActions()) } }
        compose.onNodeWithTag("editor-times").assertIsDisplayed()
        compose.onNodeWithTag("editor-day-MONDAY").assertDoesNotExist()
    }

    @Test fun `a count plan with an end date shows unit, target, and the stage total`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(valueType = ValueType.COUNT, endDate = d("2027-01-31")), PlanEditorActions()) } }
        compose.onNodeWithTag("editor-unit").assertExists()
        compose.onNodeWithTag("editor-target").assertExists()
        compose.onNodeWithTag("editor-total-target").assertExists()
    }

    @Test fun `a duration plan shows the target but no unit field and no stage total without an end date`() {
        compose.setContent { DailyProgressTheme { PlanEditorContent(state(valueType = ValueType.DURATION), PlanEditorActions()) } }
        compose.onNodeWithTag("editor-target").assertExists()
        compose.onNodeWithTag("editor-unit").assertDoesNotExist()
        compose.onNodeWithTag("editor-total-target").assertDoesNotExist()
    }

    @Test fun `field errors, the notice, and the form error are shown`() {
        val s = state(
            valueType = ValueType.COUNT,
            errors = listOf(
                PlanValidationError(PlanField.TITLE, "名称不能为空"),
                PlanValidationError(PlanField.TARGET, "每次目标要大于 0"),
            ),
            notice = "已去掉截止日期，阶段总量随之清空",
        ).copy(formError = "计划不存在")
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions()) } }
        compose.onNodeWithText("名称不能为空").assertIsDisplayed()
        compose.onNodeWithText("每次目标要大于 0").assertIsDisplayed()
        compose.onNodeWithText("已去掉截止日期，阶段总量随之清空").assertIsDisplayed()
        compose.onNodeWithText("计划不存在").assertIsDisplayed()
    }

    @Test fun `choosing a schedule, a day, and save calls back`() {
        var schedule: ScheduleType? = null
        var day: DayOfWeek? = null
        var saved = 0
        val s = state(scheduleType = ScheduleType.WEEKLY_DAYS)
        compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions(onScheduleTypeChange = { schedule = it }, onToggleDay = { day = it }, onSave = { saved++ })) } }
        compose.onNodeWithTag("editor-schedule-WEEKLY_TIMES").performClick()
        assertEquals(ScheduleType.WEEKLY_TIMES, schedule)
        compose.onNodeWithTag("editor-day-MONDAY").performClick()
        assertEquals(DayOfWeek.MONDAY, day)
        compose.onNodeWithTag("editor-save").performClick()
        assertEquals(1, saved)
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.PlanEditor*"`
Expected: FAILED，编译错误 `Unresolved reference: PlanEditorViewModel` 等。

- [ ] **Step 3: Implement `PlanUseCases`, `PlanEditorViewModel`, `PlanEditorScreen`, and the wiring**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.*"`
Expected: PASS（`PlanEditorViewModelTest` 9 个、`PlanEditorScreenTest` 6 个用例；`PlanList*` 仍然通过）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(plans): 计划编辑：表单、校验与重新继续"
```

---

### Task 14: 计划详情

概览、近三个月的四态历史热力图、最近 12 周的完成率柱状图、累计；暂停、恢复、结束、删除；点历史热力图的某一天修改或补充那天的记录。对应 PRD 3.6、3.3。同时建出 `BarChart`、`ConfirmDialog`、`HistoryHeatmap` 三个共用组件。

**Files:**
- Modify: `…/main/…/domain/stats/StatsModels.kt`（加 `PlanTotals`）
- Modify: `…/main/…/domain/stats/StatsCalculator.kt`（加 `planTotals`）
- Modify: `…/main/…/domain/stats/Formatting.kt`（加 `targetSummary`、`trendLabel`；`value` 对“分钟”改为调用 `duration`）
- Create: `…/main/…/domain/usecase/plan/ObservePlanDetail.kt`
- Create: `…/main/…/ui/components/ConfirmDialog.kt`
- Create: `…/main/…/ui/components/HistoryHeatmap.kt`
- Create: `…/main/…/ui/components/BarChart.kt`
- Create: `…/main/…/ui/plans/PlanDetailViewModel.kt`
- Create: `…/main/…/ui/plans/PlanDetailScreen.kt`
- Modify: `…/main/…/di/AppContainer.kt`（加 `observePlanDetail`、`planDetailViewModel(planId: Long)`）
- Modify: `…/main/…/ui/navigation/AppNavHost.kt`（`PLAN_DETAIL` 换成 `PlanDetailScreen`）
- Test: `…/test/…/domain/stats/PlanTotalsTest.kt`
- Modify: `…/test/…/domain/stats/FormattingTest.kt`（加两个测试方法）
- Test: `…/test/…/ui/plans/PlanDetailViewModelTest.kt`
- Test: `…/test/…/ui/plans/PlanDetailScreenTest.kt`

**Interfaces:**
- Consumes: `StatsCalculator.historyCells`、`monthHeatmap`、`trend`、`stageProgress`、`completionRate`、`weekProgress`（Task 5、6、12），`Periods.historyWindowStart`（Task 5），`ScheduleRules.effective`（Task 3），`PlanUseCases`、`RecordProgress`（Task 11、13），`ValueSheet`、`ValueSheetState`（Task 11）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.stats

data class PlanTotals(val doneCount: Int, val totalValue: Double?)

object StatsCalculator {
    /** 从计划开始日期到今天（含）：完成次数；当前记录方式不是仅打卡时，还有进行中日子上的记录值之和（没有值为 null） */
    fun planTotals(history: PlanHistory, today: LocalDate): PlanTotals
}

object Formatting {
    fun targetSummary(config: PlanConfig): String
    /** 趋势柱状图的横轴标签：周是周一那天的 “M/d”（如“12/14”），月是 “M月”（如“12月”） */
    fun trendLabel(point: TrendPoint, unit: TrendUnit): String
    // value(value, unit)：unit 是“分钟”时改走 duration(value)；“90 分钟”显示成“1 小时 30 分钟”
}

package com.dailyprogress.app.domain.usecase.plan

data class PlanDetailData(
    val plan: Plan, val history: PlanHistory,
    val status: PlanStatus,                 // plan.statusOn(today)
    val scheduleSummary: String,            // Formatting.scheduleSummary(config)
    val targetSummary: String,              // Formatting.targetSummary(config)
    val weekProgress: String,               // 进行中：Formatting.weekProgress(w.done, w.due, true)；否则 WEEK_PROGRESS_INACTIVE
    val stage: String?,                     // 有阶段总量时 Formatting.stage(stageProgress)
    val cells: List<PlanHistoryCell>,       // historyCells(history, historyWindowStart(today), today, today)
    val trend: List<TrendPoint>,            // trend(TrendUnit.WEEK, 12, today, today, listOf(history), emptyList(), plan.id)
    val totalDone: Int, val totalValue: Double?,
)

class ObservePlanDetail(planRepository: PlanRepository) {
    fun observe(planId: Long, today: Flow<LocalDate>): Flow<PlanDetailData?>      // 计划不存在时发 null
    fun build(history: PlanHistory, today: LocalDate): PlanDetailData              // 纯函数
}

package com.dailyprogress.app.ui.components

@Composable fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit)
@Composable fun HistoryHeatmap(cells: List<PlanHistoryCell>, onCellClick: (LocalDate) -> Unit, modifier: Modifier = Modifier)
data class Bar(val label: String, val rate: Int?, val tag: String)                 // rate 是 0..100；null 表示没有应做项
@Composable fun BarChart(bars: List<Bar>, modifier: Modifier = Modifier)

package com.dailyprogress.app.ui.plans

enum class ConfirmKind { PAUSE, END, DELETE }
data class ConfirmRequest(val kind: ConfirmKind, val title: String, val text: String, val confirmLabel: String)

data class PlanDetailUiState(
    val data: PlanDetailData?,
    val loaded: Boolean,            // 读完了；data 为 null 且 loaded 为 true 表示计划不存在
    val confirm: ConfirmRequest?,
    val sheet: ValueSheetState?,    // 点历史热力图的某一天
    val message: String?,           // 一次性的失败提示
    val deleted: Boolean,           // 已删除，界面据此返回
)

class PlanDetailViewModel(planId: Long, observePlanDetail: ObservePlanDetail, planUseCases: PlanUseCases, recordProgress: RecordProgress, clock: Clock) : ViewModel() {
    val uiState: StateFlow<PlanDetailUiState>
    fun refreshToday()
    fun requestPause(); fun requestEnd(); fun requestDelete()     // 打开确认框；删除确认框要先读出记录条数
    fun resume()                                                  // 立即生效，不弹确认框
    fun confirm()                                                 // 执行 confirm 对应的操作并关掉确认框
    fun dismissConfirm()
    fun messageShown()
    fun openDay(date: LocalDate)                                  // 点历史热力图的某一天：仅打卡切换记录；数量或时长打开数值弹层
    fun onSheetInput(text: String); fun onSheetSave(); fun onSheetQuick(minutes: Double); fun onSheetFillTarget(); fun onSheetClear(); fun onSheetDismiss()
}
```

- **Task 6 的改动**：`Formatting.targetSummary`：`NONE` → “仅打卡”；`COUNT` → 有目标时 `"数量 · 每次 " + Formatting.value(target, "个")` 的格式（单位用 `displayUnit`，如“数量 · 每次 50 个”“数量 · 每次 5 次”），没有目标时“数量 · 不设目标”；`DURATION` → 有目标时“时长 · 每次 30 分钟”，没有目标时“时长 · 不设目标”。`Formatting.value(value, unit)` 在 `unit == "分钟"` 时返回 `duration(value)`。`Formatting.trendLabel` 和 `targetSummary` 的规则：`trendLabel` 周用 `point.from` 的 `monthValue/dayOfMonth`，月用 `point.from.monthValue + "月"`。`FormattingTest` 里追加：

```kotlin
    @Test fun `trend labels name the week start or the month`() {
        assertEquals("12/14", Formatting.trendLabel(TrendPoint(d("2026-12-14"), d("2026-12-20"), 6, 3), TrendUnit.WEEK))
        assertEquals("11/30", Formatting.trendLabel(TrendPoint(d("2026-11-30"), d("2026-12-06"), 0, 0), TrendUnit.WEEK))
        assertEquals("12月", Formatting.trendLabel(TrendPoint(d("2026-12-01"), d("2026-12-31"), 19, 10), TrendUnit.MONTH))
    }

    @Test fun `target summaries`() {
        assertEquals("仅打卡", Formatting.targetSummary(config()))
        assertEquals("数量 · 每次 50 个", Formatting.targetSummary(config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)))
        assertEquals("数量 · 每次 5 次", Formatting.targetSummary(config(valueType = ValueType.COUNT, targetValue = 5.0)))
        assertEquals("数量 · 不设目标", Formatting.targetSummary(config(valueType = ValueType.COUNT, unit = "个")))
        assertEquals("时长 · 每次 30 分钟", Formatting.targetSummary(config(valueType = ValueType.DURATION, targetValue = 30.0)))
        assertEquals("时长 · 不设目标", Formatting.targetSummary(config(valueType = ValueType.DURATION)))
    }

    @Test fun `minutes are formatted as hours and minutes`() {
        assertEquals("1 小时 30 分钟", Formatting.value(90.0, "分钟"))
        assertEquals("2 小时", Formatting.value(120.0, "分钟"))
    }
```

- `StatsCalculator.planTotals`：从 `plan.startDate` 到 `today` 逐天（`startDate` 晚于 `today` 时结果是 `PlanTotals(0, null)`）。只算 `ScheduleRules.isActive(history, day)` 为 true 的日子。`doneCount`：当天配置的排期是 `WEEKLY_TIMES` 时有记录就加 1；其他排期当天 `itemState(…) == DONE` 才加 1。`totalValue`：当前配置（`plan.config`）的 `valueType` 是 `NONE` 时是 null；否则是这些进行中的日子上 `log.value` 之和（全是 null 时是 null）。
- `ObservePlanDetail.observe`：`today.flatMapLatest { day -> planRepository.observeHistories().map { list -> list.firstOrNull { it.plan.id == planId }?.let { build(it, day) } } }`。`flatMapLatest` 需要 `@OptIn(ExperimentalCoroutinesApi::class)`（后面任务里用到它的地方同样加）。
- `PlanDetailViewModel` 的状态组装：`_today = MutableStateFlow(LocalDate.now(clock))`、`_overlay: MutableStateFlow<Overlay>`（`confirm`、`sheet`、`message`、`deleted`）；`observePlanDetail.observe(planId, _today).map { … loaded = true … }` 与 `_overlay` 合并成 `uiState`，`stateIn(viewModelScope, SharingStarted.Eagerly, …)`。`refreshToday()` 把 `_today` 设成 `LocalDate.now(clock)`。
- 操作：
  - `requestPause()` → `ConfirmRequest(PAUSE, "暂停计划？", "从今天起不再出现在今日页，暂停期间的记录不计入统计。", "暂停")`。
  - `requestEnd()` → `ConfirmRequest(END, "结束计划？", "结束后不再出现在今日页，已有的历史照常保留。", "结束")`。
  - `requestDelete()` → `viewModelScope.launch { val n = planUseCases.countLogs(planId); confirm = ConfirmRequest(DELETE, "删除计划？", "会同时删除 $n 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。", "删除") }`。
  - `confirm()` → 关掉确认框；PAUSE → `planUseCases.setStatus(planId, PAUSED, LocalDate.now(clock))`；END → `setStatus(planId, ENDED, …)`；DELETE → `planUseCases.delete(planId)`，成功 `deleted = true`；失败写 `message = 异常消息`。
  - `resume()` → `planUseCases.setStatus(planId, ACTIVE, LocalDate.now(clock))`，失败写 `message = 异常消息`（比如暂停期间过了截止日期：“截止日期已过，请先修改截止日期或去掉截止日期”）。
  - `openDay(date)`：从当前 `data.history` 取 `ScheduleRules.effective(history, date)?.config`，拿不到就返回。`valueType == NONE` → `recordProgress.toggleCheckIn(planId, date)`。否则 `log = history.logs[date]`，打开 `ValueSheetState(planId, date, plan.title, config.valueType, config.valueType.displayUnit(config.unit), config.targetValue, hasRecord = log != null, input = log?.value?.let { Formatting.number(it) } ?: "", error = null)`。
  - `onSheetSave`、`onSheetQuick`、`onSheetFillTarget`、`onSheetClear` 与今日页同一套规则（Task 11），成功关弹层，失败写进 `sheet.error`；`onSheetDismiss` 关弹层；`onSheetInput` 更新输入并清错误。
- `AppContainer` 加：`val observePlanDetail = ObservePlanDetail(planRepository)`、`fun planDetailViewModel(planId: Long) = PlanDetailViewModel(planId, observePlanDetail, planUseCases, recordProgress, clock)`。
- `AppNavHost` 的 `PLAN_DETAIL`：`val planId = requireNotNull(entry.arguments).getLong("planId")`；`PlanDetailScreen(vm, onEdit = { navController.navigate(Routes.planEdit(planId)) }, onDeleted = { navController.popBackStack() })`，返回同样 `popBackStack()`。

界面：

- `ConfirmDialog`：`AlertDialog`（`testTag("confirm-dialog")`），标题、正文，确认按钮（`testTag("confirm-ok")`，文字是 `confirmLabel`），取消按钮（`testTag("confirm-cancel")`，“取消”）。
- `HistoryHeatmap`：把 `cells` 按周排成列、周一到周日排成 7 行。第一列的周一是 `cells.first().date` 所在周的周一；列数是 `(cells.last().date - 周一) / 7 + 1`；格子里没有日期的位置放等大的空白方块。每格 14.dp，`padding(1.dp)`，`clip(RoundedCornerShape(3.dp))`。颜色：DONE `primary`；PARTIAL `primary.copy(alpha = 0.45f)`；MISSED `surfaceVariant`（中性色）；EXCLUDED 透明。`state != EXCLUDED` 的格子 `clickable { onCellClick(cell.date) }`，每格 `testTag("history-cell-" + date)`。
- `BarChart`：`Row(fillMaxWidth)`，每个 `Bar` 一列（`weight(1f)`，`testTag(bar.tag)`）：上方是固定高度 120.dp 的 `Box`，里面按 `rate` 画一根 `primary` 色圆角柱（宽度占 60%，高度是盒高的 `rate / 100`；`rate == 0` 不画柱；`rate == null` 在底部画一条 2.dp 高的 `surfaceVariant` 线），下方是 `label`（`labelSmall`）。
- `PlanDetailScreen(viewModel, onEdit, onBack, onDeleted)`：`collectAsStateWithLifecycle`；`LifecycleResumeEffect(Unit) { viewModel.refreshToday(); onPauseOrDispose { } }`；`LaunchedEffect(state.deleted) { if (state.deleted) onDeleted() }`。
- `PlanDetailContent(state, actions)`，`PlanDetailActions(onBack, onEdit: () -> Unit, onPause, onResume, onEnd, onDelete, onConfirm, onDismissConfirm, onMessageShown, onDayClick: (LocalDate) -> Unit, onSheetInput, onSheetSave, onSheetQuick, onSheetFillTarget, onSheetClear, onSheetDismiss)`，默认 `{}`：
  - 根 `Scaffold`（`testTag("page-plan-detail")`），顶栏标题是计划的名称（没有数据时“计划详情”），左侧返回图标。
  - `data == null`：`loaded` 时中间显示 `Text("计划不存在")`，否则空。
  - 概览：`scheduleSummary`、`targetSummary`、`weekProgress`、`stage`（非 null 时）各一行；`Text("本周进度")` 小标题可省，文案直接显示。
  - 历史：`Text("最近三个月的记录")` + `HistoryHeatmap(data.cells, onCellClick = actions.onDayClick)`。
  - 趋势：`Text("最近 12 周")` + `BarChart(data.trend.mapIndexed { i, p -> Bar(Formatting.trendLabel(p, TrendUnit.WEEK), StatsCalculator.completionRate(p.due, p.done), "trend-bar-$i") })`。
  - 累计：`Text("累计完成 ${data.totalDone} 次")`；`totalValue != null` 时 `Text("累计 " + totalValueText(data))`，其中 `valueType == DURATION` 用 `Formatting.duration(value)`，否则 `Formatting.value(value, valueType.displayUnit(unit))`。
  - 操作按钮（按 `data.status`）：ACTIVE → “编辑”（`testTag("detail-edit")`）、“暂停”（`detail-pause`）、“结束”（`detail-end`）、“删除”（`detail-delete`）；PAUSED → “编辑”、“恢复”（`detail-resume`）、“结束”、“删除”；ENDED → “编辑”、“删除”。编辑调 `actions.onEdit()`。
  - `state.message != null` 时显示一行文字（`testTag("detail-message")`）和 `TextButton("知道了")`（调 `onMessageShown`）。
  - `state.confirm != null` 时显示 `ConfirmDialog(confirm.title, confirm.text, confirm.confirmLabel, actions.onConfirm, actions.onDismissConfirm)`；`state.sheet != null` 时显示 `ValueSheet`。

- [ ] **Step 1: Write the failing tests**

`domain/stats/PlanTotalsTest.kt`：

```kotlin
package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanTotalsTest {
    private val today = d("2026-12-19")

    @Test fun `done days are counted with the config of each day, partial values join the total`() {
        val h = history(
            d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0),
            logs = logs(1, d("2026-12-10") to 50.0, d("2026-12-11") to 30.0, d("2026-12-12") to 60.0),
        )
        assertEquals(PlanTotals(2, 140.0), StatsCalculator.planTotals(h, today))
    }

    @Test fun `a check-in plan has a count and no total value`() {
        val h = history(d("2026-12-01") to config(), logs = logs(1, d("2026-12-10") to null, d("2026-12-11") to null))
        assertEquals(PlanTotals(2, null), StatsCalculator.planTotals(h, today))
    }

    @Test fun `weekly times plans count every recorded day and paused days are excluded`() {
        val weekly = config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3)
        val h = history(
            d("2026-12-01") to weekly,
            d("2026-12-15") to weekly.copy(status = PlanStatus.PAUSED),
            logs = logs(1, d("2026-12-10") to null, d("2026-12-11") to null, d("2026-12-15") to null, d("2026-12-16") to null),
        )
        assertEquals(PlanTotals(2, null), StatsCalculator.planTotals(h, today))
    }

    @Test fun `records after today are not counted`() {
        val h = history(d("2026-12-01") to config(), logs = logs(1, d("2026-12-18") to null, d("2026-12-20") to null))
        assertEquals(PlanTotals(1, null), StatsCalculator.planTotals(h, today))
    }
}
```

`ui/plans/PlanDetailViewModelTest.kt`：

```kotlin
package com.dailyprogress.app.ui.plans

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.d
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class PlanDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private fun state(vm: PlanDetailViewModel) = vm.uiState.value
    private val count50 = PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0)

    private suspend fun countPlanWithLogs(): Long {
        val id = container.planRepository.create(count50, d("2026-12-01"))
        container.progressRepository.save(id, d("2026-12-10"), 50.0)
        container.progressRepository.save(id, d("2026-12-11"), 30.0)
        return id
    }

    @Test fun `the detail shows the overview, totals, history cells, and trend`() = runTest(main.dispatcher) {
        val id = countPlanWithLogs()
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        val data = state(vm).data!!
        assertEquals(PlanStatus.ACTIVE, data.status)
        assertEquals("每天 · 50 个", data.scheduleSummary)
        assertEquals("数量 · 每次 50 个", data.targetSummary)
        assertEquals("本周 已记 0/6", data.weekProgress)
        assertNull(data.stage)
        assertEquals(80, data.cells.size)                                  // 10-01 到 12-19
        assertEquals(HistoryCellState.DONE, data.cells.first { it.date == d("2026-12-10") }.state)
        assertEquals(HistoryCellState.PARTIAL, data.cells.first { it.date == d("2026-12-11") }.state)
        assertEquals(HistoryCellState.MISSED, data.cells.first { it.date == d("2026-12-12") }.state)
        assertEquals(HistoryCellState.EXCLUDED, data.cells.first { it.date == d("2026-11-30") }.state)
        assertEquals(12, data.trend.size)
        assertEquals(1, data.totalDone)
        assertEquals(80.0, data.totalValue!!, 0.0)
        assertTrue(state(vm).loaded)
    }

    @Test fun `pause, end, and delete ask for confirmation first`() = runTest(main.dispatcher) {
        val id = countPlanWithLogs()
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.requestPause(); advanceUntilIdle()
        assertEquals(ConfirmKind.PAUSE, state(vm).confirm?.kind)
        assertEquals("暂停计划？", state(vm).confirm?.title)
        vm.dismissConfirm()
        assertNull(state(vm).confirm)
        assertEquals(PlanStatus.ACTIVE, state(vm).data!!.status)

        vm.requestPause(); vm.confirm(); advanceUntilIdle()
        assertNull(state(vm).confirm)
        assertEquals(PlanStatus.PAUSED, state(vm).data!!.status)

        vm.requestEnd(); vm.confirm(); advanceUntilIdle()
        assertEquals(PlanStatus.ENDED, state(vm).data!!.status)

        vm.requestDelete(); advanceUntilIdle()
        assertEquals("会同时删除 2 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。", state(vm).confirm?.text)
        vm.confirm(); advanceUntilIdle()
        assertTrue(state(vm).deleted)
        assertNull(container.planRepository.get(id))
    }

    @Test fun `resume takes effect immediately without a confirmation`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50, d("2026-12-01"))
        container.planRepository.setStatus(id, PlanStatus.PAUSED, d("2026-12-10"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        assertEquals(PlanStatus.PAUSED, state(vm).data!!.status)

        vm.resume(); advanceUntilIdle()
        assertNull(state(vm).confirm)
        assertEquals(PlanStatus.ACTIVE, state(vm).data!!.status)
    }

    @Test fun `a paused plan whose end date has passed says why it cannot resume`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50.copy(endDate = d("2026-12-18")), d("2026-12-01"))
        container.planRepository.setStatus(id, PlanStatus.PAUSED, d("2026-12-10"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.resume(); advanceUntilIdle()
        assertEquals("截止日期已过，请先修改截止日期或去掉截止日期", state(vm).message)
        assertEquals(PlanStatus.PAUSED, state(vm).data!!.status)
        vm.messageShown()
        assertNull(state(vm).message)
    }

    @Test fun `tapping a past day of a count plan edits that day's record`() = runTest(main.dispatcher) {
        val id = countPlanWithLogs()
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.openDay(d("2026-12-11")); advanceUntilIdle()
        assertEquals("30", state(vm).sheet!!.input)
        assertTrue(state(vm).sheet!!.hasRecord)
        vm.onSheetInput("abc"); vm.onSheetSave(); advanceUntilIdle()
        assertEquals("请输入数字", state(vm).sheet?.error)
        vm.onSheetInput("50"); vm.onSheetSave(); advanceUntilIdle()
        assertNull(state(vm).sheet)
        val data = state(vm).data!!
        assertEquals(HistoryCellState.DONE, data.cells.first { it.date == d("2026-12-11") }.state)
        assertEquals(2, data.totalDone)
        assertEquals(100.0, data.totalValue!!, 0.0)
    }

    @Test fun `tapping a day of a check-in plan toggles that day`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(PlanInput("早起", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()

        vm.openDay(d("2026-12-18")); advanceUntilIdle()
        assertNull(state(vm).sheet)
        assertEquals(HistoryCellState.DONE, state(vm).data!!.cells.first { it.date == d("2026-12-18") }.state)
        vm.openDay(d("2026-12-18")); advanceUntilIdle()
        assertEquals(HistoryCellState.MISSED, state(vm).data!!.cells.first { it.date == d("2026-12-18") }.state)
    }

    @Test fun `midnight rollover moves an expired stage plan to ended after refresh`() = runTest(main.dispatcher) {
        val id = container.planRepository.create(count50.copy(endDate = d("2026-12-19")), d("2026-12-01"))
        val vm = container.planDetailViewModel(id); advanceUntilIdle()
        assertEquals(PlanStatus.ACTIVE, state(vm).data!!.status)

        clock.advance(Duration.ofHours(14))
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(PlanStatus.ENDED, state(vm).data!!.status)
    }
}
```

`ui/plans/PlanDetailScreenTest.kt`：

```kotlin
package com.dailyprogress.app.ui.plans

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import com.dailyprogress.app.domain.stats.TrendPoint
import com.dailyprogress.app.domain.usecase.plan.PlanDetailData
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private val cells = listOf(PlanHistoryCell(d("2026-12-14"), HistoryCellState.MISSED), PlanHistoryCell(d("2026-12-15"), HistoryCellState.DONE))

    private fun data(status: PlanStatus): PlanDetailData {
        val h = history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, status = status), logs = logs(1, d("2026-12-15") to 50.0))
        return PlanDetailData(plan = h.plan, history = h, status = status, scheduleSummary = "每天 · 50 个", targetSummary = "数量 · 每次 50 个",
            weekProgress = "本周 已记 1/6", stage = null, cells = cells, trend = listOf(TrendPoint(d("2026-12-14"), d("2026-12-20"), 6, 1)), totalDone = 1, totalValue = 50.0)
    }
    private fun state(status: PlanStatus = PlanStatus.ACTIVE, confirm: ConfirmRequest? = null) =
        PlanDetailUiState(data = data(status), loaded = true, confirm = confirm, sheet = null, message = null, deleted = false)

    @Test fun `an active plan shows the overview, totals, trend, and all actions`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions()) } }
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("每天 · 50 个").assertIsDisplayed()
        compose.onNodeWithText("数量 · 每次 50 个").assertIsDisplayed()
        compose.onNodeWithText("本周 已记 1/6").assertIsDisplayed()
        compose.onNodeWithText("最近 12 周").assertIsDisplayed()
        compose.onNodeWithText("累计完成 1 次").assertIsDisplayed()
        compose.onNodeWithText("累计 50 个").assertIsDisplayed()
        compose.onNodeWithTag("trend-bar-0").assertExists()
        compose.onNodeWithTag("detail-edit").assertExists()
        compose.onNodeWithTag("detail-pause").assertExists()
        compose.onNodeWithTag("detail-end").assertExists()
        compose.onNodeWithTag("detail-delete").assertExists()
        compose.onNodeWithTag("detail-resume").assertDoesNotExist()
    }

    @Test fun `a paused plan offers resume and an ended plan offers only edit and delete`() {
        var resumed = 0
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(PlanStatus.PAUSED), PlanDetailActions(onResume = { resumed++ })) } }
        compose.onNodeWithTag("detail-resume").performClick()
        assertEquals(1, resumed)
        compose.onNodeWithTag("detail-pause").assertDoesNotExist()
    }

    @Test fun `an ended plan has no pause, resume, or end buttons`() {
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(PlanStatus.ENDED), PlanDetailActions()) } }
        compose.onNodeWithTag("detail-edit").assertExists()
        compose.onNodeWithTag("detail-delete").assertExists()
        compose.onNodeWithTag("detail-pause").assertDoesNotExist()
        compose.onNodeWithTag("detail-resume").assertDoesNotExist()
        compose.onNodeWithTag("detail-end").assertDoesNotExist()
    }

    @Test fun `clicking a history cell passes its date and edit calls back`() {
        var clicked: LocalDate? = null
        var edited = 0
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(), PlanDetailActions(onEdit = { edited++ }, onDayClick = { clicked = it })) } }
        compose.onNodeWithTag("history-cell-2026-12-15").performClick()
        assertEquals(d("2026-12-15"), clicked)
        compose.onNodeWithTag("detail-edit").performClick()
        assertEquals(1, edited)
    }

    @Test fun `the confirm dialog shows the delete message and calls back`() {
        var confirmed = 0
        val request = ConfirmRequest(ConfirmKind.DELETE, "删除计划？", "会同时删除 2 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。", "删除")
        compose.setContent { DailyProgressTheme { PlanDetailContent(state(confirm = request), PlanDetailActions(onConfirm = { confirmed++ })) } }
        compose.onNodeWithText("会同时删除 2 条执行记录，删除后不可恢复。想保留历史，可以用“结束”。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-ok").performClick()
        assertEquals(1, confirmed)
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.PlanTotalsTest" --tests "com.dailyprogress.app.ui.plans.PlanDetail*"`
Expected: FAILED，编译错误 `Unresolved reference: PlanTotals`、`PlanDetailViewModel` 等。

- [ ] **Step 3: Implement the domain additions and components, then the ViewModel, the screen, and the wiring**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.*" --tests "com.dailyprogress.app.ui.plans.*"`
Expected: PASS（`PlanTotalsTest` 4 个、`PlanDetailViewModelTest` 7 个、`PlanDetailScreenTest` 5 个用例；`FormattingTest` 10 个）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(plans): 计划详情：历史热力图、趋势、累计与状态操作"
```

---

### Task 15: 统计（数据与日视图）

统计页的顶部切换（日、周、月）、前后箭头和“回到今天”，日视图的月历热力图和选中日的概览、条目。对应 PRD 5.1–5.3 的日和 5.4。周、月视图的界面在第 16 个任务补上，数据在这里一次算好。

**Files:**
- Create: `…/main/…/domain/usecase/stats/ObserveStats.kt`
- Create: `…/main/…/ui/components/HeatmapCalendar.kt`
- Create: `…/main/…/ui/stats/StatsViewModel.kt`
- Create: `…/main/…/ui/stats/StatsScreen.kt`
- Modify: `…/main/…/di/AppContainer.kt`（加 `observeStats`、`statsViewModel()`）
- Modify: `…/main/…/ui/navigation/AppNavHost.kt`（`STATS` 换成 `StatsScreen`）
- Test: `…/test/…/domain/usecase/stats/ObserveStatsTest.kt`
- Test: `…/test/…/ui/stats/StatsViewModelTest.kt`
- Test: `…/test/…/ui/stats/StatsScreenTest.kt`

**Interfaces:**
- Consumes: `StatsCalculator.monthHeatmap`、`historyCells`、`dayStats`、`periodStats`、`trend`、`completionRate`（Task 4–6），`Periods.weekOf`、`monthOf`、`shift`（Task 5），`Formatting`（Task 6、14），`TestEnv`、`MutableClock`、`MainDispatcherRule`（Task 11、8），`EmptyState`（Task 11）。
- Produces:

```kotlin
package com.dailyprogress.app.domain.usecase.stats

data class DayViewData(val month: YearMonth, val heatmap: List<HeatmapCell>, val selected: DayStats)
data class PeriodViewData(val unit: TrendUnit, val range: DateRange, val stats: PeriodStats, val trend: List<TrendPoint>)
data class StatsData(val isEmpty: Boolean, val today: LocalDate, val anchor: LocalDate, val day: DayViewData, val week: PeriodViewData, val month: PeriodViewData)

class ObserveStats(planRepository: PlanRepository, taskRepository: TaskRepository) {
    fun observe(anchor: Flow<LocalDate>, today: Flow<LocalDate>): Flow<StatsData>
    companion object { fun build(histories: List<PlanHistory>, tasks: List<Task>, anchor: LocalDate, today: LocalDate): StatsData }
}

package com.dailyprogress.app.ui.components

@Composable fun HeatmapCalendar(month: YearMonth, cells: List<HeatmapCell>, selected: LocalDate, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier)

package com.dailyprogress.app.ui.stats

enum class StatsTab { DAY, WEEK, MONTH }
data class StatsUiState(val tab: StatsTab, val today: LocalDate, val anchor: LocalDate, val data: StatsData?)

class StatsViewModel(observeStats: ObserveStats, clock: Clock) : ViewModel() {
    val uiState: StateFlow<StatsUiState>
    fun selectTab(tab: StatsTab)
    fun selectDate(date: LocalDate)                        // 日视图点日历的某一天：anchor 就是这个日期
    fun previous(); fun next()                             // 按当前 tab 移动：日 ±1 天，周 ±7 天，月 ±1 月（月末取月末，见 Periods.shift）
    fun backToToday()                                      // anchor = today（周视图是本周，月视图是本月）
    fun refreshToday()                                     // 重读时钟；anchor 原来是旧“今天”时跟到新“今天”
}
```

- `ObserveStats.build`：`isEmpty = histories.isEmpty() && tasks.isEmpty()`。`day = DayViewData(YearMonth.from(anchor), monthHeatmap(YearMonth.from(anchor), today, histories, tasks), dayStats(anchor, today, histories, tasks))`。`week = PeriodViewData(WEEK, weekOf(anchor), periodStats(周一的日期, 周日的日期, today, histories, tasks), trend(WEEK, 8, anchor, today, histories, tasks))`。`month` 同理：`monthOf(anchor)`、`trend(MONTH, 6, anchor, …)`。
- `ObserveStats.observe`：`combine(planRepository.observeHistories(), taskRepository.observeTasks(), anchor, today) { h, t, a, td -> build(h, t, a, td) }`。
- `StatsViewModel`：`_today = MutableStateFlow(LocalDate.now(clock))`、`_anchor = MutableStateFlow(_today.value)`、`_tab = MutableStateFlow(StatsTab.DAY)`；`uiState = combine(_tab, _today, _anchor, observeStats.observe(_anchor, _today)) { … }.stateIn(viewModelScope, SharingStarted.Eagerly, …)`。`refreshToday()`：`newToday = LocalDate.now(clock)`；`_anchor` 原来等于旧 `_today` 时把 `_anchor` 也设成 `newToday`。
- `AppContainer` 加：`val observeStats = ObserveStats(planRepository, taskRepository)`、`fun statsViewModel() = StatsViewModel(observeStats, clock)`。
- `AppNavHost` 的 `STATS`：`StatsScreen(vm, onOpenPlan = { navController.navigate(Routes.planDetail(it)) }, onNewPlan = { navController.navigate(Routes.PLAN_NEW) }, onOpenSettings = { navController.navigate(Routes.SETTINGS) })`。

界面：

- `StatsScreen(viewModel, onOpenPlan, onNewPlan, onOpenSettings)`：`collectAsStateWithLifecycle` + `LifecycleResumeEffect(Unit) { viewModel.refreshToday(); onPauseOrDispose { } }`。
- `StatsActions(onSelectTab: (StatsTab) -> Unit, onSelectDate: (LocalDate) -> Unit, onPrevious, onNext, onBackToToday, onOpenPlan: (Long) -> Unit, onNewPlan, onOpenSettings)`，默认 `{}`。
- `StatsContent(state: StatsUiState, actions: StatsActions)`：根 `Scaffold`（`testTag("page-stats")`），顶栏标题“统计”，右侧设置图标。内容区：
  - 顶部 `PrimaryTabRow`（或 `TabRow`）三个 `Tab`：“日”“周”“月”，`testTag("stats-tab-day")` 等（小写），`selected = state.tab == …`，点击调 `actions.onSelectTab`。
  - `state.data == null` 时其余不画。
  - `data.isEmpty` → `EmptyState("还没有计划，先去新建一个吧。", "新建计划", actions.onNewPlan)`，下面的 tab 内容都不画。
  - `data` 非空且 `tab == DAY` → 日视图；`WEEK`、`MONTH` 留给第 16 个任务（本任务里 `when` 的这两个分支为空）。
- 日视图 `DayView(data: DayViewData, today: LocalDate, anchor: LocalDate, actions)`：
  - 一行：`IconButton`（`Icons.AutoMirrored.Filled.ArrowBack`，“前一天”）+ `Text(Formatting.monthLabel(data.month), style = titleMedium, Modifier.testTag("stats-title"))` + `IconButton`（`Icons.AutoMirrored.Filled.ArrowForward`，“后一天”）。`anchor != today` 时下面一个 `TextButton("回到今天")`（`testTag("stats-back-to-today")`）。
  - `HeatmapCalendar(data.month, data.heatmap, data.selected.date, actions.onSelectDate)`。
  - 选中日概览：`Text(Formatting.dayTitle(data.selected.date, today))`；`Text(Formatting.rate(data.selected.due, data.selected.done), Modifier.testTag("stats-rate"))`（如“1/2 · 50%”，没有应做项时是“本期没有应做项”）；`data.selected.totals` 每个一行 `Text(Formatting.value(it.total, it.unit))`。
  - 条目列表：`data.selected.items` 每个一行 `Row`（`fillMaxWidth`，`testTag("stats-item-" + item.refId)`，只有 `item.kind == PLAN` 时 `clickable { actions.onOpenPlan(item.refId) }`）：标题；状态文字（DONE “完成”、PARTIAL “部分完成”、MISSED “未完成”、null 空串）；数值文字：`value != null` 且有目标时 `Formatting.number(value) + "/" + Formatting.value(target, valueType.displayUnit(unit))`，有值无目标时 `"已记 " + Formatting.value(value, valueType.displayUnit(unit))`，否则空串。
- `HeatmapCalendar`：`Column(modifier)`。第一行 7 个 `Text`：“一”“二”“三”“四”“五”“六”“日”，各 `Modifier.weight(1f)`、居中、`labelSmall`。把 `cells` 前面补 `month.atDay(1).dayOfWeek.value - 1` 个空位后按 7 个一行分组，每组一个 `Row`，每格 `Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp))`，行尾不足 7 个补空 `Box(Modifier.weight(1f))`。有日期的格子：
  - 颜色：`isFuture` → 透明底加 1.dp `outlineVariant` 边框；`due == 0` → `surfaceVariant`；否则按 `done / due`：小于 0.25 → `primary.copy(alpha = 0.25f)`，小于 0.5 → 0.45f，小于 0.75 → 0.65f，其余 `primary`。圆角 6.dp。
  - 格子中间是日期数字（`labelSmall`）。
  - `date == selected` 时外加 2.dp `primary` 边框。
  - `!isFuture` 时 `clickable { onSelect(cell.date) }`。
  - `testTag("heat-" + cell.date)`。

- [ ] **Step 1: Write the failing tests**

`domain/usecase/stats/ObserveStatsTest.kt`：

```kotlin
package com.dailyprogress.app.domain.usecase.stats

import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth

class ObserveStatsTest {
    private val today = d("2026-12-19")      // 周六
    private val started = d("2026-12-01") to config()

    @Test fun `the day view is for the month of the anchor and the selected day is the anchor`() {
        val h = history(started, logs = logs(1, d("2026-12-15") to null))
        val data = ObserveStats.build(listOf(h), emptyList(), anchor = d("2026-12-15"), today = today)
        assertFalse(data.isEmpty)
        assertEquals(YearMonth.of(2026, 12), data.day.month)
        assertEquals(31, data.day.heatmap.size)
        assertEquals(d("2026-12-15"), data.day.selected.date)
        assertEquals(1, data.day.selected.done)

        val october = ObserveStats.build(listOf(h), emptyList(), anchor = d("2026-10-20"), today = today)
        assertEquals(YearMonth.of(2026, 10), october.day.month)
        assertEquals(31, october.day.heatmap.size)
        assertEquals(0, october.day.selected.due)                          // 计划还没开始
    }

    @Test fun `the week view covers Monday to Sunday and counts daily plans only up to today`() {
        val h = history(started)
        val week = ObserveStats.build(listOf(h), emptyList(), anchor = d("2026-12-17"), today = d("2026-12-17")).week
        assertEquals(TrendUnit.WEEK, week.unit)
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), week.range)
        assertEquals(4, week.stats.due)                                    // 14 到 17
        assertEquals(8, week.trend.size)
    }

    @Test fun `the month view covers the calendar month with a six-month trend`() {
        val month = ObserveStats.build(listOf(history(started)), emptyList(), anchor = today, today = today).month
        assertEquals(TrendUnit.MONTH, month.unit)
        assertEquals(DateRange(d("2026-12-01"), d("2026-12-31")), month.range)
        assertEquals(19, month.stats.due)
        assertEquals(6, month.trend.size)
        assertEquals(d("2026-12-01"), month.trend.last().from)
    }

    @Test fun `a weekly times plan in the current week counts the whole week`() {
        val h = history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3))
        val week = ObserveStats.build(listOf(h), emptyList(), anchor = today, today = today).week
        assertEquals(3, week.stats.due)
    }

    @Test fun `there is nothing to show without plans or tasks`() {
        assertTrue(ObserveStats.build(emptyList(), emptyList(), today, today).isEmpty)
        assertFalse(ObserveStats.build(emptyList(), listOf(task(1, "取快递", today)), today, today).isEmpty)
    }
}
```

`ui/stats/StatsViewModelTest.kt`：

```kotlin
package com.dailyprogress.app.ui.stats

import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import com.dailyprogress.app.testutil.d
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class StatsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-19T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private lateinit var container: AppContainer
    private val today = d("2026-12-19")      // 周六

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.database.close() }

    private suspend fun countPlanDoneToday(): Long {
        val id = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"))
        container.progressRepository.save(id, today, 50.0)
        return id
    }

    @Test fun `the day tab shows the month heatmap and the selected day with its items`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        val s = vm.uiState.value
        assertEquals(StatsTab.DAY, s.tab)
        val data = s.data!!
        assertEquals(YearMonth.of(2026, 12), data.day.month)
        assertEquals(31, data.day.heatmap.size)
        assertEquals(today, data.day.selected.date)
        assertEquals(1, data.day.selected.done)
        assertEquals("背单词", data.day.selected.items.single().title)
    }

    @Test fun `selecting a calendar day shows that day`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.selectDate(d("2026-12-17")); advanceUntilIdle()
        assertEquals(d("2026-12-17"), vm.uiState.value.anchor)
        assertEquals(d("2026-12-17"), vm.uiState.value.data!!.day.selected.date)
        assertEquals(0, vm.uiState.value.data!!.day.selected.done)
        assertEquals(1, vm.uiState.value.data!!.day.selected.due)
    }

    @Test fun `the week and month tabs show the period stats and the trend`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.selectTab(StatsTab.WEEK); advanceUntilIdle()
        val week = vm.uiState.value.data!!.week
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), week.range)
        assertEquals(6, week.stats.due)                                   // 14 到 19
        assertEquals(8, week.trend.size)
        vm.selectTab(StatsTab.MONTH); advanceUntilIdle()
        val month = vm.uiState.value.data!!.month
        assertEquals(DateRange(d("2026-12-01"), d("2026-12-31")), month.range)
        assertEquals(19, month.stats.due)
        assertEquals(6, month.trend.size)
    }

    @Test fun `previous and next move by day, week, or month, and back to today returns`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        vm.previous(); advanceUntilIdle()
        assertEquals(d("2026-12-18"), vm.uiState.value.anchor)
        vm.next(); vm.next(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), vm.uiState.value.anchor)
        vm.backToToday(); advanceUntilIdle()
        assertEquals(today, vm.uiState.value.anchor)

        vm.selectTab(StatsTab.WEEK); vm.previous(); advanceUntilIdle()
        assertEquals(d("2026-12-12"), vm.uiState.value.anchor)
        assertEquals(DateRange(d("2026-12-07"), d("2026-12-13")), vm.uiState.value.data!!.week.range)

        vm.selectTab(StatsTab.MONTH); vm.selectDate(today); vm.previous(); vm.next(); vm.next(); advanceUntilIdle()
        assertEquals(YearMonth.of(2027, 1), YearMonth.from(vm.uiState.value.anchor))
        assertEquals(DateRange(d("2027-01-01"), d("2027-01-31")), vm.uiState.value.data!!.month.range)
    }

    @Test fun `midnight rollover moves the anchor forward when it was on today`() = runTest(main.dispatcher) {
        countPlanDoneToday()
        val vm = container.statsViewModel(); advanceUntilIdle()
        clock.advance(Duration.ofHours(14))                               // 上海 12-20 00:00
        vm.refreshToday(); advanceUntilIdle()
        assertEquals(d("2026-12-20"), vm.uiState.value.today)
        assertEquals(d("2026-12-20"), vm.uiState.value.anchor)
    }

    @Test fun `with no plans or tasks the state says there is nothing to show`() = runTest(main.dispatcher) {
        val vm = container.statsViewModel(); advanceUntilIdle()
        assertTrue(vm.uiState.value.data!!.isEmpty)
    }
}
```

`ui/stats/StatsScreenTest.kt`：

```kotlin
package com.dailyprogress.app.ui.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.*
import com.dailyprogress.app.domain.usecase.stats.DayViewData
import com.dailyprogress.app.domain.usecase.stats.PeriodViewData
import com.dailyprogress.app.domain.usecase.stats.StatsData
import com.dailyprogress.app.testutil.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class StatsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = d("2026-12-19")
    private fun dayItem(refId: Long, title: String, state: ItemState?, value: Double? = null) =
        DayItem(ItemKind.PLAN, refId, title, ValueType.COUNT, "个", 50.0, value, state)
    private fun data(isEmpty: Boolean = false): StatsData {
        val heat = (1..31).map { HeatmapCell(d("2026-12-%02d".format(it)), if (it <= 19) 1 else 0, if (it <= 19) 1 else 0, it > 19) }
        val selected = DayStats(today, 2, 1, listOf(dayItem(1, "背单词", ItemState.DONE, 50.0), dayItem(2, "阅读", ItemState.PARTIAL, 20.0)), emptyList(), listOf(UnitTotal("个", 70.0)))
        val empty = PeriodStats(d("2026-12-14"), d("2026-12-20"), 0, 0, emptyList(), 0, 0, emptyList())
        return StatsData(isEmpty, today, today, DayViewData(YearMonth.of(2026, 12), heat, selected),
            PeriodViewData(TrendUnit.WEEK, DateRange(d("2026-12-14"), d("2026-12-20")), empty, emptyList()),
            PeriodViewData(TrendUnit.MONTH, DateRange(d("2026-12-01"), d("2026-12-31")), empty, emptyList()))
    }
    private fun uiState(data: StatsData, tab: StatsTab = StatsTab.DAY, anchor: LocalDate = today) = StatsUiState(tab, today, anchor, data)

    @Test fun `the day tab shows the heatmap, the rate, totals, and items`() {
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions()) } }
        compose.onNodeWithText("2026年12月").assertIsDisplayed()
        compose.onNodeWithTag("heat-2026-12-19").assertExists()
        compose.onNodeWithText("今天 · 12月19日 周六").assertIsDisplayed()
        compose.onNodeWithText("1/2 · 50%").assertIsDisplayed()
        compose.onNodeWithText("70 个").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("完成").assertIsDisplayed()
        compose.onNodeWithText("部分完成").assertIsDisplayed()
        compose.onNodeWithText("50/50 个").assertIsDisplayed()
        compose.onNodeWithText("20/50 个").assertIsDisplayed()
    }

    @Test fun `tapping a day and a plan item calls back`() {
        var selected: LocalDate? = null
        var opened: Long? = null
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions(onSelectDate = { selected = it }, onOpenPlan = { opened = it })) } }
        compose.onNodeWithTag("heat-2026-12-15").performClick()
        assertEquals(d("2026-12-15"), selected)
        compose.onNodeWithTag("stats-item-1").performClick()
        assertEquals(1L, opened)
    }

    @Test fun `future days are not clickable`() {
        var selected: LocalDate? = null
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data()), StatsActions(onSelectDate = { selected = it })) } }
        compose.onNodeWithTag("heat-2026-12-25").performClick()
        assertNull(selected)
    }

    @Test fun `tabs and the back-to-today button call back`() {
        var tab: StatsTab? = null
        var back = 0
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data(), anchor = d("2026-12-01")), StatsActions(onSelectTab = { tab = it }, onBackToToday = { back++ })) } }
        compose.onNodeWithTag("stats-tab-week").performClick()
        assertEquals(StatsTab.WEEK, tab)
        compose.onNodeWithTag("stats-tab-month").performClick()
        assertEquals(StatsTab.MONTH, tab)
        compose.onNodeWithTag("stats-back-to-today").performClick()
        assertEquals(1, back)
    }

    @Test fun `an empty state guides to a new plan`() {
        var created = 0
        compose.setContent { DailyProgressTheme { StatsContent(uiState(data(isEmpty = true)), StatsActions(onNewPlan = { created++ })) } }
        compose.onNodeWithText("还没有计划，先去新建一个吧。").assertIsDisplayed()
        compose.onNodeWithText("新建计划").performClick()
        assertEquals(1, created)
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.usecase.stats.ObserveStatsTest" --tests "com.dailyprogress.app.ui.stats.*"`
Expected: FAILED，编译错误 `Unresolved reference: ObserveStats`、`StatsViewModel` 等。

- [ ] **Step 3: Implement `ObserveStats`, `HeatmapCalendar`, `StatsViewModel`, `StatsScreen`, and the wiring**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.usecase.stats.*" --tests "com.dailyprogress.app.ui.stats.*"`
Expected: PASS（`ObserveStatsTest` 5 个、`StatsViewModelTest` 6 个、`StatsScreenTest` 5 个用例）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(stats): 统计页：日视图、月历热力图与日期导航"
```

---

### Task 16: 统计（周、月视图）

周、月视图的概览、分项列表（含“临时任务 n/m”）和趋势柱状图。对应 PRD 5.2、5.3 的周、月和 5.4。数据在 Task 15 已经算好（`PeriodViewData`），这里只加界面和柱状图的横轴标签。

**Files:**
- Modify: `…/main/…/ui/stats/StatsScreen.kt`（`WEEK`、`MONTH` 两个分支换成 `PeriodView`）
- Test: `…/test/…/ui/stats/StatsPeriodScreenTest.kt`

**Interfaces:**
- Consumes: `PeriodViewData`、`StatsData`、`StatsUiState`、`StatsActions`、`StatsContent`（Task 15），`Bar`、`BarChart`（Task 14），`Formatting.rate`、`rangeLabel`、`monthLabel`、`trendLabel`、`duration`、`value`（Task 6、14），`StatsCalculator.completionRate`（Task 5）。
- Produces: 无新类型，只有 `StatsContent` 里周、月两个 tab 的界面。

- `StatsContent` 里 `state.tab` 是 `WEEK` 或 `MONTH` 且 `data` 非空、`!isEmpty` 时画 `PeriodView(unit, view, today, anchor, actions)`：`WEEK` 传 `data.week` 和 `TrendUnit.WEEK`，`MONTH` 传 `data.month` 和 `TrendUnit.MONTH`。
- `PeriodView` 从上到下：
  1. 一行：`IconButton`（`Icons.AutoMirrored.Filled.ArrowBack`）、`Text(标题, style = titleMedium, Modifier.testTag("stats-title"))`、`IconButton`（`Icons.AutoMirrored.Filled.ArrowForward`）。周视图：左箭头 `contentDescription = "上一周"`，右箭头“下一周”，标题 `Formatting.rangeLabel(view.range)`（如“12月14日–12月20日”）；月视图：左“上一个月”、右“下一个月”，标题 `Formatting.monthLabel(YearMonth.from(view.range.from))`（如“2026年12月”）。`anchor != today` 时下面一个 `TextButton`（`testTag("stats-back-to-today")`）：周视图“回到本周”，月视图“回到本月”。
  2. 概览：`view.stats.due == 0` 时 `Text("本期没有应做项", Modifier.testTag("stats-no-due"))`，**不画**分项列表；否则 `Text(Formatting.rate(view.stats.due, view.stats.done), Modifier.testTag("stats-rate"))`，再逐个 `Text(Formatting.value(it.total, it.unit))` 显示 `view.stats.totals`。
  3. 分项（只在 `due > 0` 时）：
     - `view.stats.plans` 每个一行 `Row`（`fillMaxWidth`，`clickable { actions.onOpenPlan(plan.planId) }`，`testTag("stats-plan-" + plan.planId)`）：标题；`Formatting.rate(plan.due, plan.done)`（如“3/6 · 50%”）；`plan.totalValue != null` 时再加一段：`valueType == DURATION` 用 `Formatting.duration(totalValue)`，否则 `Formatting.value(totalValue, valueType.displayUnit(unit))`。
     - `view.stats.tasksDue > 0` 时最后一行 `Text("临时任务 " + tasksDone + "/" + tasksDue, Modifier.testTag("stats-tasks"))`。
  4. 趋势：`Text("最近 8 周")`（周视图）或 `Text("最近 6 个月")`（月视图）；`BarChart(view.trend.mapIndexed { i, p -> Bar(Formatting.trendLabel(p, unit), StatsCalculator.completionRate(p.due, p.done), "stats-bar-$i") })`。

- [ ] **Step 1: Write the failing test**

`ui/stats/StatsPeriodScreenTest.kt`：

```kotlin
package com.dailyprogress.app.ui.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.*
import com.dailyprogress.app.domain.stats.*
import com.dailyprogress.app.domain.usecase.stats.DayViewData
import com.dailyprogress.app.domain.usecase.stats.PeriodViewData
import com.dailyprogress.app.domain.usecase.stats.StatsData
import com.dailyprogress.app.testutil.d
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class StatsPeriodScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = d("2026-12-19")
    private fun period(due: Int, done: Int, plans: List<PlanStats> = emptyList(), tasksDue: Int = 0, tasksDone: Int = 0, totals: List<UnitTotal> = emptyList()) =
        PeriodStats(d("2026-12-14"), d("2026-12-20"), due, done, plans, tasksDue, tasksDone, totals)

    private fun data(week: PeriodStats, month: PeriodStats = week): StatsData {
        val heat = (1..31).map { HeatmapCell(d("2026-12-%02d".format(it)), 0, 0, it > 19) }
        val emptyDay = DayStats(today, 0, 0, emptyList(), emptyList(), emptyList())
        return StatsData(
            isEmpty = false, today = today, anchor = today,
            day = DayViewData(YearMonth.of(2026, 12), heat, emptyDay),
            week = PeriodViewData(TrendUnit.WEEK, DateRange(d("2026-12-14"), d("2026-12-20")), week, listOf(TrendPoint(d("2026-12-14"), d("2026-12-20"), 6, 3))),
            month = PeriodViewData(TrendUnit.MONTH, DateRange(d("2026-12-01"), d("2026-12-31")), month, listOf(TrendPoint(d("2026-12-01"), d("2026-12-31"), 19, 10))),
        )
    }
    private fun uiState(tab: StatsTab, data: StatsData, anchor: LocalDate = today) = StatsUiState(tab, today, anchor, data)

    @Test fun `the week view shows the rate, each plan's progress, the tasks row, and the trend`() {
        val plans = listOf(
            PlanStats(1, "背单词", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 6, 3, 1, 160.0, null),
            PlanStats(2, "健身", ScheduleType.WEEKLY_TIMES, ValueType.NONE, null, null, 3, 2, 0, null, null),
        )
        val s = data(period(due = 9, done = 5, plans = plans, tasksDue = 2, tasksDone = 1, totals = listOf(UnitTotal("个", 150.0))))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s), StatsActions()) } }
        compose.onNodeWithText("12月14日–12月20日").assertIsDisplayed()
        compose.onNodeWithText("5/9 · 56%").assertIsDisplayed()
        compose.onNodeWithText("150 个").assertIsDisplayed()
        compose.onNodeWithText("背单词").assertIsDisplayed()
        compose.onNodeWithText("3/6 · 50%").assertIsDisplayed()
        compose.onNodeWithText("160 个").assertIsDisplayed()
        compose.onNodeWithText("健身").assertIsDisplayed()
        compose.onNodeWithText("2/3 · 67%").assertIsDisplayed()
        compose.onNodeWithText("临时任务 1/2").assertIsDisplayed()
        compose.onNodeWithText("最近 8 周").assertIsDisplayed()
        compose.onNodeWithTag("stats-bar-0").assertExists()
    }

    @Test fun `a period with nothing due shows the message, hides the breakdown, and keeps the trend`() {
        val s = data(period(due = 0, done = 0))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.MONTH, s), StatsActions()) } }
        compose.onNodeWithText("2026年12月").assertIsDisplayed()
        compose.onNodeWithText("本期没有应做项").assertIsDisplayed()
        compose.onNodeWithTag("stats-tasks").assertDoesNotExist()
        compose.onNodeWithText("最近 6 个月").assertIsDisplayed()
    }

    @Test fun `clicking a plan row, the arrows, and back to this week calls back`() {
        var opened: Long? = null
        var prev = 0; var next = 0; var back = 0
        val plans = listOf(PlanStats(1, "背单词", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 6, 3, 1, 160.0, null))
        val s = data(period(due = 6, done = 3, plans = plans))
        compose.setContent {
            DailyProgressTheme { StatsContent(uiState(StatsTab.WEEK, s, anchor = d("2026-12-01")), StatsActions(onOpenPlan = { opened = it }, onPrevious = { prev++ }, onNext = { next++ }, onBackToToday = { back++ })) }
        }
        compose.onNodeWithTag("stats-plan-1").performClick()
        assertEquals(1L, opened)
        compose.onNodeWithContentDescription("上一周").performClick()
        compose.onNodeWithContentDescription("下一周").performClick()
        assertEquals(1, prev); assertEquals(1, next)
        compose.onNodeWithText("回到本周").assertIsDisplayed()
        compose.onNodeWithTag("stats-back-to-today").performClick()
        assertEquals(1, back)
    }

    @Test fun `the month view shows the month label, the month trend, and back to this month`() {
        val s = data(period(due = 19, done = 10), month = period(due = 19, done = 10))
        compose.setContent { DailyProgressTheme { StatsContent(uiState(StatsTab.MONTH, s, anchor = d("2026-11-10")), StatsActions()) } }
        compose.onNodeWithText("2026年12月").assertIsDisplayed()
        compose.onNodeWithText("回到本月").assertIsDisplayed()
        compose.onNodeWithText("最近 6 个月").assertIsDisplayed()
        compose.onNodeWithText("10/19 · 53%").assertIsDisplayed()
        compose.onNodeWithContentDescription("上一个月").assertExists()
        compose.onNodeWithContentDescription("下一个月").assertExists()
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.stats.StatsPeriodScreenTest"`
Expected: FAILED，找不到周、月的节点（`stats-title`、`临时任务 1/2` 等）。

- [ ] **Step 3: Implement `PeriodView` in `StatsScreen.kt` and wire it into `StatsContent`**

- [ ] **Step 4: Run them to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.stats.*"`
Expected: PASS（`StatsPeriodScreenTest` 4 个用例，Task 15 的 `StatsScreenTest` 5 个和 `StatsViewModelTest` 6 个仍然通过）。

- [ ] **Step 5: Run everything and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部测试通过，BUILD SUCCESSFUL。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "feat(stats): 周、月视图：分项、临时任务与趋势柱状图"
```

---

### Task 17: 真机验证

在 USB 连接的真机上安装并走一遍主要流程，截图留档。架构文档第 14 节要求“打卡、快速记录、对话三条主流程在真机上手动验证并截图”；“对话”属于计划（三），本计划验证“打卡”和“记数值”这两条记录主流程。本任务不改代码；发现的问题按 TDD 修：先补一个能复现的测试，再改，再重跑。

**Files:**
- Create: `docs/screenshots/`（截图，进版本库）

**Interfaces:**
- Consumes: 前 16 个任务的全部页面；`~/Android/Sdk/platform-tools/adb`。
- Produces: 验证记录（写在完成说明里），截图文件。

- [ ] **Step 1: Check the device**

```bash
~/Android/Sdk/platform-tools/adb devices -l
```

Expected: 有一行 `<序列号> device ...`。显示 `unauthorized` 时请用户在手机上点“允许 USB 调试”；没有任何设备时请用户用 USB 线连接手机并打开“开发者选项 → USB 调试”。没有设备时停在这里，在完成说明里写明真机验证未做，其余步骤跳过。

- [ ] **Step 2: Install the debug build**

```bash
cd ~/DailyProgress
./gradlew :app:assembleDebug
~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
~/Android/Sdk/platform-tools/adb shell am start -n com.dailyprogress.app/.MainActivity
```

Expected: `Success`，应用在前台打开。截图：

```bash
mkdir -p docs/screenshots
~/Android/Sdk/platform-tools/adb exec-out screencap -p > docs/screenshots/01-first-launch.png
```

- [ ] **Step 3: Walk through the 打卡 and 记数值 flows on the phone**

在手机上操作（每一步用 `adb exec-out screencap -p > docs/screenshots/<编号>-<名称>.png` 截图）：

1. 今日页空状态 → 点“新建计划” → 名称“背单词”，记录方式“数量”，单位“个”，每次目标“50” → 保存 → 回到今日页，条目显示“50 个”，完成情况“0/1 已完成”。→ `02-today-new-plan.png`
2. 点条目 → 底部弹出数值输入 → 输入“30” → 保存 → 条目变成部分完成，显示“30/50 个”。→ `03-partial.png`
3. 再点条目 → 弹层预填“30” → 点“记满目标” → 条目打勾、弱化，显示“50/50 个”，完成情况“1/1 已完成”。→ `04-done.png`
4. 再新建一个“仅打卡”的每日计划 → 今日页点它的圆圈 → 打勾；再点一次 → 取消。
5. 点右上角加号 → 添加临时任务“取快递” → 出现在当天清单末尾 → 点圆圈完成 → 长按删除 → 底部出现“已删除‘取快递’”和“撤销” → 点“撤销” → 回来。
6. 点左箭头到昨天 → 给“背单词”补记“20” → 回到今天（“回到今天”按钮）。
7. 新建一个“时长”计划（每次目标 30 分钟）→ 点条目 → 弹层里有 15、30、45、60 分钟四个快捷按钮 → 点“15 分钟” → 显示“15/30 分钟”。

Expected: 以上每一步在手机上看到的文案和状态与上面的描述一致；没有崩溃，没有键盘遮住保存按钮的情况。

- [ ] **Step 4: Walk through 计划 and 统计 on the phone**

1. 底部“计划”：进行中、已暂停、已结束三段；点一行进入详情 → 概览、近三个月热力图、最近 12 周柱状图、累计。→ `05-plan-detail.png`
2. 详情里点“暂停” → 确认框 → 确认 → 回到计划列表，该计划在“已暂停”里（弱化显示），今日页不再出现。恢复同理（不弹确认框）。
3. 详情里点历史热力图的某一天 → 修改那天的记录 → 热力图对应格子状态变化。
4. 详情里点“删除” → 确认框写明会删除多少条执行记录 → 取消（不真删，避免影响演示数据；想真删也可以，确认后回到列表）。
5. 底部“统计”：日视图的月历热力图（点某一天切换选中日）、周视图、月视图（分项、临时任务行、柱状图）。→ `06-stats-day.png`、`07-stats-week.png`、`08-stats-month.png`
6. 深色模式：`~/Android/Sdk/platform-tools/adb shell cmd uimode night yes` → 今日、计划、统计三个页面颜色正常、文字可读 → `09-dark-today.png`；再执行 `… cmd uimode night no` 切回。

- [ ] **Step 5: Record the result**

在完成说明里写：哪些步骤通过了、哪些没有通过（附现象和截图）、哪些没有做（比如没有设备）。没通过的按“先写失败的测试，再修”处理，修完重跑本任务的相关步骤，并重跑 `./gradlew :app:testDebugUnitTest :app:assembleDebug`。

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "docs: 真机验证截图"
```

---
