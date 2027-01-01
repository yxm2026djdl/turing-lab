# Turing Lab 模拟器技术交接手册

> 面向：接手开发 `turing-lab.html` 的其他 AI / 维护者  
> 这份是**模拟器本身的技术交接**：架构、数据结构、仿真内核、门级网表、预设、测试、扩展方式。  
> 开源发布/许可证/GitHub Pages 流程见另一份 `OPEN_SOURCE_HANDBOOK.md`。  
> 当前文件：`D:\deepseek-harness\default-workspace\logic-lab\SIMULATOR_HANDOFF.md`

---

## 0. 先看结论

- 交付物：`logic-lab\turing-lab.html`，单文件、离线、无外部依赖。
- 应用没有打包步骤；改源码后直接测试、提交、复制到站点 worktree。
- 架构分两段：
  1. **CORE**：全局函数/数据，负责元件定义、电路模型、事件仿真、预设、门级网表；
  2. **UI IIFE**：DOM、Canvas、鼠标/键盘、检查器、菜单、存档、AI 对话、动画循环。
- 仿真内核是**事件驱动 + 同步采样相位**，不是按帧逐门扫描。
- 当前预设 36 个；测试基线 `341 / 172 / 24510`（core / ui / layout）。
- 项目铁律：**不许预烧 ROM**；后续芯片还原**只要门级**；网站必须保持可用。
- 当前 8051 的 32×32 时钟屏用**原版 `SCR` 7 个像素引脚**逐像素绘制，**没有 `CLK32` 元件，也没有 `SCR` 的 clock 模式**。
- 当前 RV32IMAC 核是 **PicoRV32 RV32IMC + 自研门级 RV32A PCPI**，不是五级流水新核。
- 不要在没有用户明确要求时重建晶体管级网表。

---

## 1. 文件与目录

```text
logic-lab\
├─ turing-lab.html                应用本体（单文件）
├─ README.md                      功能、预设、验证、部署说明
├─ LICENSE                        MIT（项目原创部分）
├─ THIRD_PARTY_NOTICES.md         第三方来源/许可
├─ OPEN_SOURCE_HANDBOOK.md        开源发布/许可/GitHub Pages 交接
├─ SIMULATOR_HANDOFF.md           本文件
├─ index.html                     站点跳转入口
├─ verify-core.js                 内核断言
├─ verify-ui.js                   无头浏览器交互断言
├─ verify-layout.js               预设布局检查
├─ verify-rv32imac.js             RV32IMAC 回归
├─ verify-tl16.js                 TL16 回归
├─ verify-transistors.js          4004/8086 晶体管验证
├─ verify-8051-transistors.js     8051 晶体管验证
├─ 4004-transistors.json
├─ 8086-transistors.json
├─ 8051-transistors.json
├─ screens\                       截图
└─ tools\                         网表来源/生成器/许可/综合脚本
```

站点 worktree：

```text
D:\deepseek-harness\default-workspace\turing-lab-ghpages
├─ index.html
└─ turing-lab.html
```

---

## 2. `turing-lab.html` 的内部结构

### 2.1 文件形态

文件是一个巨大的 HTML + 内联 `<script>`：

- 顶部是 CSS（深色主题、布局、弹窗、Canvas）。
- 中部是 HTML 结构（顶栏、侧栏、画布、检查器、ROM 编辑器、AI 面板等）。
- 底部是 `<script>`，包含全部逻辑。
- 文件内有显式标记：

```text
/* ============================= CORE START ============================= */
...
/* ============================== CORE END ============================== */
```

CORE 结束后是 UI IIFE：

```js
(function(){
  ...
})();
```

### 2.2 CORE 里的全局核心

主要全局对象/函数：

```text
DEFS        元件类型定义（ins/outs/尺寸/名称/标签）
CIRC        当前电路（nodes、wires、byId、inWire、outWire）
SIM         仿真状态（ticks、queue、queued、pending、osc、evals）
CHIPS       芯片库（封装后的电路定义）
PRESETS     预设列表（id/name/build/autorun/hz/view/note）
B           预设构建器（节点/导线自增 id）
```

