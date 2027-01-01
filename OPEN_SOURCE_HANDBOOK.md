# 图灵实验室（Turing Lab）开源与发布交接手册

> 面向：接手的其他 AI / 维护者  
> 这份是**开源发布/许可证/GitHub Pages 交接**；模拟器本身的技术架构与开发交接请看 `SIMULATOR_HANDOFF.md`。  
> 目标：保证仓库继续公开、许可完整、网站可用、历史可维护、没有密钥泄漏。  
> 本手册不是法律意见。LGPL / ISC / MIT 的具体义务请以各自许可文本和最终发布方式为准。

---

## 0. 一句话结论

当前项目已经是一个 **公开 GitHub 仓库 + MIT 项目许可 + 第三方许可声明 + GitHub Pages 在线站点**：

- 仓库：<https://github.com/yxm2026djdl/turing-lab>
- 在线站：<https://yxm2026djdl.github.io/turing-lab/>
- 默认分支：`main`
- 项目许可：MIT（根目录 `LICENSE`）
- 当前站点发布分支：`gh-pages`（本机独立 worktree）
- 作者：`yxm2026djdl <yxm2026djdl@qq.com>`

**AI 接手时不要只推 `main` 就以为网站更新了。** 本仓库的真实站点文件在独立 `gh-pages` worktree 中，见第 5 节。

---

## 1. 最重要的项目铁律

### 1.1 不许预先编好的 ROM

项目 README 顶部的铁律是：

> 不许预先编好的 ROM。程序/图案必须由门电路、触发器或运行时写入的内存（RAM）产生，不能塞一张写死的表。

因此：

- AI 生成电路功能明确拒绝 `ROM` 类型。
- 8051 的程序放在程序 RAM，可右键编辑，不是预烧 ROM。
- RV32IMAC 的程序/数据放在 4096×32 RAM 宏，可右键编辑。
- 时钟屏/图案如果由逻辑计算，必须说明算法来源，不能偷偷塞点阵表。
- 不要为了省事把程序、像素、字库、图案写死成 ROM 或硬编码表。

### 1.2 后续芯片还原只要门级

用户此前明确要求：

> 以后还原芯片只要门级电路。

因此维护时：

- 还原芯片默认只做门级实现。
- 不要自动追加晶体管级/MOSFET 网表。
- 除非用户明确要求，不要重做已有晶体管网表。
- 存储器/显示等宏单元要明确标注为宏，不要冒充逐门/逐管实现。
- 透明说明“门级规模、DFF 数量、宏单元、验证结果”。

### 1.3 网站必须保持可用

任何改动后都要：

1. 跑本地测试；
2. 更新 `main`；
3. 更新 `gh-pages` 站点；
4. 等 Pages 构建；
5. 用真实 URL 验证；
6. 不要只改本地文件就结束。

### 1.4 不要泄漏密钥

- 不要提交 DeepSeek API Key、SSH 私钥、`.env`、`*.key`、`*.pem`。
- 仓库 `.gitignore` 已忽略 `.env.*`、`sk-*.txt`、`*.key`、`*.pem`、`_*.js`、`_*.html`、`node_modules/`、`dist/`、`build/`、日志等。
- 但这只是第一道防线：公开前仍要检查 git 历史与 `git ls-files`。
- AI API Key 只存在浏览器 `sessionStorage`，不提交、不写入 `.dlym`。
- SSH 私钥只留在本机，路径可写进交接文档，**绝不能把私钥内容写进仓库或聊天**。

---

## 2. 当前关键路径清单

### 2.1 主工作树（源码、文档、测试）

```text
D:\deepseek-harness\default-workspace\logic-lab
```

这是主要编辑目录。`git remote` 指向：

```text
origin  git@github.com:yxm2026djdl/turing-lab.git
```

### 2.2 独立的 gh-pages 站点工作树

```text
D:\deepseek-harness\default-workspace\turing-lab-ghpages
```

这是一个 Git worktree，分支为 `gh-pages`，只放站点文件：

