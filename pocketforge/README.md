# 掌上工坊 PocketForge 1.9 — 详细介绍

**作者：袁小铭**  
许可证：MIT（见 `LICENSE`）｜第三方组件与许可：见 `THIRD_PARTY_NOTICES.md` 和 `licenses/`  
开源交接：见 `HANDOVER.md`｜历史开发记录：`docs/版本开发记录.md`

---

## 目录

1. [这是什么](#1-这是什么)
2. [关键数据](#2-关键数据)
3. [手机上怎么用](#3-手机上怎么用)
4. [工程目录、文件格式与存储位置](#4-工程目录文件格式与存储位置)
5. [构建引擎：从源码到 APK 的完整流水线](#5-构建引擎从源码到-apk-的完整流水线)
6. [库支持与「缺库自动安装」](#6-库支持与缺库自动安装)
7. [编辑器、预览、导入导出与安装](#7-编辑器预览导入导出与安装)
8. [可视化编程（一）：积木模式（内嵌 Blockly）](#8-可视化编程一积木模式内嵌-blockly)
9. [可视化编程（二）：节点模式](#9-可视化编程二节点模式)
10. [可视化操作目录（106 个操作 / 16 个领域）](#10-可视化操作目录106-个操作--16-个领域)
11. [生成代码与运行时 PfRt](#11-生成代码与运行时-pfrt)
12. [测试与验证](#12-测试与验证)
13. [已知限制、未验证项与风险](#13-已知限制未验证项与风险)
14. [版本历史](#14-版本历史)
15. [从源码构建、工具与二次开发](#15-从源码构建工具与二次开发)
16. [许可与致谢](#16-许可与致谢)

---

## 1. 这是什么

**掌上工坊（PocketForge）是一个装在 Android 手机里的 Java / Android 开发工具。** 它不是在手机上「编辑一下再扔给电脑编译」的壳，而是在手机本地完成全部步骤：

**写代码 / 拼积木 → 资源转译 → Java 编译 → dex → 打包 → v2 签名 → 直接安装。**

整个过程离线完成，不需要电脑、不需要联网、不需要 Android Studio。除手写 Java 外，它还提供一套 **可视化编程**（积木 + 节点，共 106 个操作、16 个领域），生成的代码走**同一条**构建流水线，也能构建出可安装的 APK。构建时如果发现工程缺少某个库（例如用到了 Gson 但没有放 jar），会弹窗询问「取消构建 / 自动安装」，安装后校验通过并自动继续构建。

它**不是**：
- 不是完整的 Android Studio / Gradle 替代品（不支持 Gradle 脚本、Kotlin、注解处理、依赖解析）；
- 不是模拟器（不能直接在没有安装 APK 的情况下预览 Activity 的运行效果；但有布局预览和控制台程序的本机运行）；
- 不是跨平台框架（只针对 Android，只写 Java）。

## 2. 关键数据

| 项 | 值 |
| --- | --- |
| 应用名 / 包名 | 掌上工坊 / `com.pocketforge.ide` |
| 当前版本 | versionName **1.9**，versionCode **10** |
| minSdk / targetSdk / compileSdk | 26 / 34 / 34（Android 8.0 及以上） |
| 自身构建 | JDK 17，Gradle 8.2，Android Gradle Plugin 8.2.0，Java 源级 8 |
| 生成的 APK 目标 | 默认 minSdk 26、targetSdk 34（可在工程设置里改） |
| APK 大小 | 约 37.8 MB（内含 android.jar、ECJ、R8/D8、dx、Blockly） |
| 应用权限 | `REQUEST_INSTALL_PACKAGES`（安装自己构建的 APK）、`INTERNET`（自动安装缺失库） |
| 源码规模 | 40 个 Java 主源文件 / 约 11,500 行；5 个测试文件 / 约 1,300 行；106 个可视化操作 |
| 单元测试 | 42 个，全部通过（Robolectric，在电脑 JVM 上运行） |

**应用自身的 Gradle 依赖**（`app/build.gradle`）：

- `androidx.appcompat:appcompat:1.6.1`、`androidx.recyclerview:recyclerview:1.3.2`、`androidx.documentfile:documentfile:1.0.1`、`com.google.android.material:material:1.10.0`
- `org.eclipse.jdt:ecj:3.33.0`（内置 Java 编译器）
- `com.android.tools:r8:8.5.35`（D8 dexer）
- `com.jakewharton.android.repackaged:dalvik-dx:11.0.0_r3`（dx，D8 失败时的回退）
- `libs/javax-shim.jar`（自写的最小 `javax.lang.model.SourceVersion`，用 android.jar 编译）
- 测试：`junit:junit:4.13.2`、`org.robolectric:robolectric:4.11.1`、`androidx.test:core:1.5.0`

**内置随包资源**（`app/src/main/assets/` 与 `assets/toolchain/`）：

| 文件 | 用途 |
| --- | --- |
| `toolchain/android.jar` | Android 平台 API 34 的桩，解压到应用私有目录后作为手机端 ECJ 的 bootclasspath；25 MB |
| `toolchain/lambda-stubs.jar` | JDK `java.lang.invoke` 类的类型桩，让源码里的 lambda 能对着 android.jar 编译；626 KB |
| `visual/blockly.html` + `pf-blockly.js` + `blockly.min.js` + `blockly-zh.js` | 内嵌 Blockly 积木编辑器（Scratch 式，zelos 渲染器）+ 桥接层；完整包约 1.1 MB |
| `visual/PfRt.tpl` | 可视化程序生成的运行时 `PfRt.java` 模板，33 KB |
| `templates/icon1..4.png` | 新建工程时随机挑一个的应用图标 |

## 3. 手机上怎么用

### 3.1 工程列表

打开 App 后是工程列表。顶栏有 4 个入口：**帮助**、**APK**（已构建的安装包列表，可安装/分享）、**导入**、**设置**；底部是 **＋ 新建工程**。每个工程卡片点开进编辑器；卡片上还有菜单可删除（会二次确认）。

### 3.2 新建工程（5 个模板）

| 模板 | 说明 |
| --- | --- |
| 你好，Android | 带图标、图片、字符串资源和点击事件的最小工程 |
| 计数 + 多页面 | 计数器 + 第二页面（多 Activity） |
| Java 控制台程序 | 命令行风格的程序，可在 App 内直接运行看输出 |
| 纯代码界面 | 不用 XML，全部用 Java 代码创建界面 |
| 可视化编程（积木 / 节点） | 拖积木或连节点写程序，自动生成 Java，可构建 |

新建时输入应用名，模板可下拉切换。包名由应用名派生：`com.pf.<4 个十六进制字符>`（同名用后缀去重）。创建后会自动打开编辑器。

### 3.3 编辑器界面

- **顶栏**：☰（打开文件树抽屉）、工程名/包名、**撤销**、⋮（更多）。
- **操作栏**：**构建 APK**、**预览**、**查找**；右侧状态文字（文件名/行列）。
- **文件标签栏**：多文件切换。
- **代码区**：带行号、语法高亮（Java/XML）、可撤销/重做；可调字号（设置）。
- **构建日志面板**：构建中实时滚动的输出。
- **⋮ 菜单**：保存、撤销、查找 / 替换、预览、**可视化编程**、工程设置、导入 assets 文件、导出工程 (zip)、编辑器帮助。
- 文件树抽屉里可以新建/重命名/删除文件与文件夹（含 `src/`、`res/`、`libs/`、`assets/` 等），长按文件有菜单；支持导入图片到 `res/`（自动按 `res/mipmap` 或 `res/drawable` 处理，可作为应用图标）。

### 3.4 构建 APK 的弹窗流程

点击 **构建 APK** 后：

1. **构建前检查**（`Preflight`）：验证已解压的 `android.jar`、`lambda-stubs.jar` 是否完好；验证 App 内 ECJ、`javax.lang.model`（会**真正初始化**这个类）、D8/dx 是否可用。
   - 若只是缓存文件损坏/缺失：弹窗「检测到缺少或损坏的组件：…」，按钮 **取消构建 / 自动安装**；自动安装 = 从应用内置资源重新解压并校验，通过后自动继续构建。
   - 若是内置组件缺失：弹窗说明并建议重装 App（不提供假安装）。
2. 开始构建，日志逐行显示 ①~⑥ 各阶段（见第 5 节）。
3. **构建成功**：弹窗显示 APK 文件名与路径，按钮 **安装**（直接调系统安装界面）和 **取消**；失败时显示错误信息与「查看日志」。

### 3.5 预览

预览页（`PreviewActivity`）有两种用法：
- 界面程序：把工程的布局 XML 渲染进一个手机框里看效果（支持刷新）；但这只是静态预览，不执行 Java 代码。
- 控制台程序：构建后把 `classes.dex` 用 `DexClassLoader` 载入 App 进程，调用 `main(String[])`，标签页里显示输出——也就是你装出去的 APK 会打印的内容。
- 预览页也能直接触发构建 + 安装（支持缺库流程）。

### 3.6 设置

- 编辑器：**字号**、**显示行号**、**自动保存**（默认开）。
- 偏好项还存在 SharedPreferences 里：上次打开的工程/文件、构建时是否显示日志（默认是）等。

## 4. 工程目录、文件格式与存储位置

### 4.1 应用私有目录（`Context.getFilesDir()`）

```text
/data/data/com.pocketforge.ide/files/
├── projects/                  ← 所有工程（新建的都在这）
│   └── <工程目录名>/
│       ├── project.properties  工程配置
│       ├── src/<包名路径>/       Java 源码
│       ├── res/                 资源（layout/values/mipmap…）
│       ├── libs/                放 jar / aar
│       ├── assets/              应用资产
│       ├── visual/              仅可视化工程有：blocks.json、graph.json、mode.txt
│       ├── build/               构建中间产物（gen、classes、classes.dex、aar、d8out…）
│       └── README.md            工程自带的说明
├── output/                    ← 构建出的 APK：<应用名>-<版本名>.apk
├── keys/                       ← 签名密钥（默认别名 default，keystore 文件）
├── toolchain/                  ← 解压出来的 android.jar、lambda-stubs.jar
├── shared_prefs/               ← 设置（Prefs）
└── cache/                      ← 导出工程时生成的 zip
```

工程目录名 = 应用名经 `ProjectConfig.sanitize()` 处理后的名字；重名自动加 `2`、`3`……（`uniqueDirName`）。**普通文件管理器看不到这些目录**（应用私有存储，未 root）。

### 4.2 `project.properties`

Java properties 风格，字段（`ProjectConfig`）：

| 字段 | 说明 | 默认 |
| --- | --- | --- |
| `type` | `app`（界面程序）或 `console`（控制台程序） | `app` |
| `appName` | 应用显示名 | `我的应用` |
| `packageName` | 包名 | `com.example.myapp` |
| `versionCode` / `versionName` | 版本 | `1` / `1.0` |
| `minSdk` / `targetSdk` | API 范围 | `26` / `34` |
| `theme` | 主题 | `light` |
| `mainClass` | 控制台入口类（全限定名） | 空 → `<包名>.Main` |
| `permissions` | 逗号分隔的权限（如 `android.permission.INTERNET`） | 空 |
| `debuggable` | 是否可调试（影响 manifest） | — |
| `mainLayout` | 主布局名 | `activity_main` |
| `activityName` | 启动 Activity 名 | `MainActivity` |

### 4.3 可视化工程文件

- `visual/blocks.json`：积木程序（`BlockNode` 树：`op`、`x`/`y`、`fields`、`values`、`inputs`、`bodies`，`BlockProgram` 顶层为 `blocks` 数组）。
- `visual/graph.json`：节点图（`nodes`：id/op/x/y/fields/values；`edges`：from/fromPort/to/toPort；`nextId`）。
- `visual/mode.txt`：最近一次保存的模式（`blocks` 或 `nodes`）。生成代码时按它决定用积木还是节点。
- 生成产物：`src/<包名>/MainActivity.java` 与 `src/<包名>/PfRt.java`（每次「生成代码/构建」都会**覆盖**这两个文件；其它源文件不受影响）。
- 新建可视化工程时写入了示例程序（积木示例：按钮点击计数；节点示例：按钮点击设置文本）。

## 5. 构建引擎：从源码到 APK 的完整流水线

引擎在 `com.pocketforge.engine`（16 个 Java 文件），入口是 `AppBuilder.build(Request)`。`Request` 里指定工程目录、构建目录、输出 APK、android.jar、lambda 桩、签名密钥目录、是否保留中间产物、日志回调等。`BuildRunner.buildNow()` 负责把 IDE 的参数填好并执行。

日志里能看到的阶段：

```text
◆ 工程: <应用名>  (<包名>)
◆ 类型: Android 界面程序   目标 API 34
资源: N 项, arsc x KB, 文件 n 个
布局: [activity_main, about…]，资源 id: N 个
① 资源转译完成 (ms)
② 源文件 N 个
   引用库 N 个 / AAR xxx.aar → 提取 N 个 jar（资源/清单不合并）
③ 编译通过 (N 个 class, ms)
④ 生成 classes.dex (大小, ms)
   额外 Activity: [...]（若有）
⑤ 打包 N 个条目: ...
   签名密钥 SHA-256: ...
⑥ 签名完成 (ms)
✔ 构建成功: <应用名>-<版本名>.apk  大小  用时 ms
```

### ① 资源转译（`ResCollector` + `LayoutCompiler`）

- `ResCollector.scan()`：扫描工程 `res/`。用 `javax.xml` 解析 `values/*.xml`（字符串、颜色、尺寸等），把 `res/mipmap*`、`res/drawable*` 里的图片文件收集起来；生成资源表（`ResTable`，二进制 `resources.arsc`，可以正常被 `aapt2 dump resources` 解析）。
- `LayoutCompiler.run()`：把 `res/layout/*.xml` 编译成二进制 AXML（自己实现的二进制 XML 写入器 `Axml`），并生成 `build/gen/` 下的 `R.java`（`R.layout`、`R.id`、`R.string`、`R.color`、`R.dimen`、`R.mipmap`……）；`R.java` 和其他生成的 `.java` 一起进入编译。
- 支持的布局元素/属性：Android 常用控件（TextView、Button、EditText、LinearLayout、FrameLayout、RelativeLayout、ImageView 等）和常见属性（id、layout_width/height/weight、text、textSize、textColor、background、padding/margin、gravity、orientation、src、visibility、onClick 等），具体以 `LayoutCompiler` 里的表为准；不支持的标签/属性会被忽略，不会让构建失败。
- 输出的图片资源路径与 `res/` 保持一致（放进 APK 的 `res/...`）。

### ② 源文件与库

- 源码：`src/` 下所有 `.java` + `build/gen` 里生成的 `R.java` 等。**没有 `.java` 源文件会直接报错**（「工程里没有任何 .java 源文件」）。
- 库：`libs/` 下所有 `.jar`；`libs/` 下的 `.aar` 会被解压出其中的 `classes.jar` 以及 `libs/*.jar` 参与编译和 dex（`build/aar/<name>/`），**AAR 里的资源、清单、native 库不合并**。日志会写「AAR xxx.aar → 提取 N 个 jar（资源/清单不合并）」。

### ③ Java 编译（`JavaCompile`，ECJ 3.33.0）

调用 `org.eclipse.jdt.internal.compiler.batch.Main.compile(...)`，参数：

```text
-1.8 -nowarn -proc:none -encoding UTF-8 -proceedOnError
-bootclasspath <解压的 android.jar>[:<lambda-stubs.jar>]
-classpath <libs 里的 jar，分号分隔>
-d <build/classes>
<所有源文件>
```

- **Java 源级 8**（同时生成 class 版本 52）。3.x 版 ECJ 能读 Java 11/17 编译出来的 class（版本 55/61），所以工程可以引用较新 javac 构建的库；但**工程源码只能用 Java 8 语法**（lambda 可以，record/sealed/文本块等不行）。
- `lambda-stubs.jar` 拼在 bootclasspath 后面，提供 `java.lang.invoke.LambdaMetafactory` 等类，让 lambda 源码能对着 android.jar 编译。
- `-proc:none`：不跑注解处理器（Android 上没有 `javax.annotation.processing` 的运行时，也没带处理器）。
- ECJ 的完整输出会逐行写进日志；失败时抛 `BuildException("Java 编译失败，请查看上方错误信息", Dep.detect(output))`——`missing` 字段带给构建流程做「缺库」判断。

### ④ dex（`Dexer`）

- 输入：`build/classes` 下的所有 `.class` 文件 + 所有库（jar）。
- **优先用 D8**（`com.android.tools.r8` 8.5.35）：`D8Command.builder().addProgramFiles(...).addLibraryFiles(android.jar).setMinApiLevel(max(21, minSdk)).setOutput(build/d8out, OutputMode.DexIndexed)`，然后 `D8.run()`。D8 能读 Java 17 的 class、脱糖 lambda 和 record；产出 `classes.dex`（有多个时 `classes2.dex`、`classes3.dex`……全部打进 APK）。日志里出现「使用 D8 生成 dex」。
- **D8 失败时回退 dx**（`dalvik-dx` 11.0.0_r3）：用反射调用 `com.android.dx.command.dexer.Main.run(Arguments)`（避免引擎在没有 dx 的主机上无法编译），参数 `minSdkVersion = max(13, minSdk)`、`optimize=false`。回退时日志写「D8 不可用，回退 dx: …」。**dx 只认识 class 文件版本 ≤ 52**，所以回退后引用 Java 11 库/高版本 class 的工程可能失败。

### ⑤ 打包（`Manifests` + `ApkWriter`）

- `scanActivities(sources, launcher)`：用正则扫源码里 `extends ...Activity` 的类，把它们都写进 manifest（启动 Activity 之外的多页面都能起来）。
- `Manifests.binaryManifest(cfg, iconId, extraActivities)`：手写二进制 AndroidManifest（AXML）：包名、versionCode/Name、minSdk/targetSdk、应用名（appName）、`android:theme`（按 `theme` 字段映射）、权限（`permissions` 字段逗号分隔）、`debuggable`、**启动 Activity**（`activityName`/`mainLayout`）、额外 Activity、`android:icon`（若有图标则指向 `@mipmap/...`）。没有 `<uses-permission>` 之外的特殊能力。
- `ApkWriter.write()` 写入的条目：
  - `AndroidManifest.xml`（二进制）
  - `classes.dex`、`classes2.dex`…（按名字排序）
  - `resources.arsc`（资源表非空时）
  - `res/…`（图片等资源文件）
  - `assets/…`（工程 `assets/` 整棵树）
  - `pf-build.txt`（构建元信息：app、package、version、minSdk、targetSdk、resources 数、`built-by=掌上工坊 PocketForge`）
- `ApkWriter` 负责 ZIP 写入（含对齐处理）和 APK Signature Scheme **v2** 签名块；**不做 v1 (JAR) 签名**（日志会显示 `Verified using v1 scheme: false`、`v2: true`）。

### ⑥ 签名（`SigningKey` + `ApkWriter`）

- 密钥在 `files/keys/`（由 `BuildRunner` 通过 `ProjectStore.keyDir()` 指定），默认别名 `default`；不存在时自动生成 RSA-2048，证书用 SHA-256；日志打印密钥指纹。
- 若 `sign=false`（只用于测试），则跳过签名。
- `keepIntermediate=false` 时构建成功后会删除 `build/classes` 与 `build/classes.dex`；`BuildRunner.buildNow()` 设为 `true`（保留 `classes` 与 `classes.dex` 给控制台运行/预览用）。

**输出**：`files/output/<应用名>-<版本名>.apk`（`BuildRunner.buildNow` 决定文件名），构建完由 IDE 弹窗提供「安装」。

### 引擎文件一览

| 文件 | 职责 |
| --- | --- |
| `AppBuilder.java` | 流水线编排（①~⑥）、AAR 提取、Activity 扫描、`Request`/`Result`/`BuildException` |
| `JavaCompile.java` | 调 ECJ：参数拼装、捕获输出、错误结果 |
| `Dexer.java` | D8（优先）/ dx（反射回退） |
| `Axml.java` | 二进制 XML 写入器 |
| `ResTable.java` | 资源表 → `resources.arsc` |
| `ResCollector.java` | 扫描 `res/`（values、图片、布局），产出资源表与文件清单 |
| `LayoutCompiler.java` | 布局 XML → 二进制 AXML + `R.java` 生成 |
| `Manifests.java` | 二进制 AndroidManifest 生成 |
| `ApkWriter.java` | ZIP 打包、对齐、v2 签名块 |
| `SigningKey.java` / `Der.java` | 生成/读取 RSA 密钥与自签名证书、DER 编码 |
| `ProjectConfig.java` | `project.properties` 读写、`sanitize`/`ident` |
| `Templates.java` | 5 个模板的工程骨架生成 |
| `Dep.java` | 第三方库目录、缺包检测（编译输出/异常）、toolchain 组件登记 |
| `Io.java` / `Log.java` | 文件/日志工具 |

## 6. 库支持与「缺库自动安装」

### 6.1 能检测到什么

`Dep.detect(String)` 解析 ECJ 输出（以及运行时异常文本），模式包括：

- `The import com.google.gson.Gson cannot be resolved` / `import … cannot be resolved`
- `package com.… does not exist`
- `… cannot be resolved to a type`
- `NoClassDefFoundError: javax/lang/model/SourceVersion` 之类的缺类文本（冒号后的类名）
- `Failed resolution of: L…;`

匹配顺序：精确类名 → 按包前缀逐级缩短 → 也认**裸类名**（如 `Gson cannot be resolved to a type` 会按 `Gson` 的简单名匹配目录里的类）。命中 `Dep` 目录里的组件后放进 `BuildException.missing`。

### 6.2 目录（`Dep.java`）

| id | 坐标 | 版本 | 校验的类 | 备注 |
| --- | --- | --- | --- | --- |
| `gson` | `com.google.code.gson:gson` | 2.10.1 | `com/google/gson/Gson.class` | |
| `eventbus` | `org.greenrobot:eventbus` | 3.3.1 | `org/greenrobot/eventbus/EventBus.class` | **aar**（主仓库只发 aar；课程里叫它 AAR） |
| `commons-io` | `commons-io:commons-io` | 2.11.0 | `org/apache/commons/io/IOUtils.class` | |
| `commons-lang3` | `org.apache.commons:commons-lang3` | 3.12.0 | `org/apache/commons/lang3/StringUtils.class` | |
| `joda-time` | `joda-time:joda-time` | 2.10.14 | `org/joda/time/DateTime.class` | |
| `jsoup` | `org.jsoup:jsoup` | 1.16.1 | `org/jsoup/Jsoup.class` | |
| `okio` | `com.squareup.okio:okio` | 1.17.5 | `okio/Buffer.class` | okhttp 的依赖 |
| `okhttp` | `com.squareup.okhttp3:okhttp` | 3.12.13 | `okhttp3/OkHttpClient.class` | 需要 okio，自动先装 |
| `guava` | `com.google.guava:guava` | 32.1.2-jre | `com/google/common/collect/Lists.class` | 需要 failureaccess |
| `failureaccess` | `com.google.guava:failureaccess` | 1.0.1 | `…InternalFutureFailureAccess.class` | guava 的依赖 |

每个库都带了 Maven Central 的 **SHA-1**（来自 `maven-metadata` 旁的 `.sha1`）。还登记了 3 个内置组件（不可自动安装，只能提示重装 App）：`javax-shim`、`ecj`、`d8`。

### 6.3 缺库时的构建流程（`BuildFlow`）

```text
构建前检查 Preflight.check()
   ├─ 有问题且可修复（android.jar / lambda-stubs.jar 不存在或损坏）→ 弹窗「取消构建 / 自动安装」
   │       自动安装 = Preflight.fix：删掉损坏文件，从 assets/toolchain 重新解压，校验 zip 里的关键条目
   │       校验通过 → 继续构建
   ├─ 有不可修复问题（ECJ、javax.lang.model、DEX 工具缺失）→ 弹窗说明、建议重装 App
   └─ 无问题 → build()
build()
   ├─ 成功 → 弹窗（安装 / 取消）
   └─ 失败：BuildException.missing 或 Dep.detect(throwable)
        ├─ 有可安装的库 → 弹窗「构建缺少库：…」按钮「取消构建 / 自动安装」
        │     LibInstaller：先看 libs/<artifact>-<version>.jar|aar 是否已存在且校验通过（不重复下载）
        │                   → 否则下载/解压到 .part 临时文件
        │                   → 校验 SHA-1（只有在用内置 HTTP 下载器时）
        │                   → 校验 zip 能打开且预期类存在（AAR 查内层 classes.jar）
        │                   → 改名放进 libs/，再校验一次
        │                   → 依赖先行（okhttp→okio，guava→failureaccess）
        │    全部通过 → 自动重新构建（最多 6 轮）
        └─ 没有可安装的（只有内置组件缺失）→ 弹窗说明
```

- `Preflight.check` 会检查：`files/toolchain/android.jar` 是合法 zip 且含 `android/app/Activity.class`；`lambda-stubs.jar` 含 `java/lang/invoke/LambdaMetafactory.class`；`org.eclipse.jdt.internal.compiler.batch.Main` 在；**`javax.lang.model.SourceVersion.valueOf("RELEASE_12")` 能真正执行**（初始化 + 调用，不是只查类存在）；D8 或 dx 至少有一个。前两项可修复。
- 下载源：`https://repo1.maven.org/maven2/...`（Maven Central），HTTPS，20 秒连接超时、90 秒读超时。离线时会失败并弹「重试 / 取消构建」。
- 说明：「自动安装」只把这些库放到**当前工程**的 `libs/`；不做传递依赖解析（除目录里写明的 requires）。

## 7. 编辑器、预览、导入导出与安装

### 7.1 编辑器（`EditorActivity` + `CodeEditText`）

- 文件树抽屉： ＋（新建）、导入文件、文件/文件夹列表（可打开、长按/菜单重命名、删除）；支持在 `src/`、`res/`、`assets/`、`libs/` 等目录里操作。
- 多标签：打开多个文件，标签可切换。
- 代码区：`CodeEditText`（AppCompat EditText 子类）：行号栏、语法高亮（`SyntaxHighlighter`：Java / XML 关键字、字符串、注释）、括号/引号自动补全、Tab = 4 空格、缩进、**撤销/重做栈**；由 `Prefs` 控制字号、行号、自动保存。
- 查找 / 替换：替换单个/全部；在工程里查找。
- 文件类型：Java、XML、properties、txt、md 等文本可编辑；图片可导入到 `res/`（导入图片对话框会问是否作为应用图标）。
- 二进制文件（如 jar/aar/png）不进入文本编辑器；`assets/` 可导入文件。

### 7.2 工程设置（`SettingsActivity`）

四个分区：
- **工程**：应用名称、包名（要求含 `.` 且无空格）、版本名称、版本号、最低 API、目标 API、主题（浅色带标题栏 / 浅色无标题栏 / 深色无标题栏 / 跟随系统）、程序类型（界面/控制台）与控制台主类。
- **编辑器**：字号、显示行号、自动保存。
- **签名**：签名方式（APK Signature Scheme v2）、证书 SHA-256（构建后生成）、重置签名密钥（提示：删除后需要卸载旧版应用——因为签名变了）。
- **关于**：App 信息、构建流程、说明。

（注意：设置页「关于」里还写着旧的 `v1.0 · 离线编译` 和 `ECJ → dx`，属于没跟着升级的文案，不影响功能。）

### 7.3 导入 / 导出

- **导入（工程）**：支持的输入：`.zip`（解压，若 zip 只有一个顶层文件夹且不含 `project.properties` 会自动摊平）；或单个 `.java` 文件（会包装成一个最小工程：带 `package` 则用其包名，不带则补 `package com.pf.xxxx;`；含 `static void main` 则建控制台类型，否则纯代码界面类型）。
- **导出工程 (zip)**：把整个工程目录（含 `project.properties`、`src`、`res`、`visual`、`libs` 等）打成 zip 放在 `cache/`，用系统分享发出去。
- **构建产物**：`files/output/`；顶栏「APK」按钮会列出已构建的 APK，可安装/分享。

### 7.4 安装（`Installer`）

- 通过 `FileProvider`（authority `${applicationId}.files`）把 APK 交给系统安装界面（需要 `REQUEST_INSTALL_PACKAGES` 权限，用户需在系统里允许「安装未知来源应用」）。
- 分享 APK：用 `ACTION_SEND` + FileProvider 的 `content://` URI（同样用于导出 zip 的分享）。
- 构建成功弹窗里的「安装」按钮直接调 `Installer.install(this, apk)`。

## 8. 可视化编程（一）：积木模式（内嵌 Blockly）

积木模式**不是自绘的积木**，而是 App 内嵌的一个 WebView 里运行 **Blockly**（Google 的积木编程库，Scratch 3 风格外观）。整个编辑器横屏（`VisualEditorActivity` 在 manifest 里设置了 `android:screenOrientation="sensorLandscape"`）。

### 8.1 前端文件（`app/src/main/assets/visual/`）

| 文件 | 说明 |
| --- | --- |
| `blockly.html` | 页面：只有一个 `#blocklyDiv`，依次加载下面三个 JS |
| `blockly.min.js` | Blockly 完整包（core + 标准积木 + JavaScript 生成器 + zelos 渲染器），约 1.1 MB，**从用户给的 `青芽图形化搭建示例.html` 里抽取**（只取 Apache-2.0 的 Blockly 部分） |
| `blockly-zh.js` | Blockly 中文语言包 |
| `pf-blockly.js` | 本项目的桥接层（约 10 KB）：根据 Java 侧目录生成积木定义、工具箱、影子块，提供 `PF.setup / PF.load / PF.save / PF.clear / PF.center` |

### 8.2 积木定义从哪里来

**不写死**：Android 把 Java 侧的操作目录（`Op.java`，106 个操作、16 个领域）序列化成 JSON，用 `evaluateJavascript("PF.setup(<catalog>)")` 传给页面。`pf-blockly.js` 的 `makeDef()` 动态注册每一种积木：

- 积木类型 = 操作 id（如 `ui.button`）。
- 标题就是操作名；**字段**变成输入框/数字框/下拉框；**值输入**变成 `input_value`；**语句体**变成 `input_statement`；表达式积木 `output: null`；事件是帽子块（有 `nextStatement`、无 `previousStatement`）。
- 字段渲染（1.8 修复版逻辑）：如果字段标签里带括号候选列表（如「运算(+ - * / %)」「函数(abs round floor ceil sqrt sin cos tan)」），会被拆成**下拉选项**，标签取括号前的部分；如果默认值是数字且没有候选列表 → `field_number`；其余 → `field_input`。消息里的 `%` 会转义成 `%%`（Blockly 把它当参数占位符）。
- 每个值输入在空着的时候自动挂一个**影子块**：`pf_text`、`pf_num`、`pf_bool`（`VALUE` 字段），显示默认值，点一下就能改字；把表达式积木拖进去就会替换掉影子块。
- 工具箱（`kind: categoryToolbox`）按 16 个领域分分类，另加「常量」分类（文字/数字/开关三个影子块）；颜色按领域区分（与 Java 侧 `BlocklyCodec.colour()` 一致）。
- 操作目录只包含**模板真正用到的**字段与输入（`BlocklyCodec.usedFields/usedInputs` 按模板里的 `{f:}`/`{n:}`/`{i:}` 过滤）——比如 `ui.text` 名义上声明了 `text` 字段，但模板用的是 `{i:text}`，所以积木上只有 `name` 字段 + 一个文字值输入。

### 8.3 编辑器交互

- 左侧分类工具箱：**点一下**积木会加到画布，**拖**到画布任意位置也可以。
- 积木上下相接自动**吸附**（榫口）；C 形块有「那么 / 否则」等语句槽；表达式积木可塞进值槽。
- 右下角垃圾桶：把积木拖上去删除；也可用 Blockly 自带的长按/右键菜单（删除、折叠、帮助等；界面中文）。
- 滚轮/双指缩放（0.3 ~ 3 倍，起始 0.85）、拖空白平移、滚动条。
- 名字、数字、选项字段直接点开编辑。

### 8.4 保存与加载（`BlocklyCodec`）

Blockly 的序列化格式被原样交给 Java 解析，约定（`BlocklyCodec.java`）：

| Blockly | 本程序模型 |
| --- | --- |
| 积木 `type` | `op` id |
| `fields: {"F_<key>": "..."}` | `fields[key]`（字面量参数） |
| `inputs: {"V_<key>": {"shadow": {"type":"pf_text","fields":{"VALUE":"…"}}}}` | `values[key]`（字面量输入） |
| `inputs: {"V_<key>": {"block": {…}}}` | `inputs[key]`（嵌套表达式积木，递归转换） |
| `inputs: {"B_<slot>": {"block": {…}}}` | `bodies[slot]`（语句输入，沿 `next` 串起来） |
| 事件积木的 `next` 链 | `bodies["body"]`（事件的主体语句） |
| `next: {"block": …}` | 同一 `bodies` 列表 / 顶层列表里的后续语句（顶层连续语句合并成一个 Blockly 堆栈，反向转换时展开） |
| `x` / `y`（仅顶层积木） | `BlockNode.x/y` |

- 加载：`PF.load(<BlocklyCodec.toBlocklyJson(blocks) 的 JSON>)`，即 `Blockly.serialization.workspaces.load(state, ws)`；随后给所有未接的输入补影子块。
- 保存：页面监听 workspace 变化（忽略 UI 事件；防抖 150 ms）调 `Android.onSave(Blockly.serialization.workspaces.save(ws) 的 JSON 字符串)`；Java 端 `Bridge.onSave` 转成 `BlockProgram` 存入内存/`blocks.json`。
- 在「生成代码 / 构建 APK」前，`VisualEditorActivity.syncBlocks()` 会 `evaluateJavascript("PF.save()")` 取**最新**状态再生成，避免防抖还没触发时拿到旧数据。
- JS ↔ Android 的握手：`pf-blockly.js` 在脚本末尾（`PF` 定义完成后）调 `Android.onReady()`；Java 侧 `Bridge.onReady` → `setupWeb()`（幂等）→ `PF.setup(catalog)` → 回调里 `PF.load(...)`。另外 `WebViewClient.onPageFinished` 会检查 `typeof PF` 作为兜底（万一 onReady 没来）。`blockWeb.loadUrl("file:///android_asset/visual/blockly.html")` 是必须的——之前一次版本漏了它导致白屏（见 14 节）。

### 8.5 积木模式的界面

顶部是原生活动栏：「← 返回」「可视化编程 工程名」「积木模式 / 节点模式」（显示当前模式，点按切换）「构建 APK」。下面是提示文字：「Blockly 积木：从左边分类里拖积木……」。中间是 WebView。底部（积木模式）只有「生成代码」；节点模式的按钮（＋节点、连线、删除选中）在积木模式下隐藏。**切换模式会先把 WebView 的当前状态同步回来并保存，再切。**

## 9. 可视化编程（二）：节点模式

节点模式是自绘的画布（`VisualEditorActivity` 内部的 `NodeView`，没有 WebView）：

- **节点**：圆角矩形，颜色按领域区分；标题是操作名，第二行是字段的 `key=值` 摘要；左边是输入口，右边是输出口；控制流用**橙色**连线，数据流用**蓝色**连线。
- **端口**：`in`（语句输入，非事件/非表达式节点才有）、`after`（执行输出，语句/容器/事件都有，事件用它接主体）、`b:<slot>`（C 形块的每个语句体出口，如 `b:then`、`b:else`、`b:body`）、`i:<key>`（数据输入，显示字面量默认值）、`out`（表达式输出）。
- **交互**：
  - 拖节点移动；拖空白处平移画布；拖画布上的空白拖拽平移，无缩放。
  - **连线**：先点输出口（右边圆点），再点输入口（左边圆点）。一个执行输出只能接一个下游；一个输入只能接一个来源（新连会替换旧的）。
  - **＋ 节点**：从操作目录弹出分类列表，选一个操作加到画布；位置按节点数错开。
  - **删除选中**：删除当前选中节点及其所有连线。
  - **长按节点**：弹出标签页（字段 + 输入字面量），确定后保存；对话框里有「删除节点」按钮。
  - 点空白：取消选中、取消待连线。
- **模型**：`NodeGraph`（`nodes`: id/op/x/y/fields/values；`edges`: from/fromPort/to/toPort；`nextId`），存 `visual/graph.json`。
- **代码生成**：`VisualCompiler.mainActivity(pkg, appName, graph)`：从每个事件节点（`event.start` 或帽子事件）出发沿 `after` 链编译；容器节点的每个 `b:slot` 端口各自递归成语句体；数据输入沿 `i:<key>` 找到源表达式节点递归编译（`out`）；环检测（同一链遇到重复节点就停止并注释「检测到循环连线，已停止」）；数据环返回 `0`。

## 10. 可视化操作目录（106 个操作 / 16 个领域）

操作定义在 `Op.java` 的 `LINES` 数组里（制表符分隔：领域、id、kind、标题、Java 模板、字段、输入、body 槽位）。kind：`stmt` 语句块、`container` C 形控制块（`event` 帽子、`expr` 表达式）。模板占位符：`{f:key}` 字符串字面量（已转义）、`{n:key}` 原样数值/布尔的字面量、`{i:key}` 嵌套表达式或字面量、`{b:slot}` 语句体、`{u}` 递增唯一编号（循环变量用）。
| 领域 | 操作 ID | 形式 | 名称 |
| --- | --- | --- | --- |
| 界面 | `ui.text` | 语句 | 显示文本 |
| 界面 | `ui.button` | 语句 | 按钮 |
| 界面 | `ui.input` | 语句 | 输入框 |
| 界面 | `ui.check` | 语句 | 复选框 |
| 界面 | `ui.progress` | 语句 | 进度条 |
| 界面 | `ui.image` | 语句 | 图片 |
| 界面 | `ui.space` | 语句 | 空白间距 |
| 界面 | `ui.canvas` | 语句 | 画布 |
| 界面 | `ui.setText` | 语句 | 设置文本 |
| 界面 | `ui.setVisible` | 语句 | 显示/隐藏 |
| 界面 | `ui.setEnabled` | 语句 | 启用/禁用 |
| 界面 | `ui.setTextColor` | 语句 | 文字颜色 |
| 界面 | `ui.setBg` | 语句 | 背景颜色 |
| 界面 | `ui.setProgress` | 语句 | 设置进度 |
| 界面 | `ui.setChecked` | 语句 | 设置勾选 |
| 界面 | `ui.toast` | 语句 | 弹出提示 |
| 界面 | `ui.dialog` | 语句 | 弹窗 |
| 界面 | `ui.title` | 语句 | 设置标题 |
| 界面 | `ui.clear` | 语句 | 清空界面 |
| 界面 | `ui.getText` | 表达式 | 读取文本 |
| 界面 | `ui.checked` | 表达式 | 是否勾选 |
| 事件 | `event.start` | 帽子事件 | 当页面启动 |
| 事件 | `event.click` | 帽子事件 | 当按钮被点击 |
| 事件 | `event.longClick` | 帽子事件 | 当控件被长按 |
| 事件 | `event.change` | 帽子事件 | 当输入框改变 |
| 事件 | `event.timer` | 帽子事件 | 每…毫秒 |
| 事件 | `event.once` | 帽子事件 | 延时…毫秒 |
| 事件 | `event.back` | 帽子事件 | 当按返回键 |
| 事件 | `event.accel` | 帽子事件 | 当手机加速度变化 |
| 变量 | `var.set` | 语句 | 设置变量 |
| 变量 | `var.add` | 语句 | 变量加 |
| 变量 | `var.get` | 表达式 | 读取变量 |
| 变量 | `var.has` | 表达式 | 变量是否存在 |
| 数学 | `const.number` | 表达式 | 数字 |
| 数学 | `math.op` | 表达式 | 运算 |
| 数学 | `math.neg` | 表达式 | 取负 |
| 数学 | `math.fn` | 表达式 | 数学函数 |
| 数学 | `math.pow` | 表达式 | 乘方 |
| 数学 | `math.min` | 表达式 | 取较小 |
| 数学 | `math.max` | 表达式 | 取较大 |
| 数学 | `math.random` | 表达式 | 随机整数 |
| 数学 | `math.cmp` | 表达式 | 比较 |
| 数学 | `math.logic` | 表达式 | 并且/或者 |
| 数学 | `math.not` | 表达式 | 取反 |
| 文本 | `const.text` | 表达式 | 文字 |
| 文本 | `text.concat` | 表达式 | 连接文本 |
| 文本 | `text.len` | 表达式 | 文本长度 |
| 文本 | `text.sub` | 表达式 | 截取文本 |
| 文本 | `text.contains` | 表达式 | 包含文本 |
| 文本 | `text.replace` | 表达式 | 替换文本 |
| 文本 | `text.upper` | 表达式 | 转大写 |
| 文本 | `text.lower` | 表达式 | 转小写 |
| 文本 | `text.trim` | 表达式 | 去掉首尾空格 |
| 文本 | `text.split` | 表达式 | 分割文本 |
| 文本 | `text.num` | 表达式 | 文本转数字 |
| 文本 | `text.str` | 表达式 | 转成文本 |
| 控制 | `control.if` | C 控制 | 如果 |
| 控制 | `control.while` | C 控制 | 当…循环 |
| 控制 | `control.repeat` | C 控制 | 重复…次 |
| 控制 | `control.foreach` | C 控制 | 遍历列表 |
| 控制 | `control.break` | 语句 | 跳出循环 |
| 控制 | `control.continue` | 语句 | 继续下一次 |
| 控制 | `control.log` | 语句 | 调试日志 |
| 列表 | `list.new` | 表达式 | 新建列表 |
| 列表 | `list.add` | 语句 | 添加元素 |
| 列表 | `list.get` | 表达式 | 取元素 |
| 列表 | `list.set` | 语句 | 设置元素 |
| 列表 | `list.remove` | 语句 | 删除元素 |
| 列表 | `list.size` | 表达式 | 列表长度 |
| 列表 | `list.contains` | 表达式 | 包含元素 |
| 列表 | `list.join` | 表达式 | 拼接列表 |
| 颜色 | `color.rgb` | 表达式 | RGB 颜色 |
| 颜色 | `color.hex` | 表达式 | 十六进制颜色 |
| 颜色 | `color.random` | 表达式 | 随机颜色 |
| 时间 | `time.now` | 表达式 | 当前时间戳 |
| 时间 | `time.format` | 表达式 | 格式化时间 |
| 存储 | `store.put` | 语句 | 保存设置 |
| 存储 | `store.get` | 表达式 | 读取设置 |
| 存储 | `file.write` | 语句 | 写文件 |
| 存储 | `file.append` | 语句 | 追加文件 |
| 存储 | `file.read` | 表达式 | 读文件 |
| 存储 | `file.exists` | 表达式 | 文件是否存在 |
| 存储 | `file.delete` | 语句 | 删除文件 |
| 网络 | `net.get` | C 控制 | GET 请求 |
| 网络 | `net.post` | C 控制 | POST 请求 |
| 网络 | `net.encode` | 表达式 | URL 编码 |
| 网络 | `net.decode` | 表达式 | URL 解码 |
| 设备 | `dev.vibrate` | 语句 | 震动 |
| 设备 | `dev.clipSet` | 语句 | 复制到剪贴板 |
| 设备 | `dev.clipGet` | 表达式 | 读取剪贴板 |
| 设备 | `dev.battery` | 表达式 | 电量百分比 |
| 设备 | `dev.model` | 表达式 | 手机型号 |
| 设备 | `dev.sw` | 表达式 | 屏幕宽 |
| 设备 | `dev.sh` | 表达式 | 屏幕高 |
| 系统 | `sys.finish` | 语句 | 关闭页面 |
| 媒体 | `media.beep` | 语句 | 响提示音 |
| 媒体 | `media.say` | 语句 | 朗读文字 |
| 动画 | `anim.fade` | 语句 | 淡入/淡出 |
| 动画 | `anim.move` | 语句 | 移动 |
| 动画 | `anim.scale` | 语句 | 缩放 |
| 动画 | `anim.rotate` | 语句 | 旋转 |
| 画布 | `gfx.clear` | 语句 | 清空画布 |
| 画布 | `gfx.circle` | 语句 | 画圆 |
| 画布 | `gfx.rect` | 语句 | 画矩形 |
| 画布 | `gfx.line` | 语句 | 画线 |
| 画布 | `gfx.text` | 语句 | 画文字 |

**领域统计**：界面 21、事件 8、变量 4、数学 11、文本 12、控制 7、列表 8、颜色 3、时间 2、存储 7、网络 4、设备 7、系统 1、媒体 2、动画 4、画布 5，合计 **106**。

**能力概述**（按领域）：
- **界面**：显示文本/按钮/输入框/复选框/进度条/图片/空白间距/画布；设置文本、显隐、启用、文字颜色、背景色、进度、勾选；读取文本、是否勾选；提示（Toast）、弹窗（AlertDialog）、设置标题、清空界面。
- **事件**：页面启动、按钮点击、控件长按、输入框变化（值进变量 `text`）、每 N 毫秒、延时 N 毫秒、返回键、加速度传感器（值进 `ax/ay/az`，约 150 ms 节流）。
- **变量**：设置、加、读取、是否存在；`vars` 是 `HashMap<String,Object>`。
- **数学**：数字常量、四则+取余、取负、abs/round/floor/ceil/sqrt/sin/cos/tan、乘方、min/max、随机整数（含端点）、比较（== != < > <= >=，数字按数值比、否则按字符串比）、与/或、取反。
- **文本**：文字常量、拼接（`PfRt.s(a) + PfRt.s(b)`）、长度、截取、包含、替换、大写/小写、去首尾空格、分割（分隔符为空时按字符；返回 List）、转数字、转文本。
- **控制**：如果/否则（C 形双槽）、当…循环、重复…次、遍历列表（元素进变量）、跳出、继续、调试日志。
- **列表**：新建、添加、取、设置、删除、长度、包含、拼接（join）。
- **颜色**：RGB、十六进制（#RRGGBB 或 AARRGGBB）、随机色。
- **时间**：时间戳（毫秒）、格式化时间。
- **存储**：保存/读取设置（SharedPreferences 名 `pf_store`，值存字符串）、文件写/追加/读/存在/删除（应用私有 files 目录里，按文件名）。
- **网络**：GET、POST（后台线程 + 主线程回调；结果放进变量 `result`，失败时是「错误: …」；`Connection` 超时 15 s）、URL 编解码。
- **设备**：震动、复制到剪贴板、读取剪贴板、电量百分比、手机型号、屏幕宽/高（px）。
- **系统**：关闭页面（`finish()`）。
- **媒体**：提示音（Ringtone）、朗读（TextToSpeech）。
- **动画**：淡入淡出（alpha）、移动（translation）、缩放、旋转——`ViewPropertyAnimator`，时长可填。
- **画布**：清空、画圆、画矩形、画线、画文字（`GfxView`，叠加绘制，immediate 模式，不重绘持久化）。

> 这些操作的含义看模板就知道：例如 `ui.toast` 模板是 `PfRt.toast(PfRt.s({i:text}));`。字段/输入的默认值也会在生成字面量时使用（`BlocklyCodec.literal`）——`num` 类型默认值必须是数字，否则当 `0`；`bool` 认 `true/1/yes`；`any` 类型先按数字（含 `0x…`）、再按 `true/false`、最后当字符串。

## 11. 生成代码与运行时 PfRt

### 11.1 生成什么

`VisualProject.generate(ctx, proj, cfg, mode, blocks, graph)`（点「生成代码」或「构建 APK」时都会调用）：

1. 按模式选择生成器：`mode`=`blocks` → `VisualCompiler.mainActivity(pkg, appName, BlockProgram)`；`nodes` → `VisualCompiler.mainActivity(pkg, appName, NodeGraph)`。
2. 写出两个文件到 `src/<包名>/`：
   - `MainActivity.java`（生成的入口 Activity）
   - `PfRt.java`（运行时，来自 `assets/visual/PfRt.tpl`，把 `{{PKG}}` 替换成包名）
3. 给 `project.properties` 追加权限 `android.permission.INTERNET`、`android.permission.VIBRATE`（去重），把类型改成 `app`、`activityName` 设为 `MainActivity`。
4. 保存 `visual/blocks.json`、`visual/graph.json`、`visual/mode.txt`。

**注意**：`MainActivity.java` 和 `PfRt.java` 每次都会被覆盖——如果你在这两个文件上手改了代码，再次生成会丢失。其它源文件不受影响。

生成的 `MainActivity.java` 形状：

```java
package com.pf.xxxx;

import android.app.Activity;
import android.os.Bundle;

/** 由掌上工坊可视化编程生成 */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PfRt.init(this, "应用名");
        // 这里按顺序是：顶层语句 + 「当页面启动」事件的主体
        // 之后是所有事件的注册（onClick / onLongClick / onChange / every / once / onBack / onAccel）
    }

    @Override
    public void onBackPressed() {
        if (PfRt.back != null) {
            PfRt.back.run();
            return;
        }
        super.onBackPressed();
    }
}
```

事件的注册代码**排在顶层语句之后**——所以先 `ui.button` 再 `event.click` 时控件已经存在；点了按钮后的回调里再查名字找 View。事件内部逻辑不好用 `if/else` 表达就用 C 形块套语句。

### 11.2 运行时 PfRt（`assets/visual/PfRt.tpl`）

一个 `public final class PfRt`，全部静态方法，33 KB。要点：

- 建界面：`uiText / uiButton / uiInput / uiCheck / uiProgress / uiImage / uiSpace / canvas`，都是往一个 `ScrollView` 里的竖向 `LinearLayout` 添加 View；命名控件存进 `views`（`LinkedHashMap<String,View>`）；图片按 `res` 名字找 `mipmap`/`drawable`。
- 取/设：`uiGetText / uiSetText / uiChecked / uiSetChecked / uiVisible / uiEnabled / uiColor / uiBg / uiProgressSet / uiClear`（找不到控件只打 `Log.w`，不崩）。
- 值：一切值都是 `Object`；`v(name)` 取变量（没有则 `""`），`set(name,value)` 写；`s()` 转字符串（整数值的 Double 会去掉 `.0`），`d()/i()/b()` 转数字/整数/布尔。
- 事件：`onClick/onLongClick` 给 View 设监听；`onChange` 监听 EditText 并把内容写进变量 `text`；`every(ms, r)` 循环定时（最小 30 ms）；`once(ms, r)` 延时；`onBack(r)` 赋给 `PfRt.back`（MainActivity 的 `onBackPressed` 会先调它）；`onAccel(r)` 注册加速度传感器，约 150 ms 节流，值写进 `ax/ay/az` 再在 UI 线程回调。
- 变量辅助：`op("+"|"-"|"*"|"/"|"%", a, b)`（任一为空/字符串时 `+` 做拼接，`/`、`%` 除零返回 0）、`neg`、`mfn(fn, x)`（abs/round/floor/ceil/sqrt/sin/cos/tan）、`pow/min/max/rand/len/sub/contains/replace/upper/lower/trim/split/num`、`cmp("*")`、`lop("and"|"or")`、`not`。
- 列表：`list()`、`lst(o)`（不是列表就包成单元素列表）、`ladd/lget/lset/lremove/lsize/lhas/ljoin`。
- 颜色/时间：`rgb/hex/randColor`、`now`、`timeFmt(pattern)`。
- 存储：`put/get`（`SharedPreferences("pf_store")`）、`fileWrite/fileAppend/fileRead/fileExists/fileDelete`（`openFileOutput` / 应用私有目录）。
- 网络：`httpGet(url, cb)`、`httpPost(url, body, cb)`——新线程 + `HttpURLConnection`，结果（或「错误: …」）放进变量 `result`，然后回主线程调 cb；超时 15 s。
- 设备：`vibrate(ms)`、`clipSet/clipGet`、`battery()`（百分比）、`model()`、`sw()/sh()`（屏幕像素）。
- 媒体：`beep()`（通知铃声）、`say(text)`（TextToSpeech，懒初始化）。
- 动画：`fade/move/scale/rotate`（`View.animate()`，属性动画，时长可为 0）。
- 画布：`GfxView` 记录圆/矩形/线/文字，`onDraw` 时重画；`gfxClear/gfxCircle/gfxRect/gfxLine/gfxText`。
- 系统：`log(text)`（`Log.i("PfRt", …)`）、`finish()`、`toast/dialog/setTitle`。
- 定时器/回调都在 `Handler(Looper.getMainLooper())` 上；`httpGet` 的网络线程是普通 `Thread`。

可视化程序的"类型"很弱（都是 `Object`）：表达式积木求值结果直接传给下一个；字面量默认值就是占位——用户改字面量就等于改值。生成的 Java 用匿名内部类（不依赖 lambda），所以 dx 回退也能编译（只要 class 版本允许）。

## 12. 测试与验证

### 12.1 单元测试（`app/src/test/java/com/pocketforge/ide/`，42 个全过）

用 Robolectric 4.11.1（`@Config(sdk = 33)`）在电脑 JVM 上跑真实 Activity 和真实构建引擎。

| 测试类 | 数量 | 覆盖内容 |
| --- | --- | --- |
| `SmokeTest` | 9 | 工程列表/模板/编辑器与设置页启动、布局预览渲染、zip 导出导入往返、**完整构建出 APK**（检查 classes.dex / manifest / arsc / icon / v2 签名块）、多文件多 Activity 工程（多包、Activity 扫描进 manifest）、图片打包并在布局里使用、控制台工程构建 |
| `VisualSmokeTest` | 12 | 操作目录覆盖所有领域且 ≥80 个操作、每个操作都能生成代码、积木嵌套 if/else 的关键生成行、字符串转义、积木程序 JSON 往返、节点链+数据线生成、节点图 JSON 往返、节点环保护、**积木工程构建出 APK**、**节点工程构建出 APK**、lambda 源码 + Java 11 库 jar 用 D8 构建成功、AAR 的 classes.jar 被提取并引用成功 |
| `DepTest` | 11 | 从 ECJ 报错识别 gson（import 报错 / 裸类名）、`NoClassDefFoundError: javax/lang/model/SourceVersion` 识别为内置组件且有 toolchain 标记、目录结构（URL/类/依赖顺序 okhttp→okio）、**真实流程**：工程用 Gson → 构建失败且 `BuildException.missing` 含 gson → 用假下载源安装假 jar → 同一工程构建成功、坏下载被拒绝且不留 `.part`、已装且通过校验的库不重复下载、AAR 通过内层 classes.jar 校验、内置组件不可在线安装、预检发现 android.jar/lambda-stubs 缺失并修复、写坏 android.jar 后能查出并修好 |
| `ShimApiTest` | 2 | 用隔离类加载器从 jar 加载 `SourceVersion` 验证行为（RELEASE_12、latestSupported、isIdentifier/isKeyword/isName）；扫描 shim 字节码：禁止 `java/lang/Runtime$Version`、`java/lang/Module`、`java/lang/invoke/*` 等 JDK-only 引用，核对引用的每个 `java.*` 类都在 android.jar 里、class 版本 ≤ 52 |
| `BlocklyCodecTest` | 8 | 目录只包含模板用到的字段/输入、`BlockProgram` 与 Blockly state 往返语义一致、手写 state 映射嵌套表达式/影子块/C 形 `B_then`、连续语句合并成一个 Blockly 栈、影子类型与布尔归一化、未知积木忽略、编辑器 Activity 能启动、**真实 Blockly 输出的 state 能被解析**（这段 JSON 来自 Node 无头跑 Blockly 保存的结果） |

### 12.2 电脑上的其他验证工具（`pocketforge/tools/`）

- **`tools/harness/run.ps1`**：不经过 Android，直接用 JDK 把 `com.pocketforge.engine` 编起来：`Harness <runDir> <android.jar> <template> <icon> <lambda-stubs.jar>`，跑「资源 → ECJ → D8 → 打包 → 签名」。它用 **`java --limit-modules java.base,java.xml,java.logging`** 运行——把 JDK 的 `java.compiler` 藏掉，模拟 Android 没有 `javax.*` 的环境；所以能复现「ECJ 依赖 javax.lang.model 但手机上没这个包」这类问题（前提是 shim 也放进类路径）。`run.ps1` 里 JDK/Android SDK 路径写死为作者本机路径，换机器要改。另有 `Harness.java`、`VisualSmoke.java`、`ModernTest.java`（lambda + Java 11 库）、`ImgTest.java` 等入口。
- **`tools/harness/check_shim_api.py`**：用 `android.jar` 逐条核对一个 jar 里 `java.*` 的类/方法/字段引用（沿父类/接口找），`run.ps1` 每次都会跑；`make_javax_shim.ps1` 也调它。
- **`tools/harness/make_javax_shim.ps1`**：从 `tools/javax-shim/src` 重新编译 `SourceVersion`（用 `android.jar` 当 bootclasspath、`-source 8 -target 8`），生成 `app/libs/javax-shim.jar` 并复制到 `tools/harness/libs/`。
- **`tools/blockly/test_headless.js`**：Node 22 里用 `vm` 加载 `blockly.min.js`、`pf-blockly.js`（`Blockly.inject` 换成 headless `Workspace`，给假的 `document`），用一份小目录跑 `PF.setup → PF.load → PF.save`，验证：积木定义生成、事件/嵌套表达式/C 形块/影子块状态能被 Blockly 接受并原样保存。输出包含真实 Blockly 保存的 state。
- **`tools/harness/apicheck.py`**（粗略检查 jar 用到的 `java.*` 与可疑方法名）、`axml_dump.py`（解析二进制 manifest）、`sig_dump.py`（看 APK 签名块）等辅助脚本。

**验证边界**：本机没有真机时，以下只在电脑 JVM / Robolectric / Node 里验证过，**真机上的最终确认还没做**（见下一节）：D8 在 ART 上的实际运行、WebView 里 Blockly 的实际渲染与拖拽、生成 APK 的安装与运行。

## 13. 已知限制、未验证项与风险

### 13.1 功能限制

- **只支持 Java 8 源级**（lambda 可以；record/sealed/文本块/switch 表达式不行）。引用库可以用更新版 javac 编译（ECJ 3.33 能读 class 55/61，D8 能 dex），但**工程自己的源码**不行。
- **没有注解处理**（`-proc:none`）→ Room/Dagger/ButterKnife 这类用不了；没有 Kotlin。
- **没有依赖解析**：除「缺库自动安装」目录里的库之外，要自己把 jar/aar 放进 `libs/`，传递依赖也要自己补齐（目录里只有 okhttp→okio、guava→failureaccess 两对）。
- **AAR 的资源/AndroidManifest/native 库不合并**：只取 `classes.jar` 和 `libs/*.jar`。所以 AndroidX/Material 这类带主题和资源的 AAR 编译能过，但运行时可能缺资源；纯代码 AAR 可以。
- **不做 core library desugaring**：库如果用到高版本 Java 的库 API，要确认 Android 26+ 上存在。
- **生成的 APK 只做 v2 签名**（无 v1）；Android 7.0 以下装不上（minSdk 26 本身也不需要 v1）。
- **应用签名密钥在 App 私有目录 `files/keys`**，所有工程共用一个别名 `default` 的密钥；「重置签名密钥」后旧版 APK 必须先卸载才能装新版。构建 App 自身时 release 用的是 debug 签名（`signingConfigs.debug`），如果真要上架商店得换成自己的发布密钥。
- **手机上看不到工程目录**（私有存储）；要拿出工程用「导出工程 (zip)」分享。
- **预览只是静态布局预览**，不执行 Java 代码；控制台程序的「运行」是构建后用 `DexClassLoader` 加载 `classes.dex` 跑 `main`（在 App 进程里）。
- **可视化编程**：只生成单个 `MainActivity`（没有多页面/RecyclerView/列表视图块）；值系统是 `Object`；事件只支持内置的 8 种；网络请求只有 GET/POST + 文本结果；生成时会覆盖 `MainActivity.java`/`PfRt.java`；积木编辑器只支持横屏（`sensorLandscape`）；节点编辑器没有缩放；画布是 immediate 模式不重绘历史图元；TTS/震动/传感器实际效果依赖设备。
- **积木/节点共用同一目录，但不是每件事在两边都同样顺手**：例如表达式积木在积木模式下可以从工具箱拖出，在节点模式下点「＋节点」时所有（含表达式）都在列表里。

### 13.2 仍未在真机上确认的事项（诚实声明）

开发过程中设备测试做了一部分，之后手机反复断连，以下事情**没有在实体 Android 设备上完成最终验证**：

- 1.9 的**完整构建链路**（ECJ 3.33 + 自写 `SourceVersion` + D8）在真机上从开始到生成 APK 并安装（1.5 曾在真机复现过 `NoSuchMethodError: version()Ljava/lang/Runtime$Version;` → 1.6 改了 shim；之后 JVM `--limit-modules` 验证通过，但真机没再跑到成功）。
- **Blockly 页面在真机 WebView 里的实际渲染与拖拽**：1.7 真机白屏（onReady 死锁），1.8 修了握手但 1.8 修复版之前漏了 `blockWeb.loadUrl`，1.9 源码里已补上（`VisualEditorActivity` 第 143 行），但真机确认还没做。
- D8 在 ART 上的运行（JVM 上正常；手机若 D8 失败会回退 dx，目前回退路径也没在真机验证）。
- 真机上的安装弹窗按钮（1.9 的「安装/取消」）、相机/传感器/etc.（这些是本软件生成的程序用到的 API，属于 Android 自身行为）。

**建议**：接手后第一件事就是把 1.9 装到真机，走一遍「新建可视化工程 → 积木页出现 → 拖积木 → 生成代码 → 构建 APK → 安装」。如果 Blockly 还是白屏，开 `chrome://inspect` 或看 logcat 里 `chromium` 的 console 错误；最常见的两个点是：`blockWeb.loadUrl(...)` 是否还在、`pf-blockly.js` 末尾的 `Android.onReady()` 是否还在。

### 13.3 已发现的小问题

- `SettingsActivity` 的「关于」里版本文字仍是 `v1.0 · 离线编译`、构建流程写着 `ECJ → dx → …`，是没跟着升级的旧文案（不影响功能）。
- `tools/harness/run.ps1` 里的 JDK/SDK 路径是作者本机的绝对路径。

## 14. 版本历史

| 版本 | 主要变化 |
| --- | --- |
| 1.0 / 1.1 | 手机端真编译真打包真签名；多文件/多 Activity；图片与资源表；布局预览；模板；导入导出；安装；设置 |
| 1.2 | 构建器升级：ECJ 3.13→**3.33**、dx→**D8**（R8 8.5.35，dx 回退）、lambda 桩、AAR 支持；**可视化编程**（积木 + 节点，17 领域→后来按代码是 16 类 106 操作） |
| 1.3 | 积木画布改成 Scratch 式自绘（榫口、C 形块、值槽、调色板、拖拽吸附）——后被 1.7 替换 |
| 1.4 | 修复真机 ECJ 初始化崩溃：加入 `javax-shim`（此版是**从 JDK 17 整包拷贝**的 146 个类） |
| 1.5 | 「缺库/缺组件 → 取消构建 / 自动安装 → 校验通过自动继续」；预检；SHA-1 校验；AAR 的 classes.jar 校验 |
| 1.6 | 真机复现 `Runtime.version()` 崩溃后：改成**自写最小 `SourceVersion`**（用 `android.jar` 编译，class 52）；新增 `check_shim_api.py`、`ShimApiTest`；`Preflight` 真正初始化 shim |
| 1.7 | 积木模式改为**内嵌 Blockly WebView**（从你的 `青芽图形化搭建示例.html` 抽取 Blockly；zelos 渲染器）；删除自绘 `BlockCanvasView`；新增 `BlocklyCodec`、`BlocklyCodecTest`、Node 无头测试 |
| 1.8 | 修 WebView 握手死锁（`PF.setup` 内调 onReady → 脚本末尾调 + onPageFinished 兜底）；你的「横屏版」：`sensorLandscape` + 字段下拉/数字输入；你的「修复版」：补 `blockWeb.loadUrl`（白屏真正原因）、候选值分隔符不再拆 `/` 和 `\|` |
| 1.9 | 图形化编程区构建成功弹窗改为「安装 / 取消」 |

更细的每版说明（包括每一步改了什么、验证数字、测试名）在 `docs/版本开发记录.md`（就是 1.9 开发时用的 README）。

## 15. 从源码构建、工具与二次开发

### 15.1 环境与构建

需要：JDK 17、Android SDK（`platforms;android-34`、`build-tools;34.0.0`）、Gradle 8.2（或 Android Studio 搭配该 SDK）。`local.properties` 不入库，用环境变量或自己建一个：

```powershell
$env:JAVA_HOME  = '<JDK 17>'
$env:ANDROID_HOME = '<Android SDK>'
cd pocketforge
gradle :app:testDebugUnitTest      # 42 个测试
gradle :app:assembleRelease        # app/build/outputs/apk/release/app-release.apk
```

- release 构建用 debug 签名（见 `app/build.gradle` 的 `signingConfig.signingConfigs.debug`），发布前换成自己的签名。
- 打包排除：`META-INF/DEPENDENCIES`、`META-INF/LICENSE*` 等（`packagingOptions`）；`aaptOptions.noCompress 'jar'`（jar 不压缩，便于运行时解压/加载）。
- 有 `.gitignore` 排除构建产物和密钥。

### 15.2 加一个可视化操作

1. 在 `app/src/main/java/com/pocketforge/visual/Op.java` 的 `LINES` 里加一行：`领域\tid\tkind\t标题\tJava 模板\t字段声明\t输入声明\tbody 槽位`。
   - 字段：`key|标签|默认值`（逗号分隔）；输入：`key|标签|类型(text/num/bool/any)|默认值`；body：逗号分隔槽位名。
   - 模板里用 `{f:key}`（字符串字面量已转义）、`{n:key}`（原样数值/布尔）、`{i:key}`（表达式或字面量）、`{b:slot}`（语句体）、`{u}`（唯一自增编号）。
   - 模板里**实际引用到的**字段/输入才会出现在积木上（`BlocklyCodec.usedFields/usedInputs`）；如果要用新运行时函数，先在 `assets/visual/PfRt.tpl` 里加方法。
2. 积木定义、工具箱、节点目录会自动跟上（都从目录生成）；运行现有测试，重点看 `VisualSmokeTest.catalogCoversAllDomains`（领域名不能是新的，否则测试的 `domains` 数组要更新）和 `BlocklyCodecTest`。
3. 节点/积木的字段标签如果想变成下拉，在标签里写括号候选列表（如 `运算(+ - * / %)`），`pf-blockly.js` 会解析。

### 15.3 重新生成 shim / 跑非 Android 引擎验证

```powershell
# 重新生成 app/libs/javax-shim.jar（需要 android.jar 已存在）
powershell -File pocketforge/tools/harness/make_javax_shim.ps1
# 纯 JVM 走一遍引擎（把 run.ps1 里的 JDK/SDK 路径改成你的；内部用 --limit-modules 藏 java.compiler）
powershell -File pocketforge/tools/harness/run.ps1 hello
# Node 无头跑 Blockly 桥
node pocketforge/tools/blockly/test_headless.js pocketforge/app/src/main/assets/visual out.json
```

`run.ps1` 依赖 `tools/harness/libs/` 里的 `ecj-3.33.0.jar`、`r8.jar`、`javax-shim.jar`（已入库）。

### 15.4 常见坑（维护时最容易踩的）

- **不要把 JDK 的 `javax.lang.model` 整包搬进 App**（1.4/1.5 这样做过）：JDK 17 的 `SourceVersion` 初始化会调 `Runtime.version()`，Android 14 没有 → `NoSuchMethodError`。现在 shim 只有自写的一个类，且**必须用 `android.jar` 编译**；改动后跑 `check_shim_api.py` 和 `ShimApiTest`。
- **WebView 页面必须 `loadUrl` + 握手**：`pf-blockly.js` 末尾调 `Android.onReady()`（放在 `PF.setup` 里面会死锁：JS 等 Android 调 setup，Android 等 JS 调 onReady）；Java 侧 `onPageFinished` 有兜底；`loadUrl("file:///android_asset/visual/blockly.html")` 不能漏。
- **Blockly 消息里的 `%` 必须转义成 `%%`**；字段标签的候选值分隔符不能包含 `/` 或 `|`（1.8 修复版改成了 `/[\s,，、;；]+/`，否则「运算(+ - * / %)」的下拉会被拆坏）。
- **积木 ↔ 程序模型的名字约定**：字段 `F_`、值输入 `V_`、语句输入 `B_`、事件 `next`；改任何一边都要同步 `BlocklyCodec` 和 `BlocklyCodecTest`。
- **D8 的调用**：`D8Command.builder()` 要求输出目录已存在；`D8.run()` 失败抛异常不要吞；回退 dx 用反射（主机没 dx 也能编引擎）。
- **`android.jar` 解压缓存**要校验 zip 里的关键条目（`android/app/Activity.class`），不能只看文件大小。
- **adb 在本开发机上不稳定**：如果 `device not found`/`error: closed`/pull 0 字节，先 `adb kill-server; adb start-server` 再试；模拟器（Android 9）传输尤其不靠谱。

## 16. 许可与致谢

- **作者：袁小铭**。项目许可：**MIT**（`LICENSE`）。
- 第三方组件与许可：见 `THIRD_PARTY_NOTICES.md`，许可原文在 `licenses/`。特别感谢 **Blockly（Google，Apache-2.0）**、**ECJ（Eclipse，EPL-2.0）**、**R8/D8（Google，BSD-3-Clause）**、**Robolectric（MIT）**、**JUnit（EPL-1.0）** 等开源项目。
- 可视化积木编辑器基于从 `青芽图形化搭建示例.html` 中抽取的 Blockly 完整包（仅 Apache-2.0 的 Blockly 部分；青芽专属积木/Python 生成器/Skulpt 未包含）。