常用函数：

```text
B.n()               建节点
B.w()               建导线
presetXxx()         各预设构建函数
nodeModel()         节点 → 可存档 JSON
applyModel()        JSON → 电路
schedule()          把节点放入事件队列
setOut()            设置节点输出并调度下游
readIn()            读取输入电平
evaluate()          计算一个节点
settle()            事件驱动收敛 + 同步采样相位
clockPulse()        一次全局时钟高→低
pulseClock(n)       只敲一个时钟节点
resetSim()          复位仿真/电路状态
```

### 2.3 UI IIFE

主要状态：

```text
ui           运行/选中/hover/拖拽/框选/面板状态
cam          画布相机（x/y/k）
W/H          画布逻辑尺寸
```

主要功能：

- Canvas 平移、缩放、框选、连线、拖动元件；
- 元件库、芯片库；
- 右键菜单和 ROM 编辑器；
- 检查器（真值表、引脚电平、CPU 状态）；
- 示波器、Rule 110 磁带时空图；
- 导出/导入 `.dlym`、PNG 导出；
- AI 生成电路；
- `loop()` 动画循环。
  
UI 里有个关键约束：**Core 的 `CIRC`/`SIM` 与 UI 的 `ui`/`cam` 是同一个 script 作用域，不要假设它们能被独立打包成库。**

---

## 3. 仿真内核

### 3.1 事件驱动

`evaluate(id)` 根据 `node.type` 分支：

- 组合门：读输入、`setOut()`，输出变化后继续调度下游；
- DFF/TFF/寄存器：时钟上升沿把采样加入 `SIM.pending`；
- 存储器/CPU/屏幕：各自宏模型；
- `setOut()` 将变化沿 `CIRC.outWire` 传播。

`settle()` 分阶段：

1. **组合收敛**：运行事件队列，直到没有电平变化；
2. **采样相位**：所有登记了 pending 的 DFF/时序节点，先统一 snapshot 各自的 D，再统一更新 Q；
3. **输出触发**：Q 变化重新驱动下游，回到阶段 1；
4. 如果排队事件超过 `MAX = 30000`，设置 `SIM.osc = true` 并清空待采样。

这意味着：

- 同一时钟沿上的所有触发器看到同一个旧状态。
- 反馈回路/环形振荡器能停在“振荡”状态。
- 不要用 `while` 手动等稳态；用 `settle()`。

### 3.2 时钟

- 所有 `CLK` 节点默认由同一个全局时钟体系驱动。
- `clockPulse()`：拉高 → settle → 拉低 → settle，`SIM.ticks++`。
- `pulseClock(n)`：只敲某一个 CLK 节点，供“每个时钟独立频率”使用。
- UI 的 `loop()` 按 `hz` 和 `SET.hzCap` 推进时钟；`>180 Hz` 使用虚拟帧率（`VFPS=60`，每帧推进 `hz/60` 拍）。
- 不要直接在预设构建器里调用 `settle()`；构建器只生产模型，加载/重置时再 settle。

### 3.3 复位

`resetSim(keepScreen)`：

- 清空 `outs`，复位 DFF 初值、RAM/宏模型状态；
- `SCR` 光标/像素默认清零（`keepScreen=true` 时可保留）；
- 保留 RAM/ROM/程序存储（除非特定宏自己清空）；
- 最后 `fullReschedule()`、`settle()`；
- 再对 `SCR` 的首次收敛做 `fresh` 快照，避免把初始电平误判为上升沿。

**新增时序宏时，一定要同时改：**

- `evaluate()`；
- `settle()` 的 pending 处理；
- `resetSim()`；
- `nodeModel()` / `applyModel()`；
- 必要时 `CORE_RESET` / `CORE_HOOK`。

---

## 4. 元件类型与语义

### 4.1 基本逻辑

- `AND / OR / NOT / XOR / XNOR`，以及 `NAND / NOR`（若当前版本存在）。
- `BUF`，`MUX2 / DEMUX / DEC24`。
- `FADD / CMP4`。
- `IN / CLK / KEY / VCC / GND`。
- `LED`。