```text
D:\deepseek-harness\default-workspace\turing-lab-ghpages\index.html
D:\deepseek-harness\default-workspace\turing-lab-ghpages\turing-lab.html
```

当前结构：

```text
D:/deepseek-harness/default-workspace/logic-lab          [main]
D:/deepseek-harness/default-workspace/turing-lab-ghpages [gh-pages]
```

（提交号会变化，以 `git worktree list`、`git log` 为准。）

### 2.3 SSH 与浏览器

```text
SSH key:   C:/Users/fhj/.ssh/id_ed25519_turinglab
Edge:      C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe
Node:      C:\Users\fhj\tools\nodejs\node.exe
```

推送时使用：

```powershell
$env:GIT_SSH_COMMAND='ssh -i "C:/Users/fhj/.ssh/id_ed25519_turinglab" -o IdentitiesOnly=yes -o StrictHostKeyChecking=no'
```

注意：这是**本机路径**，不要把私钥复制进仓库；换机器时先配置好新的 SSH key。

### 2.4 可选旧部署包

```text
D:\deepseek-harness\default-workspace\turing-lab-site.zip
```

这是历史遗留的站点压缩包，**不是当前权威来源**。当前权威来源是主工作树里的 `turing-lab.html` 和 `index.html`。除非用户明确要求，不要用旧压缩包覆盖新版本。

---

## 3. 开源文件清单（哪些文件是开源的一部分）

### 3.1 根目录交付物与文档

```text
logic-lab\
├─ LICENSE                       MIT 项目许可（作者 yxm2026djdl）
├─ README.md                     项目总说明、功能、验证、部署、作者与许可
├─ THIRD_PARTY_NOTICES.md        第三方来源与许可声明
├─ OPEN_SOURCE_HANDBOOK.md       本文件：给其他 AI 的开源/发布交接手册
├─ index.html                    跳转到 turing-lab.html 的入口
├─ turing-lab.html               单文件交付物：完整应用（约 1.5 MB，无外部依赖）
├─ .gitignore                    忽略临时文件、构建产物、密钥
├─ verify-core.js                仿真内核测试（Node）
├─ verify-ui.js                  真实浏览器交互测试（Node + Edge/Chrome 无头）
├─ verify-layout.js              预设布局测试
├─ verify-rv32imac.js            RV32IMAC 回归
├─ verify-tl16.js                TL16 回归
├─ verify-transistors.js         4004/8086 晶体管级验证
├─ verify-8051-transistors.js    8051 晶体管网表验证
├─ 4004-transistors.json         4004 子集 MOSFET 网表（生成物）
├─ 8086-transistors.json         8086 子集 MOSFET 网表（生成物）
├─ 8051-transistors.json         8051 MOSFET 网表（生成物，约 4.5 MB）
├─ screens\                      截图目录
└─ tools\                        生成器、来源、许可、综合/转换脚本
```

### 3.2 第三方门级来源与生成链

```text
logic-lab\tools\
├─ 8051-netlist.json             8051 紧凑门级网表
├─ convert-yosys-8051.js         Yosys JSON → 紧凑网表（8051）
├─ convert-yosys-rv32.js         Yosys JSON → 紧凑网表（RV32）
├─ gen-8051-transistors.js       8051 门级 → MOSFET 网表生成器
├─ 8051\
│  ├─ oc8051\                    oc8051 RTL 来源（29 个文件，LGPL-2.1）
│  ├─ LGPL-2.1.txt               LGPL 2.1 全文
│  ├─ README.md                  8051 来源、综合、转换说明
│  ├─ clock32_scan.v             8051 时钟扫描/着色门级电路源码
│  └─ …
└─ rv32imac\
   ├─ picorv32.v                 PicoRV32 源码（ISC）
   ├─ COPYING                    PicoRV32 ISC 许可全文
   ├─ rv32a_pcpi.v               本项目自研 RV32A PCPI 扩展
   ├─ rv32imac_top.v             顶层包装（PicoRV32 + A 扩展）
   ├─ synth.ys                   Yosys 综合脚本
   ├─ demo.S                     演示程序汇编
   └─ README.md                  来源、许可、综合命令
```

