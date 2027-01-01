# 第三方组件与许可声明（THIRD_PARTY_NOTICES）

本项目（掌上工坊 / PocketForge）的原创部分使用根目录 `LICENSE` 的 **MIT** 许可；下面这些第三方组件仍受各自许可约束，MIT 不替换它们。

## 随仓库直接包含的第三方文件

| 组件 | 版本 | 许可 | 仓库中的位置 | 来源 |
| --- | --- | --- | --- | --- |
| Blockly（core + 标准积木 + JavaScript 生成器 + zelos 渲染器 + 中文语言包） | 从用户提供的 `青芽图形化搭建示例.html` 中抽取的完整包 | **Apache-2.0** | `pocketforge/app/src/main/assets/visual/blockly.min.js`、`blockly-zh.js` | <https://github.com/google/blockly> |
| Eclipse Compiler for Java (ECJ) | 3.33.0 | **EPL-2.0** | Gradle 依赖 `org.eclipse.jdt:ecj:3.33.0`；`pocketforge/tools/harness/libs/ecj-3.33.0.jar`（harness 用） | <https://www.eclipse.org/jdt/> |
| R8 / D8 | 8.5.35 | **BSD-3-Clause**（jar 内自带完整清单见 `licenses/r8-LICENSE.txt`） | Gradle 依赖 `com.android.tools:r8:8.5.35`；`pocketforge/tools/harness/libs/r8.jar` | <https://r8.googlesource.com/r8> |
| Android SDK Platform `android.jar` | API 34 | Apache-2.0（AOSP 平台代码）/ Android SDK 条款 | `pocketforge/app/src/main/assets/toolchain/android.jar` | <https://developer.android.com/> |
| OpenJDK `java.lang.invoke` 类（lambda 编译桩） | JDK 17 | **GPL-2.0 WITH Classpath-exception-2.0**（`licenses/GPL-2.0-with-classpath-exception.txt`、`licenses/OpenJDK-ASSEMBLY_EXCEPTION.txt`） | `pocketforge/app/src/main/assets/toolchain/lambda-stubs.jar`（从 JDK `jmods/java.base.jmod` 的 `java/lang/invoke` 提取） | <https://github.com/openjdk/jdk17u> |
| `javax.lang.model.SourceVersion` 最小实现（`javax-shim`） | — | 本项目原创实现（API 名称遵循 Java SE 规范；JDK 参考实现为 GPL-2.0+CE） | `pocketforge/tools/javax-shim/src/javax/lang/model/SourceVersion.java` → `pocketforge/app/libs/javax-shim.jar` | 本项目 |

说明：`android.jar` 是 SDK 里的平台桩（stub），App 会把它解压出来作为手机端 ECJ 的 bootclasspath；`lambda-stubs.jar` 只是编译期用的类型桩（`java.lang.invoke` 类），不会被当作可执行代码运行。

## 通过 Gradle 依赖的组件（不随源码分发，构建时从 Maven 仓库获取）

完整版本见 `pocketforge/app/build.gradle`。

| 组件 | 版本 | 许可 | 备注 |
| --- | --- | --- | --- |
| AndroidX AppCompat / RecyclerView / DocumentFile / Core 等 | 见 build.gradle | Apache-2.0 | |
| Material Components for Android | 1.10.0 | Apache-2.0 | |
| dalvik-dx（`com.jakewharton.android.repackaged:dalvik-dx`） | 11.0.0_r3 | Apache-2.0 | AOSP dx 的重新打包，dx 回退用 |
| JUnit | 4.13.2 | EPL-1.0 | 仅测试 |
| Robolectric | 4.11.1 | MIT（Copyright (c) 2010 Xtreme Labs, Pivotal Labs and Google Inc.；全文见 `licenses/Robolectric-MIT.txt`） | 仅测试 |
| AndroidX Test Core | 1.5.0 | Apache-2.0 | 仅测试 |

## 只在「自动安装库」功能里运行时下载的库（不在仓库里）

工程代码引用了某个库但 `libs/` 里没有时，App 会从 Maven Central 下载到用户的工程目录并校验 SHA-1。当前目录：Gson 2.10.1（Apache-2.0）、EventBus 3.3.1（Apache-2.0）、Commons IO 2.11.0（Apache-2.0）、Commons Lang3 3.12.0（Apache-2.0）、Joda-Time 2.10.14（Apache-2.0）、jsoup 1.16.1（MIT）、OkHttp 3.12.13（Apache-2.0）、Okio 1.17.5（Apache-2.0）、Guava 32.1.2-jre / failureaccess 1.0.1（Apache-2.0）。

## 许可原文

| 文件 | 内容 |
| --- | --- |
| `licenses/Apache-2.0.txt` | Apache License 2.0 |
| `licenses/EPL-2.0.html` | Eclipse Public License 2.0 |
| `licenses/EPL-1.0.html` | Eclipse Public License 1.0 |
| `licenses/GPL-2.0-with-classpath-exception.txt` | GPL 2.0 全文 + Classpath Exception（来自 JDK 17 `legal/java.base/LICENSE`） |
| `licenses/OpenJDK-ASSEMBLY_EXCEPTION.txt` | OpenJDK Assembly Exception |
| `licenses/r8-LICENSE.txt` | R8 自带的完整许可清单（BSD-3-Clause 等） |
| `licenses/ecj-about.html` | ECJ jar 里的 about.html |
| `licenses/Robolectric-MIT.txt` | Robolectric MIT License 全文 |

## 补充说明

- 从用户提供的 `青芽图形化搭建示例.html` 只抽取了 Blockly 的 Apache-2.0 部分；其中青芽专属的单片机积木、Python 生成器和 Skulpt 仿真**没有**进入本仓库。
- 本声明不是法律意见，具体义务以各许可原文为准。