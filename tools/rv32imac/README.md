# RV32IMAC 门级核来源

- `picorv32.v`：PicoRV32（RV32IMC），ISC License，Copyright (C) 2015-2021 Claire Xenia Wolf；见 `COPYING`。
  上游：https://github.com/YosysHQ/picorv32 ，本次使用提交 `ef203c2`。
- `rv32a_pcpi.v`：本项目的 RV32A 扩展，作为 PicoRV32 PCPI 协处理器实现
  LR.W / SC.W / AMOADD / AMOSWAP / AMOXOR / AMOAND / AMOOR /
  AMOMIN / AMOMAX / AMOMINU / AMOMAXU。
- `rv32imac_top.v`：把 PicoRV32 与 RV32A PCPI 单元接到统一的 4096×32 RAM 接口。
  PicoRV32 配置为 `ENABLE_MUL=1`、`ENABLE_DIV=1`、`COMPRESSED_ISA=1`、`ENABLE_PCPI=1`、
  `ENABLE_REGS_16_31=1`、`LATCHED_MEM_RDATA=0`。
- `demo.S`：演示程序（M + A + C + LR/SC），结果 0x54 + 0x1234 = 0x1288 写入 0x2000。

综合（Yosys 0.72+，在仓库根目录运行）：

```bash
mkdir -p build
yosys -p "read_verilog tools/rv32imac/picorv32.v; read_verilog tools/rv32imac/rv32a_pcpi.v; read_verilog tools/rv32imac/rv32imac_top.v; hierarchy -check -top rv32imac_top; proc; opt; memory; opt; fsm; opt; techmap; opt; async2sync; opt; dfflegalize -cell \$_DFF_P_ x; abc -g AND,OR,XOR,MUX; opt_clean; flatten; opt_clean; write_json build/rv32imac-gates.json; stat"
```

当前综合结果：19,204 个门/触发器（2,299 个 DFF）。4096×32 的程序/数据 RAM 是应用里的
`RV32MEM` 存储宏，不展开成门。A 扩展单元在门级网表中，通过 PCPI 响应 PicoRV32 的非法指令。