### 3.3 需要一起分发的许可/声明

```text
logic-lab\LICENSE
logic-lab\THIRD_PARTY_NOTICES.md
logic-lab\tools\8051\LGPL-2.1.txt
logic-lab\tools\8051\oc8051\
logic-lab\tools\8051\README.md
logic-lab\tools\rv32imac\COPYING
logic-lab\tools\rv32imac\README.md
logic-lab\tools\rv32imac\picorv32.v
logic-lab\tools\rv32imac\rv32a_pcpi.v
logic-lab\tools\rv32imac\rv32imac_top.v
logic-lab\tools\rv32imac\synth.ys
logic-lab\tools\rv32imac\demo.S
```

### 3.4 各芯片/预设的来源位置

| 内容 | 位置 |
| --- | --- |
| 应用主文件 | `logic-lab\turing-lab.html` |
| 8051 门级网表 | `logic-lab\tools\8051-netlist.json`；嵌入在 `turing-lab.html` 的 `G8051_NET` |
| 8051 晶体管网表 | `logic-lab\8051-transistors.json` |
| 8051 源码 | `logic-lab\tools\8051\oc8051\` |
| 8051 时钟扫描/着色 | `logic-lab\tools\8051\clock32_scan.v`；嵌入在 `turing-lab.html` 的 `CLOCK32_SCAN_NET` |
| RV32IMAC 源码 | `logic-lab\tools\rv32imac\picorv32.v` + `rv32a_pcpi.v` + `rv32imac_top.v` |
| RV32IMAC 网表 | `logic-lab\tools\convert-yosys-rv32.js` 生成；嵌入在 `turing-lab.html` 的 `RV32IMAC_NET` |
| 4004 晶体管网表 | `logic-lab\4004-transistors.json` |
| 8086 晶体管网表 | `logic-lab\8086-transistors.json` |
| 图像 | `logic-lab\screens\01-…` 到 `30-8051-clock.png` |
| 站点入口 | `logic-lab\index.html`；`turing-lab-ghpages\index.html` |
| 站点主文件 | `turing-lab-ghpages\turing-lab.html` |

---

## 4. 许可证与第三方合规

### 4.1 本项目自身

根目录 `LICENSE` 是 **MIT License**：

```text
Copyright (c) 2026 yxm2026djdl <yxm2026djdl@qq.com>
```

MIT 允许使用、复制、修改、合并、发行、再许可和销售，但必须保留版权与许可声明。

**但 MIT 只覆盖本项目原创部分，不会自动替换第三方许可。**

### 4.2 PicoRV32（RV32IMAC 核）

- 来源：PicoRV32，`https://github.com/YosysHQ/picorv32`
- 许可：**ISC License**
- 版权：Claire Xenia Wolf
- 许可证文件：`tools\rv32imac\COPYING`
- 源码：`tools\rv32imac\picorv32.v`
- 在本项目中的派生：门级网表嵌入 `turing-lab.html` 的 `RV32IMAC_NET`；自研 A 扩展在 `tools\rv32imac\rv32a_pcpi.v`。
- 发布时必须保留 `COPYING`、源码和 `THIRD_PARTY_NOTICES.md` 声明，不要删除或改成 MIT。

### 4.3 oc8051（8051 门级/晶体管网表）