### 4.2 时序

- `DFF`：CLK 上升沿采样 D；
- `TFF`：CLK 上升沿 T=1 翻转；
- `JKFF`：CLK 上升沿按 00/01/10/11 保持/复位/置位/翻转；
- `LATCH`：EN=1 透明、EN=0 保持；
- `REG4 / CNT4`；
- `RAM`：字节寻址，WE + CLK。

### 4.3 存储/显示宏

```text
ROM       旧版 16×8 小 ROM（项目铁律：AI 不得使用；新预设不要依赖预烧 ROM）
RAM       16 字节 RAM
SCR       原版 7 引脚光标屏幕：X+/X-/Y+/Y-/D/S/CLK
SEG       数码管
```

`SCR` 语义：

- `X+` 上升：光标 x+1，模 cols；
- `X-` 上升：x-1；
- `Y+` 上升：y+1，模 rows；
- `Y-` 上升：y-1；
- `D` 上升或当前为高时的移动边沿：点亮当前像素；
- `S` 上升或当前为高时的移动边沿：熄灭当前像素；
- `CLK` 上升：清屏并把光标归零。

> 当前项目**没有** `SCR` 的 clock 模式，也没有 `CLK32` 元件。8051 时钟屏是外置门级扫描器驱动 `SCR` 的 X+/Y+/D/S 实现。不要把它改回模式/新元件。

### 4.4 CPU/芯片宏

```text
I4004        4004 完整组件级核
I8051        8051 完整组件级核
I8086        8086 教学子集
8004-transistors.json / 8086-transistors.json / 8051-transistors.json 等静态网表
```

注意区分：

- `I8051` 是 JS 宏单元，不是逐门级；
- 8051 门级预设使用 Yosys 综合的 `G8051_NET`；
- 8051 门级核的时钟扫描/着色 `CLOCK32_SCAN_NET` 是门级电路；
- CPU 核、寄存器堆、外围逻辑的“门级”和存储器宏是不同层级。

---

## 5. 8051 当前实现（重要，不要回退）

### 5.1 完整核预设 `i8051full`

- 组件级 `I8051`；
- 原 8 个 P1 LED、TX 灯；
- 原版 `SCR`，32×32；
- 外置门级扫描/着色电路 `CLOCK32_SCAN_NET`；
- 8051 `P1[7:5]` 给 3 位时间；
- 扫描器输出 `X+ / Y+ / D / S` 到原版 `SCR`；
- 一帧 1024 拍（32×32），40 Hz 约 25.6 秒一帧；
- 画面是菱形表盘 + 方向指针，不是 `renderClock32` JS 宏，也不是 `SCR` clock 模式。

### 5.2 门级核预设 `i8051gate`

- `G8051_NET`：oc8051 Yosys 综合；
- 629 个 DFF；
- 加 `CLOCK32_SCAN_NET` 后共 **643 DFF**；
- 加扫描器后门级预设共 **9,034 个节点 / 18,074 个连接**；
- 12 Hz 约 85 秒一帧；
- 保留 P1 LED 和 TX 灯。

### 5.3 8051 时钟扫描源

```text
tools\8051\clock32_scan.v
```

- 10 位扫描计数器；
- `X+` 每拍步进；
- 用注册的 `wrap` 生成 `Y+`，避免 Y 双步；
- 像素 shader 是组合逻辑；
- 时间 `t[2:0]` 在帧边界锁存到 `t_frame`；
- Yosys 结果：137 个门/触发器，14 个 DFF。

测试要求：

- 完整扫描 1024 拍后，组件级/门级 `SCR` 中都有 78 个点亮像素；
- 门级 DFF 测试期望 643，不要简单删掉扫描器 DFF。

### 5.4 历史教训

- 不要把外部时钟驱动改成 `CLK32` 新元件；
- 不要把原版 `SCR` 加上 `shader='clock'`；
- 不要让扫描器和屏幕的 Y 脉冲双步（会得到隔行/拼错的画面）；
- 不要因为 UI 测试通过就断言画面一定正确，要额外验证 1024 像素/78 个点亮像素。

