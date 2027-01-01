# 掌上工坊 PocketForge 开源交接手册

> 当前发布状态：本子项目已作为 `pocketforge/` 目录并入 `yxm2026djdl/turing-lab` 的 `main`；独立的 `pocketforge` GitHub 仓库未创建。下文第 3 节的独立仓库发布步骤保留为将来拆分发布时参考。  
> 作者：袁小铭  
> 面向：接手的人 / AI 维护者  
> 目标：源码公开、许可完整、可复现构建、没有密钥泄漏。  
> 本文件不是法律意见；具体义务以各许可原文为准。

---

## 0. 一句话结论

**掌上工坊（PocketForge）1.9** 是装在 Android 手机里的 Java / Android 开发工具：写代码或拼积木/连节点 → 资源转译 → ECJ 编译 → D8/dx 生成 dex → 打包 → v2 签名 → 直接安装，全程离线。
本仓库（`pocketforge-oss`，git `main`，tag `v1.9.0`）包含：**完整源码（97+ 文件）、详细文档、MIT 许可证、第三方声明与许可原文、测试**。
**尚未完成的一步：GitHub 远端仓库还没建，也没推上去**——原因和命令见第 3 节。

---

## 1. 要把什么东西开源（清单）

### 1.1 必须公开（源码，仓库里已有）

| 路径 | 内容 | 规模 |
| --- | --- | --- |
| `pocketforge/app/src/main/java/com/pocketforge/engine/` | 构建引擎：资源表/AXML/布局编译/ECJ 编译/D8+dx/打包/v2 签名/缺库目录 | 16 个 Java，约 5,000 行 |
| `pocketforge/app/src/main/java/com/pocketforge/visual/` | 可视化编程：操作目录 `Op`、积木/节点模型、代码生成 `VisualCompiler`、`VisualProject`、`BlocklyCodec` | 7 个 Java |
| `pocketforge/app/src/main/java/com/pocketforge/ide/` | IDE：Activity、文件树编辑器、预览、构建流程（`BuildFlow`/`LibInstaller`/`Preflight`）、工程存储、安装器 | 17 个 Java |
| `pocketforge/app/src/main/res/`、`AndroidManifest.xml` | App 自身资源与清单（权限：安装、INTERNET） | 6 个资源文件 |
| `pocketforge/app/src/main/assets/visual/` | 内嵌 Blockly：`blockly.html`、`blockly.min.js`、`blockly-zh.js`、`pf-blockly.js`；运行时模板 `PfRt.tpl` | 5 个文件，约 1.2 MB |
| `pocketforge/app/src/main/assets/toolchain/` | `android.jar`（25 MB）、`lambda-stubs.jar`（626 KB） | 运行必需 |
| `pocketforge/app/src/main/assets/templates/` | 4 个模板图标 PNG | 约 50 KB |
| `pocketforge/app/libs/javax-shim.jar` | 自写最小 `javax.lang.model.SourceVersion` 编译产物 | 2.8 KB（源码在 tools） |
| `pocketforge/app/src/test/java/…/` | 5 个测试类、42 个测试 | 约 1,300 行 |
| `pocketforge/tools/javax-shim/src/…/SourceVersion.java` | shim 源码（**用 android.jar 编译**） | 1 个文件 |
| `pocketforge/tools/harness/` | 纯 JVM 引擎验证脚本：`run.ps1`、`Harness.java`、`ModernTest.java`、`VisualSmoke.java`、`check_shim_api.py`、`make_javax_shim.ps1`、`apicheck.py`、`axml_dump.py`、`sig_dump.py`、`libs/`（`ecj-3.33.0.jar`、`r8.jar`、`javax-shim.jar`） | 约 12 个文件 + 3 个 jar |
| `pocketforge/tools/blockly/test_headless.js` | Node 无头跑真 Blockly（验证积木定义/序列化） | 1 个文件 |
| `pocketforge/tools/make_icons.py` | 模板图标生成脚本 | 1 个文件 |
| `pocketforge/build.gradle`、`settings.gradle`、`gradle.properties`、`app/build.gradle` | 构建配置（AGP 8.2.0、compileSdk 34、依赖、打包排除） | 4 个文件 |

统计：主 Java 40 个文件 / 约 11,500 行；测试 5 个文件 / 约 1,300 行；资产 11 个文件；可视化操作 106 个 / 16 个领域。

### 1.2 必须一起公开（文档与许可，仓库里已有）