- 来源：OpenCores 8051 核（`oc8051`）整理版，`https://github.com/lzg666456/oc8051`
- 快照：`d7f17a1`
- 许可：**GNU LGPL 2.1**
- 许可证全文：`tools\8051\LGPL-2.1.txt`
- 源码：`tools\8051\oc8051\`（29 个 RTL 文件）
- 既有补丁：`oc8051_uart.v` 的 `intr` 方向修正（`input` → `output`，见 `THIRD_PARTY_NOTICES.md` 与 `tools\8051\README.md`）。
- 派生网表：
  - `tools\8051-netlist.json`
  - `8051-transistors.json`
  - 嵌入 `turing-lab.html` 的 `G8051_NET`
- 发布时必须保留 **LGPL-2.1 许可证、RTL 源码、生成脚本、来源说明**；不要删除 `tools\8051`。
- 如你修改 oc8051 源码，应记录修改内容并继续按 LGPL 2.1 分发。
- 对于二进制/网表分发，LGPL 的“对应源码”要求请以正式法律意见为准；本仓库当前的做法是同时保留 RTL 源码、生成脚本和许可证。

### 4.4 其他第三方

- Yosys 只用于生成，不打包进仓库；不要声称仓库包含 Yosys 源码。
- 如果新增第三方代码/网表，请：
  1. 把来源放进 `tools/<name>/`；
  2. 保留许可证原文；
  3. 更新 `THIRD_PARTY_NOTICES.md`；
  4. 在 README 标明来源；
  5. 在 `turing-lab.html` 或生成脚本中保留可追溯说明；
  6. 增加测试确认编译/仿真/许可文件存在。

### 4.5 公开仓库前必须检查

```powershell
cd D:\deepseek-harness\default-workspace\logic-lab
git ls-files | Select-String -Pattern '\.env|\.key|\.pem|sk-|secret|token'
git ls-files | Select-String -Pattern 'OPEN_SOURCE_HANDBOOK|LICENSE|COPYING|LGPL'
git status --short
```

如果仓库当前是私有的，改成 **Public** 之前：

- 整个 Git 历史会一起公开，不只是当前文件。
- 检查历史里有没有曾经提交过的 API Key、SSH key、私人信息。
- 如果历史中有密钥，先清理历史/轮换密钥，再公开；不要只删除最新文件。
- 本文档没有执行“历史密钥清理”；这是公开前的硬检查。

---

## 5. 标准发布流程（可直接照做）

### 5.1 先进入主工作树并确认真实状态

```powershell
cd D:\deepseek-harness\default-workspace\logic-lab
git remote -v
git branch --show-current
git worktree list
git status --short
git log --oneline -5
```

预期：

- 当前分支：`main`
- `origin` 指向 `git@github.com:yxm2026djdl/turing-lab.git`
- `git worktree list` 同时看到 `logic-lab`（main）和 `turing-lab-ghpages`（gh-pages）
- 工作树没有意外修改

### 5.2 修改应用或文档

- 单文件应用就是 `turing-lab.html`；没有打包步骤，直接编辑。
- 新功能应同时更新：
  - `turing-lab.html`
  - 相关测试（`verify-*.js`）
  - `README.md`
  - 必要的 `screens\*.png`
  - 必要的新第三方来源/许可/生成脚本
  - `THIRD_PARTY_NOTICES.md`（如有第三方）
- 项目铁律：不许预烧 ROM；后续芯片还原只做门级（除非用户明确要求）。
- 不要提交：
  - `dist/`
  - `node_modules/`
  - `_*.js` / `_*.html`
  - `.env.*` / `sk-*.txt` / `*.key` / `*.pem`
  - 临时截图目录、调试日志

### 5.3 跑全套测试

在 `logic-lab` 里：

```powershell
node verify-core.js
node verify-ui.js
node verify-layout.js
node verify-rv32imac.js
node verify-tl16.js
node verify-8051-transistors.js
node verify-transistors.js
```

当前（本手册编写时）预期：

```text
verify-core.js               341 assertions
verify-ui.js                 172/172
verify-layout.js             36 presets / 24510 nodes
verify-rv32imac.js           7 assertions
verify-tl16.js               8 assertions
verify-8051-transistors.js   9 assertions
verify-transistors.js        9 assertions
```

如果测试数量因新增功能增加，更新 README 的“验证”和“文件”两节，不要保留旧数字。

### 5.4 提交并推送 main

```powershell
cd D:\deepseek-harness\default-workspace\logic-lab
git add turing-lab.html README.md THIRD_PARTY_NOTICES.md verify-*.js screens tools
git status --short
git commit -m "Describe your change"
$env:GIT_SSH_COMMAND='ssh -i "C:/Users/fhj/.ssh/id_ed25519_turinglab" -o IdentitiesOnly=yes -o StrictHostKeyChecking=no'
git push origin main
```

注意：

- `git add` 前一定看 `git status`；不要把临时文件/密钥加进去。
- 不要 `git push --force`，除非用户明确要求且你确认历史。
- 本机 PowerShell 有时会把 Git 输出到 stderr 显示成 `NativeCommandError`，甚至显示 exit code 1；**以输出里的 `main -> main` 和后续 `git ls-remote` / 页面结果为准**，不要盲目重试或改历史。

### 5.5 发布到 GitHub Pages（当前实际流程）

先确认 GitHub 仓库 `Settings → Pages` 的 Source。当前实际线上内容由 `gh-pages` 分支提供；`README.md` 里“部署成网站”的通用步骤写的是 `main/(root)`，那段不是本仓库当前专用流程。

本机流程：

```powershell
cd D:\deepseek-harness\default-workspace\turing-lab-ghpages
Copy-Item D:\deepseek-harness\default-workspace\logic-lab\turing-lab.html .\turing-lab.html -Force
Copy-Item D:\deepseek-harness\default-workspace\logic-lab\index.html .\index.html -Force
git status --short
git add turing-lab.html index.html
git commit -m "Publish latest site"
$env:GIT_SSH_COMMAND='ssh -i "C:/Users/fhj/.ssh/id_ed25519_turinglab" -o IdentitiesOnly=yes -o StrictHostKeyChecking=no'
git push origin gh-pages
```

要点：

- `gh-pages` worktree 只保留 `index.html` 和 `turing-lab.html` 两个站点文件；不要把它变成第二份源码仓库。
- 主仓库里的 `README.md`、`LICENSE`、`tools/` 不需要复制到站点。
- `index.html` 只是跳转到 `turing-lab.html` 的入口；`turing-lab.html` 是完整应用。
- 如果你只改了源码文档、没有改 `turing-lab.html`，站点无需更新。
- 如果 GitHub Pages 设置将来改成 `main/(root)`，则上面 gh-pages 发布不会生效；先看 Settings → Pages，不要同时假设两条路径都行。

### 5.6 等 GitHub Pages 构建并验证

Pages 不是瞬间生效，通常要等 **30–90 秒**，偶尔更久。不要只等待 5 秒就判失败。

```powershell
Start-Sleep -Seconds 45
$out = curl.exe -4 -sS -L --max-time 30 'https://yxm2026djdl.github.io/turing-lab/turing-lab.html' 2>$null
$s = ($out -join "`n")
"len=$($s.Length)"
"has_current_marker=$($s.Contains('CLOCK32_SCAN_NET'))"
"has_old_clock_mode=$($s.Contains("shader='clock'"))"
```

当前版本应该至少满足：

- `has_current_marker=True`（说明已到含 8051 原版 SCR 扫描器/时钟的版本）
- `has_old_clock_mode=False`（说明旧的 `SCR` clock 模式已删）

如果还是旧的：

1. 确认刚刚推的是 `gh-pages`；
2. 看 GitHub 仓库 `Actions` / Pages 构建状态；
3. 再等 30–60 秒；
4. 检查 `https://github.com/yxm2026djdl/turing-lab/commits/gh-pages` 是否已有新提交；
5. 不要立即 force push 或重写历史。

