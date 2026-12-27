# Third-party notices

## oc8051

This repository contains generated gate-level and transistor-level netlists derived from the OpenCores 8051 core (`oc8051`), as mirrored at `https://github.com/lzg666456/oc8051` (snapshot `d7f17a1`).

The oc8051 RTL files are licensed under the GNU Lesser General Public License, version 2.1 (LGPL-2.1). A copy is included at `tools/8051/LGPL-2.1.txt`; the original RTL is in `tools/8051/oc8051/`.

The RTL has one functional patch: `oc8051_uart.v` declares `intr` as `output` instead of `input`. The generated netlists omit the program ROM and external data memory and keep internal RAM as a memory macro, as documented in `tools/8051/README.md`.

## Yosys

The `tools/8051/README.md` documents the Yosys flow used to synthesize the gate netlist. Yosys is not bundled in this repository.