---

## 6. RV32IMAC 当前实现

### 6.1 组成

- `tools\rv32imac\picorv32.v`：PicoRV32，RV32IMC；
- `tools\rv32imac\rv32a_pcpi.v`：本项目 RV32A PCPI（LR/SC + 全部 AMO）；
- `tools\rv32imac\rv32imac_top.v`：PicoRV32 + A + 统一内存接口；
- `tools\rv32imac\synth.ys`：Yosys 综合；
- `tools\rv32imac\demo.S`：M/A/C/LR-SC 演示；
- `tools\rv32imac\COPYING`：ISC；
- `tools\convert-yosys-rv32.js`：网表转换；
- 嵌入应用：`RV32IMAC_NET`；
- 存储宏：`RV32MEM`，4096×32。

### 6.2 规模与语义

- 19,204 个门/触发器（含 `$scopeinfo` 不计入紧凑网表）；
- 2,299 个 DFF；
- 默认把整个核封装为 `CHIP`，右键展开看内部；
- `LATCHED_MEM_RDATA=0` 是必要的：A 单元复用存储总线时，如果置 1 会把 A 的数据误当核心取指数据；
- A 单元靠 PCPI 接管 PicoRV32 的非法指令；
- 不是 Zicsr/特权 CSR 完整实现；不是五级流水。

### 6.3 测试

```text
verify-rv32imac.js
```

- 演示 0x1288；
- DIV/REM；
- SC 无预约失败返回 1；
- LR/SC 成功写入；
- 压缩指令；
- 19,204 门 / 2,299 DFF。

---

## 7. 原创 TL16 与 4004/8086

### 7.1 TL16

- 完全原创 16 位 ISA；
- 16 个 16 位寄存器、16 位 ALU、512×16 RAM16、GPIO、CALL/RET 链接寄存器；
- 画布 1,927 元件、4,955 连线；
- 345 DFF / 1,119 MUX2 / 其他门；
- 晶体管估算 64,818（逻辑 15,666 + 6T RAM 49,152）；
- 无 ROM；程序在 RAM16。

### 7.2 4004/8086 教学核

- 4004 完整核是组件级；
- 4004 教学子集是门级小核；
- 8086 v2 是 16 位多字节编码；
- 8086 晶体管/教学子集有静态 MOSFET JSON；
- 不要将这些静态 JSON 和浏览器画布上的门级规模混为一谈。

---

## 8. 新增预设的标准步骤

1. 写 `presetXxx()`，只用 `B` 构建节点/导线；不要在该函数里 `settle()`。
2. 选好坐标，保证矩形不重叠。
   - 现有 `verify-layout.js` 用矩形两两检查，超过 4×4 重叠就失败。
   - 大网表一般按网格排布；每行/列留够尺寸。
3. 在 `PRESETS` 增加项：

```js
{ id:'xxx', name:'...', build:presetXxx, autorun:true, hz:40, view:{k:..., x:...}, note:'...' }
```

4. 加 i18n 名称行（8 个语言）；没有 i18n 会显示中文。
5. 在 `verify-ui.js` 的预设列表加 id。
6. 在 `verify-core.js` 加行为断言；复杂预设可另建 `verify-xxx.js`。
7. 更新 `verify-layout.js` 的预期节点数（如测试写死）。
8. 更新 `README.md` 的预设表、功能说明、验证段、截图。
9. 跑全套测试。
10. 若改门级网表，更新 `tools/` 来源/转换脚本/许可证。

---

## 9. 新增元件类型的标准步骤

需要同时修改：

```text
DEFS[type]            名称/尺寸/引脚数
B.n()                 实际创建
evaluate()            语义
drawNode()            绘制
drawBlock()           必要时用方框
pinLabel()            输入标签
pinOutLabel()         输出标签
nodeModel()           存档字段
applyModel()          恢复字段
resetSim()            复位状态
placeholder palette   若用户可放置
AI prompt / reject    若不允许 AI 使用
verify-*.js           至少一个行为测试
```