### 5.7 打版本标签（可选但推荐）

```powershell
cd D:\deepseek-harness\default-workspace\logic-lab
git tag -a v1.0.0 -m "Turing Lab open-source release"
git push origin v1.0.0
```

在 GitHub Releases 里发布即可；不要把 SSH 私钥、API key、`.env` 放进 Release 资产。

---

## 6. 开源仓库对外应包含什么

### 6.1 最小必需集

```text
README.md
LICENSE
THIRD_PARTY_NOTICES.md
index.html
turing-lab.html
verify-*.js
screens/（至少 README 引用的截图）
tools/8051/（含 oc8051、LGPL、clock32_scan.v、README）
tools/rv32imac/（含 picorv32、COPYING、A 扩展、顶层、synth、demo、README）
tools/convert-yosys-8051.js
tools/convert-yosys-rv32.js
tools/gen-8051-transistors.js
tools/8051-netlist.json
4004-transistors.json
8086-transistors.json
8051-transistors.json
```

### 6.2 不要删除/改写的许可文件

```text
LICENSE
THIRD_PARTY_NOTICES.md
tools/8051/LGPL-2.1.txt
tools/8051/oc8051/
tools/8051/README.md
tools/rv32imac/COPYING
tools/rv32imac/README.md
```

### 6.3 开源前建议补的 GitHub 元数据