```text
LICENSE                     MIT，Copyright (c) 2026 袁小铭
README.md                   极其详细的软件介绍 + 构建/测试/目录/限制/历史
HANDOVER.md                 本文件（开源交接）
THIRD_PARTY_NOTICES.md      第三方组件与许可逐项声明
licenses/                   8 份许可原文/声明：
                            Apache-2.0.txt、EPL-2.0.html、EPL-1.0.html、
                            GPL-2.0-with-classpath-exception.txt、OpenJDK-ASSEMBLY_EXCEPTION.txt、
                            r8-LICENSE.txt、ecj-about.html、Robolectric-MIT.txt
docs/版本开发记录.md         1.2 → 1.9 的逐版开发记录与验证记录（原 README）
.gitignore                  排除构建产物、密钥、local.properties、APK
```

### 1.3 不要放进源码仓库的东西

- 构建缓存/产物：`.gradle/`、`**/build/`（本仓库 `.gitignore` 已排除）。
- `local.properties`（里面有本机 SDK 路径）。
- 任何密钥/凭据：`*.jks`、`*.keystore`、`*.key`、`*.pem`、`.env`、`.env.*`、`sk-*.txt`、应用手机目录里的 `files/keys/`（从不要打包/提交）。
- 用户的工程目录（`files/projects/`）与已构建 APK（`files/output/`）——这些是用户数据。
- 已构建的 App 安装包：`掌上工坊-1.9.apk`（37.8 MB）。**建议放到 GitHub Release 作为资产**，不要提交进 git。如果需要打包成 zip 一起分发，放在仓库之外的发布包里。

### 1.4 第三方文件（保留、不要删、换版本时更新声明）

- `pocketforge/app/src/main/assets/visual/blockly.min.js`、`blockly-zh.js` —— **Blockly**（Apache-2.0，从用户提供的 `青芽图形化搭建示例.html` 抽取，只取 Blockly 的 core/标准积木/JS 生成器/zelos 渲染器/中文语言包；青芽专属积木、Python 生成器、Skulpt 未包含）。
- `pocketforge/app/src/main/assets/toolchain/android.jar` —— Android SDK Platform API 34 桩（Apache-2.0 / SDK 条款）。
- `pocketforge/app/src/main/assets/toolchain/lambda-stubs.jar` —— OpenJDK 17 `java.lang.invoke` 类（**GPL-2.0 WITH Classpath-exception-2.0**）；由 `jmods/java.base.jmod` 提取（目前没有生成脚本，见第 8 节待办）。
- `pocketforge/tools/harness/libs/r8.jar`、`ecj-3.33.0.jar` —— R8/D8（BSD-3-Clause）、ECJ（EPL-2.0）；Gradle 依赖里也有同样的组件。
- `app/libs/javax-shim.jar` 与 `tools/javax-shim/src` —— 本项目原创最小实现，**不是** JDK 代码拷贝。

### 1.5 现在这些东西在哪

