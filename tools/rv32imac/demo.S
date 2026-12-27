.section .text
.globl _start
_start:
  li x1, 0x2000
  li x2, 6
  li x3, 7
  mul x4, x2, x3
  sw x4, 0(x1)
  amoadd.w x5, x4, (x1)
  lw x6, 0(x1)
  addi x7, x1, 4
  lr.w x8, (x7)
  li x9, 0x1234
  sc.w x10, x9, (x7)
  lw x11, 0(x7)
  add x6, x6, x11
  sw x6, 0(x1)
loop:
  jal x0, loop