- Description：`Gate-level circuit simulator`
- License：MIT
- Topics 可选：`logic-simulator`, `digital-circuits`, `risc-v`, `rv32imac`, `8051`, `yosys`, `gate-level`
- Enable GitHub Pages（如尚未启用）
- 建议添加上游来源链接：
  - PicoRV32: <https://github.com/YosysHQ/picorv32>
  - oc8051 镜像: <https://github.com/lzg666456/oc8051>

---

## 7. 新增第三方源码的标准流程

如果未来加入新开源核/工具：

1. 在 `tools/<名字>/` 放入**原始源码**。
2. 放入完整许可证原文（不要只写 SPDX 字符串）。
3. 记录来源 URL、commit、版权人、修改点。
4. 在 `THIRD_PARTY_NOTICES.md` 增加段落。
5. 在 `README.md` 的“来源/许可”部分增加说明。
6. 编写/保留 Yosys 综合脚本与转换脚本：
   - 8051 现有：`tools/8051` + `tools/convert-yosys-8051.js`
   - RV32 现有：`tools/rv32imac` + `tools/convert-yosys-rv32.js`
7. 如生成门级网表，把生成物和生成命令放入 `tools/`，并明确是否为宏。
8. 增加回归测试，至少覆盖：
   - 规模/DFF 数量
   - 基本程序/指令
   - 与第三方来源无关的预期结果
   - 许可/来源文件存在
9. 跑全套测试并更新 README 数字。
10. 如果新增了新的第三方许可，不要把根 `LICENSE` 直接覆盖掉；根许可证只覆盖本项目原创部分。

---

## 8. 其他 AI 的操作纪律

### 8.1 必须先读

```text
logic-lab\OPEN_SOURCE_HANDBOOK.md     ← 本文件
logic-lab\README.md
logic-lab\LICENSE
logic-lab\THIRD_PARTY_NOTICES.md
logic-lab\tools\8051\README.md
logic-lab\tools\rv32imac\README.md
```

### 8.2 禁止

- 不要 `git push --force` / `git reset --hard` / `git clean -fdx`，除非用户明确要求并确认范围。
- 不要删除 `tools/8051`、`tools/rv32imac`、`screens`、`LICENSE`、`THIRD_PARTY_NOTICES.md`。
- 不要把 API Key、SSH 私钥写入仓库、文档、提交信息或聊天。
- 不要在没有用户要求时重做晶体管级网表。
- 不要在 AI 电路生成中放 `ROM`。
- 不要只改 `gh-pages` 而不改 `main`；不要把 `gh-pages` 当源码分支。
- 不要只改 `main` 而不更新站点（除非只改了 README/文档）。
- 不要用旧 `turing-lab-site.zip` 覆盖当前版本。
- 不要忽略测试失败后继续发布。
- 不要修改 `LICENSE` 中的版权人/年份，除非用户明确要求。

### 8.3 建议

- 先在主工作树做修改和测试。
- 提交信息用英文动词开头，例如：
  - `Add ...`
  - `Fix ...`
  - `Publish ...`
