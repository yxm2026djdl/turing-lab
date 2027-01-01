# Third-party notices

## oc8051

This repository contains generated gate-level and transistor-level netlists derived from the OpenCores 8051 core (`oc8051`), as mirrored at `https://github.com/lzg666456/oc8051` (snapshot `d7f17a1`).

The oc8051 RTL files are licensed under the GNU Lesser General Public License, version 2.1 (LGPL-2.1). A copy is included at `tools/8051/LGPL-2.1.txt`; the original RTL is in `tools/8051/oc8051/`.

The RTL has one functional patch: `oc8051_uart.v` declares `intr` as `output` instead of `input`. The generated netlists omit the program ROM and external data memory and keep internal RAM as a memory macro, as documented in `tools/8051/README.md`.

## PicoRV32

The `rv32imac` preset embeds a gate-level netlist derived from PicoRV32 (RV32IMC), copyright Claire Xenia Wolf, licensed under the ISC License. The source is in `tools/rv32imac/picorv32.v` and the license text is in `tools/rv32imac/COPYING`. The RV32A extension (`tools/rv32imac/rv32a_pcpi.v`) is original code added by this project and handles LR/SC and the AMO instructions through PicoRV32's PCPI interface.

## Yosys

The `tools/8051/README.md` documents the Yosys flow used to synthesize the gate netlist. Yosys is not bundled in this repository.

## PocketForge subproject

The `pocketforge/` subproject contains its own third-party components and notices, including Blockly (Apache-2.0), ECJ (EPL-2.0), R8/D8 (BSD-3-Clause), Android SDK `android.jar`, OpenJDK `lambda-stubs.jar` (GPL-2.0 with Classpath Exception), and test dependencies. See `pocketforge/THIRD_PARTY_NOTICES.md` and `pocketforge/licenses/`. Those components are not covered by the root MIT license; the PocketForge subproject has its own `pocketforge/LICENSE`.