如果是有状态元件：

- 在 `evaluate()` 里用上升沿检测；
- 需要统一采样时加入 `SIM.pending`；
- 在 `settle()` 的 pending 段和 apply 段处理；
- 在 `resetSim()` 复位状态；
- 注意不要用组合逻辑模拟 DFF。

---

## 10. 门级网表/宏的处理

### 10.1 Yosys 转换

现有转换器：

```text
tools\convert-yosys-8051.js
tools\convert-yosys-rv32.js
```

流程：Yosys JSON → 紧凑的 `{t,i,o}` 单元数组 → 嵌入 `turing-lab.html` 的常量（如 `G8051_NET`、`RV32IMAC_NET`、`CLOCK32_SCAN_NET`）。

嵌入后：

- `preset8051Gate()` 等构建函数把网表单元逐门生成节点；
- 需要显式映射同一位宽端口；
- 常量 `"0"/"1"` 要映射到 VCC/GND；
- 顶层输入/输出要映射到 `src` map；
- 检查 `mem` 宏、POR、CLK、LED 的连接。

### 10.2 存储器/大宏

- 不把 RAM 阵列展开成逐门；
- 在 `DEFS` 里声明宏类型；
- `nodeModel`/`applyModel` 保存/恢复其 `mem`/`prog`；
- 不要把它伪装成普通门；
- 在 README/备注中说明“这是宏单元”。

### 10.3 晶管网表

- 4004/8086/8051 的 JSON 是静态生成物；
- 8051 由 `tools\gen-8051-transistors.js` 从门级网表展开；
- 用户要求只做门级之后，新芯片默认不要生成 MOSFET 网表；
- 如果未来要生成，需在 `tools/` 写生成器、加验证、保留 LGPL 等许可。

---

## 11. UI 层

### 11.1 Canvas

- `paintScene()` 绘制网格、导线、节点；
- `drawNode()` 按类型分发；
- `drawScr()` 绘制原版 `SCR` 像素屏；
- 大网表用 `K` 缩放、隐藏/芯片封装保持可用；
- `SET.perf` 为性能模式：状态签名不变时不重绘。

### 11.2 交互

- `pointerdown/move/up` 处理选中、节点拖动、端口连线、框选；
- 右键菜单由节点类型决定；
- `encapsulateNodes()` 把选中电路封装成 `CHIP`；
- `expandChip()` 展开隐藏的内部节点；
- `loadPreset()` 调用 build、applyModel、resetSim、设置视角/频率；
- `openRomEditor()` / `closeRomEditor()` 编辑 8051/TL16/RV32 程序。

### 11.3 大电路

- 不要把 20k 门直接铺给用户交互；RV32 默认封装成芯片，右键展开；
- 芯片内部节点 `hidden=true`、`chipOwner` 指向芯片；
- 展开后要恢复节点并显示连线；
- 删除芯片时清理内部隐藏节点；
- 大预设的布局/初始视角要实际截图检查。

### 11.4 AI 功能

- AI system prompt 由 `aiSystemPrompt()` 动态生成；
- 明确禁止 `ROM`；
- 新元件要么加入 prompt/允许列表，要么明确禁用；
- API Key 只在浏览器 sessionStorage；
- 不要提交 key 或在导出文件中写入 key。

---

## 12. 测试体系

当前命令（在 `logic-lab`）：

```powershell
node verify-core.js
node verify-ui.js
node verify-layout.js
node verify-rv32imac.js
node verify-tl16.js
node verify-8051-transistors.js
node verify-transistors.js
```

当前基线（手册编写时）：

```text
verify-core.js               341 assertions
verify-ui.js                 172/172
verify-layout.js             36 presets / 24510 nodes
verify-rv32imac.js           7 assertions
verify-tl16.js               8 assertions
verify-8051-transistors.js   9 assertions
verify-transistors.js        9 assertions
```

`verify-core.js` 提取 `CORE START` 到 `CORE END` 的代码测试；`verify-ui.js` 用本机 Edge/Chrome 无头执行真实界面。  
如果你改了：