- 发布前保留一次 `git status` 输出或记录。
- 每次网站更新后验证真实 URL，而不是只打开本地 `file://`。
- 如果修改了 `turing-lab.html` 的界面/预设，重新截图并更新 README 引用。
- 如果修改了嵌入网表，更新对应 `tools/` 来源与测试，不要只改 HTML。

### 8.4 给下一个 AI 的最短交接提示词

```text
你在维护公开仓库 yxm2026djdl/turing-lab（MIT，在线站 https://yxm2026djdl.github.io/turing-lab/）。
先读 logic-lab/OPEN_SOURCE_HANDBOOK.md 和 README.md。
铁律：不许预烧 ROM；后续芯片还原只要门级；网站必须可用；密钥不入库。
修改后跑全部 verify-*.js，更新 main，再同步 gh-pages worktree 的 turing-lab.html/index.html 并推送，最后验证线上 URL。
不要 force push，不要删除第三方许可证/源码，不要新建未确认的芯片级别实现。
```

---

## 9. 常见故障排查

### 9.1 Git push 显示 exit code 1 或 PowerShell NativeCommandError

本机出现过：`git push` 实际成功，但 PowerShell 把 stderr 显示成 NativeCommandError，甚至显示 exit code 1。先看输出是否出现：

```text
xxxxxxx..xxxxxxx  main -> main
```

再看：

```powershell
git status --short
git ls-remote origin main
```

确认远端提交存在。不要因为错误外观重复 force push。

### 9.2 线上还是旧版本

- 确认推送的是 `gh-pages`，不是只有 `main`。
- 等 30–90 秒。
- 看 GitHub 仓库的 Actions / Pages 构建状态。
- 确认 GitHub Pages 设置的分支与当前流程一致。
- 检查 `turing-lab-ghpages\turing-lab.html` 是否真的是新文件。

### 9.3 本地页面正常但线上不正常

- 可能是 Pages 缓存/构建延迟。
- 可能是只把 `README`/源码推了 `main`，没复制到 `gh-pages`。
- 可能是 `index.html` 重定向目标不对；当前应跳到 `turing-lab.html`。
- 使用真实 URL + `curl` 检查标记文本，不要只依赖浏览器缓存。

### 9.4 测试失败

先跑单项：

```powershell
cd D:\deepseek-harness\default-workspace\logic-lab
node verify-core.js
node verify-ui.js
```

常见原因：

- 布局重叠（新增节点位置冲突）：调整坐标并重新跑 `verify-layout.js`。
- DFF/节点数量变化：更新测试预期与 README，但要确认变化原因合理。
- 新预设未加入 `verify-ui.js` 的预设列表。
- 新增元件未加入 `verify-ui.js` 的“新元件”测试。
- 8051/8051 门级预设：如果新增了扫描/显示逻辑，DFF 数量会增加，测试必须明确区分“核心 DFF”和“外围门级 DFF”，不要简单删测试。
- 若浏览器测试超时，先确认本机 Edge/Chrome 路径、是否被残留进程占用。

### 9.5 SSH 推送失败

```powershell
ssh -T git@github.com -i "C:/Users/fhj/.ssh/id_ed25519_turinglab"
```

检查 key、权限、网络、代理。不要把私钥上传到仓库。此前有 hosts 临时候选 IP 的处理记录；那是本机网络应急，不要把它写死成仓库配置或公开教程的唯一方案。

---

## 10. 发布前最终验收清单

- [ ] `git status --short` 只包含预期改动
- [ ] 没有 `.env` / `sk-*.txt` / `*.key` / `*.pem` / SSH 私钥
- [ ] `LICENSE` 存在且为 MIT
- [ ] `THIRD_PARTY_NOTICES.md` 存在
- [ ] `tools/8051/LGPL-2.1.txt` 存在
- [ ] `tools/rv32imac/COPYING` 存在
- [ ] `tools/8051/oc8051/` 源码存在
- [ ] `tools/rv32imac/` 源码/脚本/许可存在
- [ ] README 中的测试数、元件数、截图路径与当前一致
- [ ] 没有预烧 ROM
- [ ] 没有未经要求新增晶体管级实现
- [ ] 全套测试通过
- [ ] `main` 已提交并推送
- [ ] `gh-pages` 的 `turing-lab.html`/`index.html` 已同步并推送
- [ ] 线上 URL 验证到当前标记
- [ ] 没有 force push、没有删除第三方许可

