# Intel 8051 门级 / 晶体管级生成物

本目录包含从开源 **oc8051** RTL 综合、转换到 Turing Lab 的生成物和来源说明。

## 来源

- 项目：`https://github.com/lzg666456/oc8051`（OpenCores 8051 核心的整理版）
- 快照：commit `d7f17a1`
- 许可：RTL 文件头为 **GNU LGPL 2.1**，副本见 `LGPL-2.1.txt`
- 仅做了一处功能性修补：`oc8051/oc8051_uart.v` 中 `intr` 原声明为 `input` 却被内部 `assign` 驱动（综合后成为悬空线），改为 `output`。

## 综合流程

使用 Yosys 0.72（本地验证用 `yowasp-yosys`）：

```
read_verilog -I oc8051 oc8051/*.v
hierarchy -check -top oc8051_top
proc; opt; memory; opt; fsm; opt; techmap; opt
async2sync; opt
dfflegalize -cell $_DFF_P_ x
abc -g AND,OR,XOR,MUX; opt_clean
flatten; opt_clean
write_json oc8051-gates.json
```

- `oc8051_rom.v` 不参与综合：8051 的程序空间由外部 WBI 程序 RAM 提供，避免预烧 ROM。
- `oc8051_ram_64x32_dual_bist.v` 未实例化，不参与综合。
- 为确保是 8051 而不是 8052，`oc8051_defines.v` 中关闭了 `OC8051_TC2`（Timer2）。
- 内部 256×8 RAM 用 `generic_dpram_stub.v` 作为黑盒；综合后成为 `DPRAM` 宏单元。
- `oc8051_alu_test.v` 是测试文件，不参与综合。

## 生成物

- `../8051-netlist.json`：压缩后的门级网表（8,880 个门/DFF + 1 个 `DPRAM` 宏；为 8051 关闭 Timer2）。
- `gen-8051-transistors.js`：把门级网表展开成 CMOS 晶体管级网表。
- `../../8051-transistors.json`：58,634 个 MOSFET 的静态网表（RAM/ROM 宏不展开）。
- `convert-yosys-8051.js`：把 Yosys JSON 转成紧凑网表。

程序 RAM、内部 RAM、外部数据 RAM 与程序/数据存储器接口均作为宏单元；这与本仓库 4004/8086 晶体管网表不展开 ROM/RAM 的约定一致。

## 32×32 时钟扫描/着色（原版 SCR）

- clock32_scan.v：10 位逐像素扫描计数器 + 菱形时钟表盘/方向指针的组合逻辑；输出 X+/Y+/D/S 接到原版 SCR。
- 扫描 1024 个像素为一帧；8051 的 P1[7:5] 提供 3 位时间。
- Yosys 综合后 137 个门/触发器，其中 14 个 DFF；不新增屏幕元件。