- 预设列表：同步 `verify-ui.js` 的列表；
- 8051 门级核心：DFF 数可能从 629 变为 643（含扫描器），测试要更新并说明原因；
- 新门级网表：增加独立 `verify-xxx.js`，不要只让 UI 测试“能载入”。

---

## 13. 当前已知限制和不要改错的点

- 8051 完整核是组件级，不是逐管；门级版本由 oc8051 综合。
- 8051 时钟屏逐像素扫描很慢：40 Hz 一帧 25.6 秒，12 Hz 一帧 85 秒。这是原版 SCR 逐像素扫描的真实结果，不是 bug。
- `SCR` 最大 32×32；原版 7 个引脚，没有 clock 模式。
- RV32IMAC 不是五级流水；是 PicoRV32 多周期 + PCPI A。
- RV32IMAC 不包含完整 Zicsr/特权 CSR。
- TL16 的晶体管数是估算，不是生成的 MOSFET 网表。
- 4004/8086/8051 的 MOSFET JSON 是静态产物，不等于画布上展开所有晶体管。
- AI 生成电路功能禁止 ROM。
- 不要删除第三方许可/源码；不要用旧站点 zip 覆盖当前站点。
- 不要 force push。
- 不要只改 `main` 而忘记 `gh-pages`（站点应用需要复制）。
- 不要把 `CLK32` 或 `SCR` clock 模式加回来；当前形态是原版 SCR 像素扫描。

---

## 14. 给下一个 AI 的工作方式

建议先做：

```powershell
cd D:\deepseek-harness\default-workspace\logic-lab
git status --short
git worktree list
node verify-core.js
node verify-ui.js
node verify-layout.js
```

然后：

1. 读 `README.md`、`OPEN_SOURCE_HANDBOOK.md`、本文件；
2. 明确要改的是应用、门级网表、测试、文档还是站点；
3. 先改主工作树并测试；
4. 更新 README/截图/测试数字；
5. 提交并推送 `main`；
6. 如果改了 `turing-lab.html`，同步 `turing-lab-ghpages` 的 `turing-lab.html`/`index.html` 并推 `gh-pages`；
7. 等 Pages 构建，验证真实 URL；
8. 留下变更说明和验证结果。

### 最短交接提示词

```text
你在维护图灵实验室：logic-lab/turing-lab.html，公开仓库 yxm2026djdl/turing-lab，在线站 https://yxm2026djdl.github.io/turing-lab/。
先读 logic-lab/SIMULATOR_HANDOFF.md、logic-lab/OPEN_SOURCE_HANDBOOK.md、logic-lab/README.md。
项目铁律：不许预烧 ROM；后续芯片还原只要门级；网站必须保持可用；密钥不入库。
8051 时钟屏必须继续用原版 SCR 的 X+/Y+/D/S 逐像素扫描，不要恢复 CLK32 或 SCR clock 模式。
改完跑全部 verify-*.js；更新 main；同步 gh-pages worktree；验证线上 URL。不要 force push。
```

---

## 15. 当前许可证/路径（与开源手册一致）

- MIT：`logic-lab\LICENSE`
- PicoRV32 ISC：`logic-lab\tools\rv32imac\COPYING`、`tools\rv32imac\picorv32.v`
- oc8051 LGPL-2.1：`logic-lab\tools\8051\LGPL-2.1.txt`、`tools\8051\oc8051\`
- 第三方声明：`logic-lab\THIRD_PARTY_NOTICES.md`
- 站点 worktree：`D:\deepseek-harness\default-workspace\turing-lab-ghpages`
- 主目录：`D:\deepseek-harness\default-workspace\logic-lab`
- 线上：<https://yxm2026djdl.github.io/turing-lab/>
- 仓库：<https://github.com/yxm2026djdl/turing-lab>

> 技术交接和开源发布交接是两份文档：  
> 接手**开发模拟器**看本文件；接手**开源/许可证/Pages 发布**看 `OPEN_SOURCE_HANDBOOK.md`。