| 位置 | 说明 |
| --- | --- |
| `D:\deepseek-harness\default-workspace\pocketforge-oss\` | 本机 git 仓库（`main`，tag `v1.9.0`，作者 袁小铭）；已提交、工作区干净 |
| `D:\deepseek-harness\default-workspace\掌上工坊-1.9-开源.zip` | 同一份内容的 zip（不含 `.git`） |
| `D:\deepseek-harness\default-workspace\掌上工坊-1.9.apk` | 1.9 构建产物（37.78 MB，v2 签名），发布时可作为 Release 资产 |

---

## 2. 许可与第三方合规

- **项目许可**：根 `LICENSE` 是 MIT：`Copyright (c) 2026 袁小铭`。许可覆盖本项目原创部分；MIT 不会替换第三方许可。
- **逐项声明**：`THIRD_PARTY_NOTICES.md`，包括：
  - 随仓库文件：Blockly（Apache-2.0）、ECJ 3.33.0（EPL-2.0）、R8/D8 8.5.35（BSD-3-Clause）、`android.jar`（API 34，Apache-2.0 / SDK 条款）、OpenJDK `lambda-stubs.jar`（GPL-2.0+CE）、`javax-shim`（原创）。
  - Gradle 依赖：AndroidX AppCompat 1.6.1 / RecyclerView 1.3.2 / DocumentFile 1.0.1、Material 1.10.0、dalvik-dx 11.0.0_r3（Apache-2.0）、JUnit 4.13.2（EPL-1.0，测试）、Robolectric 4.11.1（MIT，测试）、AndroidX Test Core 1.5.0（Apache-2.0，测试）。
  - 「自动安装」目录（运行期从 Maven Central 下载到**用户工程**，不随仓库分发）：Gson 2.10.1、EventBus 3.3.1、Commons IO 2.11.0、Commons Lang3 3.12.0、Joda-Time 2.10.14、jsoup 1.16.1、OkHttp 3.12.13、Okio 1.17.5、Guava 32.1.2-jre、failureaccess 1.0.1。
- **规则**：
  1. 不要删除或修改 `LICENSE`、`THIRD_PARTY_NOTICES.md`、`licenses/` 里的第三方许可原文。
  2. 新增第三方代码/库：保留原许可全文 + 来源 URL/commit/版权人，更新 `THIRD_PARTY_NOTICES.md` 与 README，并加测试确认许可文件存在。
  3. 不要把根 `LICENSE` 改成覆盖第三方的说法。
  4. 作者署名保持「袁小铭」（LICENSE 与 README）。

---

## 3. 发布步骤

### 3.1 先建 GitHub 仓库（当前唯一缺的一步）

现状：SSH 认证可用（`C:/Users/fhj/.ssh/id_ed25519_turinglab`，账号 `yxm2026djdl`），但该账号目前只有 `turing-lab` 一个公开仓库，`pocketforge` / `PocketForge` / `pocketforge-ide` / `pocket-forge` 都不存在；本机没有 `gh`，也没有 API token——**没有创建仓库的权限**。

需要：在 GitHub 上新建一个 **public** 空仓库，建议名 `pocketforge`（不要勾 README / .gitignore / License，避免和本仓库冲突）；或者提供有 `repo` 权限的 token 后用 API 创建。

### 3.2 推送（在 `pocketforge-oss` 目录里执行）

```powershell
cd D:\deepseek-harness\default-workspace\pocketforge-oss
$env:GIT_SSH_COMMAND='ssh -i "C:/Users/fhj/.ssh/id_ed25519_turinglab" -o IdentitiesOnly=yes -o StrictHostKeyChecking=no'
git remote add origin git@github.com:yxm2026djdl/pocketforge.git
git push -u origin main
git push origin v1.9.0
git ls-remote origin          # 应看到 main 和 v1.9.0
```

（如果是从 zip 起步：解压到空目录 → `git init -b main` → `git config user.name "袁小铭"` → `git add -A` → `git commit -m "Initial open-source release: PocketForge 1.9"` → `git tag -a v1.9.0 -m "PocketForge 1.9 open-source release"` → 再执行上面 push。）

### 3.3 仓库元数据（建议）

- Description：`掌上工坊 PocketForge — 在 Android 手机上编译、打包、签名 APK 的开发工具（Java + 可视化积木/节点编程）`
- License：MIT（识别根 `LICENSE`）
- Topics：`android`, `ide`, `java`, `compiler`, `apk`, `blockly`, `visual-programming`, `on-device-build`
- Releases：新建 `v1.9.0` Release，附上 `掌上工坊-1.9.apk`（不要把密钥/工程/zip 里的手机数据附上）
- 可选：一张截图或 `docs/` 说明；如要做网站，另建 `gh-pages`（本软件不是单文件网页，**不需要**网站才能发布）。

### 3.4 发布后验证

```powershell
# 在临时目录克隆并跑测试（需要 JDK17 + Android SDK 34）
git clone git@github.com:yxm2026djdl/pocketforge.git pf-check
cd pf-check
gradle :app:testDebugUnitTest        # 期望 42 个测试全过
# 检查没有密钥/缓存入库
git ls-files | Select-String -Pattern '\.env|\.key$|\.pem$|keystore|local\.properties|/build/'
```

- 页面上能看到 README、LICENSE(MIT)、THIRD_PARTY_NOTICES、licenses/、pocketforge/、docs/、HANDOVER。
- 本机跑一遍 `git status --short` 应为空；**不要 force push / 改写已发布历史**。
- 说明：本项目的 `turing-lab` 仓库是另一个项目（图灵实验室）；本软件建议用独立仓库；如果一定要放进 `turing-lab`，作为 `pocketforge/` 目录提交到 `main`，并按那边的 `OPEN_SOURCE_HANDBOOK.md` 规则处理（只是源码/文档时站点无需更新）。

---

## 4. 最短技术地图（给接手者）

- `pocketforge/app/src/main/java/com/pocketforge/engine/` — 构建引擎，入口 `AppBuilder.build(Request)`。流程：`ResCollector`/`LayoutCompiler`（① 资源）→ `JavaCompile`（③ ECJ 3.33，Java 8 源级，bootclasspath = 解压的 android.jar + lambda-stubs.jar）→ `Dexer`（④ D8 优先，dx 反射回退）→ `Manifests`/`ApkWriter`（⑤⑥ 打包 + v2 签名）。
- `.../visual/` — `Op.java` 是唯一操作目录（106 行定义，制表符分隔 DSL）；`VisualCompiler` 把积木树/节点图编译成 `MainActivity.java`；`VisualProject.generate()` 还写 `PfRt.java`（来自 `assets/visual/PfRt.tpl`）。`BlocklyCodec` 负责 `BlockProgram ⇄ Blockly state JSON`。
- `.../ide/` — `EditorActivity`（文件树/标签/查找替换）、`PreviewActivity`（布局预览 / 控制台运行）、`VisualEditorActivity`（积木 WebView + 节点画布）、`BuildFlow`（预检 → 构建 → 缺库弹窗 → 自动安装 → 重试）、`LibInstaller`、`Preflight`、`ProjectStore`、`Installer`、`Toolchain`。
- **测试**：`app/src/test/java/...` 5 类 42 个；`tools/harness/run.ps1`（JVM 引擎，`--limit-modules` 藏 `java.compiler`）；`tools/harness/check_shim_api.py`（用 android.jar 查 shim 的 API 引用）；`tools/blockly/test_headless.js`（Node 无头 Blockly）。
- 详细功能、命令、目录、限制见 `README.md`；逐版历史见 `docs/版本开发记录.md`。

---

## 5. 必须遵守的维护纪律

1. **改完跑测试**：至少 `gradle :app:testDebugUnitTest`（42 个）；动 Blockly 桥就再跑 `node tools/blockly/test_headless.js`；动 shim 就跑 `check_shim_api.py`（`make_javax_shim.ps1` 会自动跑）；动引擎就再跑 `tools/harness/run.ps1`。
2. **永远不要把 JDK 的 `javax.lang.model` 整包拷进 App**（1.4/1.5 的教训：真机 `NoSuchMethodError: version()Ljava/lang/Runtime$Version;`）。shim 必须用 `android.jar` 编译；只保留实际用到的类（目前只有 `SourceVersion`）。
3. **WebView 三件套不能少**：`blockWeb.loadUrl("file:///android_asset/visual/blockly.html")`、`pf-blockly.js` **脚本末尾**的 `Android.onReady()`、Java 侧 `onPageFinished` 兜底。onReady 绝不能只写在 `PF.setup` 里（会死锁，白屏）。
4. **Blockly 约定**：块类型 = op id；字段 `F_`、值输入 `V_`、语句输入 `B_`、事件的 `next` 主体；影子块 `pf_text`/`pf_num`/`pf_bool`（`VALUE`）；消息里的 `%` → `%%`；字段候选值分隔符按 `/[\s,，、;；]+/`。改任一边同步 `BlocklyCodec` 与 `BlocklyCodecTest`。
5. **不提交**：`build/`、`.gradle/`、`local.properties`、签名文件/密钥、`.env`、用户工程与 APK。不要把手机上的 `files/keys` 或真实工程打包发布。
6. **不要 force push / 重写已发布的历史**；提交信息用英文动词开头（`Add …` / `Fix …`）。
7. **诚实**：未在设备/真机验证的东西要在交付里写明（参见 README 13.2）。不要只改本地文件就当已发布。
8. 版本号在 `app/build.gradle`（改 versionName 同时加 versionCode）；设置页「关于」文案（`v1.0 · 离线编译`、`ECJ → dx`）还是旧的，待清理。
9. 作者署名保持「袁小铭」；不要改 LICENSE 的版权人/年份。

---

## 6. 走过的坑（不要再犯）

| 时间点 | 现象 | 根因 | 修法 |
| --- | --- | --- | --- |
| 1.4 | 手机：`NoClassDefFoundError: …FileSystem` → `ClassNotFoundException: javax.lang.model.SourceVersion` | Android 没有 `javax.lang.model` | 1.4 把 JDK 17 的 146 个 `javax.*` 类拷进 App |
| 1.5 | 手机：`NoSuchMethodError: No static method version()Ljava/lang/Runtime$Version;`（`SourceVersion.<clinit>`） | JDK 17 的 `SourceVersion` 调 Java 9 的 `Runtime.version()`，Android 14 没有 | 1.6 自写最小 `SourceVersion`，**用 android.jar 编译**；新增 `check_shim_api.py`、`ShimApiTest`；`Preflight` 真正初始化该类 |
| 1.7 | 手机积木页一片黑 | `pf-blockly.js` 在 `PF.setup` 里才调 `Android.onReady()`；Android 等 onReady 才调 setup → 死锁 | 1.8：脚本末尾调 onReady + `onPageFinished` 兜底；`setupWeb` 幂等 |
| 1.8 修复版前 | 仍白屏 | `VisualEditorActivity` 漏了 `blockWeb.loadUrl(...)`，页面根本没加载 | 1.8 修复版补上 |
| 1.8 修复版 | 「运算(+ - * / %)」下拉坏 | 字段候选值用 `/[\s,，、;/|]+/` 切，把 `/` 和 `|` 本身也切了 | 改成 `/[\s,，、;；]+/` |
| 1.1– | 字段标签里的 `%` 被 Blockly 当占位符 | 消息没转义 | `escapeMsg` 把 `%` → `%%` |
| 1.2 | dx 不认 v55+ 的 class | dx 只懂 ≤52 | D8 优先；dx 仅回退（`Dexer`，反射调用） |
| 1.5 | 半截下载 | 直接写目标文件 | 写 `.part` → 校验 SHA-1/zip/类 → 改名，失败删掉 |
| 设备 | `adb` 反复 `device not found` / `error: closed` / pull 0 字节 | 本机 adb/设备不稳 | `adb kill-server; adb start-server` 重试；pull 失败重试 |

---

## 7. 发布前验收清单

- [ ] `git status --short` 干净；`main` 和 `v1.9.0` 已推到 `origin`
- [ ] 仓库是 public；页面 License 显示 MIT
- [ ] `LICENSE`（Copyright 2026 袁小铭）、`THIRD_PARTY_NOTICES.md`、`licenses/` 8 个文件都在
- [ ] `git ls-files` 里没有 `.env` / `.key` / `.pem` / `keystore` / `local.properties` / `build/`
- [ ] 全新 clone 后 `gradle :app:testDebugUnitTest` 42 个全过
- [ ] README 里的数字与当前一致（40 个主 Java、106 个操作、42 个测试）
- [ ] Release 资产：`掌上工坊-1.9.apk`（可选，但建议）
- [ ] 真机验证 1.9：积木页渲染、拖积木、生成代码、构建 APK、安装/取消弹窗（**目前还没做，见下节**）

---

## 8. 待办与建议（接手后优先做）

1. **真机验证 1.9**（最高优先）：手机安装 1.9 → 新建「可视化编程」工程 → 横屏积木页应出现左侧分类与画布 → 拖一个积木 → 生成代码 → 构建 APK → 弹窗点「安装」。若没出现，看 logcat 里 `chromium` 的 console 报错，先查上面第 5 节的三件套。再验证一次「普通工程用 Gson → 缺库弹窗 → 自动安装 → 继续构建」。
2. `SettingsActivity` 的「关于」文案（版本/构建流程）更新。
3. `tools/harness/run.ps1` 里的 JDK/SDK 绝对路径改成可传参/读环境变量。
4. 给 `lambda-stubs.jar` 写生成脚本（目前是从 JDK 17 `jmods/java.base.jmod` 手工提取 `java/lang/invoke` 类；许可声明里已注明来源与 GPL-2.0+CE）。
5. 记录 Blockly 的版本号（目前只能从示例 HTML 推断，未标具体版本）；如需要，可替换为官方发布版 Blockly 并重新验证 `test_headless.js` 与 `BlocklyCodecTest`。
6. 可选：GitHub Pages 落地页、截图；Release 说明。
7. 如果将来把 `turing-lab` 的站点/手册用于多项目，建议把本软件也登记进那边的索引（这是另一个仓库的事，按 `OPEN_SOURCE_HANDBOOK.md` 处理）。

---

## 9. 联系与署名

- 作者：**袁小铭**（GitHub：`yxm2026djdl`）
- 许可：MIT（`LICENSE`）
- 第三方来源与许可：`THIRD_PARTY_NOTICES.md`、`licenses/`