---

## 11. 本手册对应的当前文件路径（便于复制）

```text
主目录：D:\deepseek-harness\default-workspace\logic-lab
站点 worktree：D:\deepseek-harness\default-workspace\turing-lab-ghpages
SSH key：C:/Users/fhj/.ssh/id_ed25519_turinglab
浏览器：C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe
主应用：D:\deepseek-harness\default-workspace\logic-lab\turing-lab.html
入口页：D:\deepseek-harness\default-workspace\logic-lab\index.html
站点应用：D:\deepseek-harness\default-workspace\turing-lab-ghpages\turing-lab.html
站点入口：D:\deepseek-harness\default-workspace\turing-lab-ghpages\index.html
项目许可证：D:\deepseek-harness\default-workspace\logic-lab\LICENSE
第三方声明：D:\deepseek-harness\default-workspace\logic-lab\THIRD_PARTY_NOTICES.md
8051 来源：D:\deepseek-harness\default-workspace\logic-lab\tools\8051\oc8051\
8051 许可：D:\deepseek-harness\default-workspace\logic-lab\tools\8051\LGPL-2.1.txt
8051 时钟扫描源：D:\deepseek-harness\default-workspace\logic-lab\tools\8051\clock32_scan.v
RV32 来源：D:\deepseek-harness\default-workspace\logic-lab\tools\rv32imac\picorv32.v
RV32 许可：D:\deepseek-harness\default-workspace\logic-lab\tools\rv32imac\COPYING
RV32 A 扩展：D:\deepseek-harness\default-workspace\logic-lab\tools\rv32imac\rv32a_pcpi.v
RV32 顶层：D:\deepseek-harness\default-workspace\logic-lab\tools\rv32imac\rv32imac_top.v
RV32 综合脚本：D:\deepseek-harness\default-workspace\logic-lab\tools\rv32imac\synth.ys
RV32 演示汇编：D:\deepseek-harness\default-workspace\logic-lab\tools\rv32imac\demo.S
8051 网表生成器：D:\deepseek-harness\default-workspace\logic-lab\tools\convert-yosys-8051.js
RV32 网表转换器：D:\deepseek-harness\default-workspace\logic-lab\tools\convert-yosys-rv32.js
8051 晶体管生成器：D:\deepseek-harness\default-workspace\logic-lab\tools\gen-8051-transistors.js
8051 晶体管网表：D:\deepseek-harness\default-workspace\logic-lab\8051-transistors.json
4004 晶体管网表：D:\deepseek-harness\default-workspace\logic-lab\4004-transistors.json
8086 晶体管网表：D:\deepseek-harness\default-workspace\logic-lab\8086-transistors.json
截图目录：D:\deepseek-harness\default-workspace\logic-lab\screens\
```

---

## 12. 开源状态核对（截至本手册编写时）

- 仓库是 **public**。
- 根许可：**MIT**。
- 第三方：**PicoRV32 / ISC**、**oc8051 / LGPL-2.1**。
- 线上站：<https://yxm2026djdl.github.io/turing-lab/>。
- `main` 和 `gh-pages` 都由同一个 `origin` 管理。
- 站点发布使用独立 worktree：`turing-lab-ghpages`。
- 当前应用包含的 8051 时钟显示是**原版 `SCR` 的逐像素扫描**，不是 `CLK32` 新元件，也不是 `SCR` 的 clock 模式。
- 当前测试基线：`341 / 172 / 24510`（core / ui / layout），另有 RV32IMAC、TL16、晶体管验证脚本。

任何后续 AI 在动手前，先重新检查 `git worktree list`、`git remote -v`、`git log` 和 GitHub Pages 设置；不要只依赖本快照里的提交号。
