module rv32imac_top(
    input  wire        clk,
    input  wire        resetn,
    output wire        mem_valid,
    output wire        mem_instr,
    output wire [11:0] mem_waddr,
    output wire [31:0] mem_wdata,
    output wire [3:0]  mem_wstrb,
    input  wire        mem_ready,
    input  wire [31:0] mem_rdata,
    output wire        trap
);
    wire [31:0] core_addr, a_addr;
    wire [31:0] core_wdata, a_wdata;
    wire [3:0]  core_wstrb, a_wstrb;
    wire        core_valid, core_instr, core_ready;
    wire        a_valid, a_write, a_ready;
    wire [31:0] a_rdata;
    wire        a_use = a_valid;

    wire        pcpi_valid;
    wire [31:0] pcpi_insn, pcpi_rs1, pcpi_rs2;
    wire        pcpi_wr, pcpi_wait, pcpi_ready;
    wire [31:0] pcpi_rd;

    picorv32 #(
        .ENABLE_COUNTERS(1), .ENABLE_COUNTERS64(1),
        .ENABLE_REGS_16_31(1), .ENABLE_REGS_DUALPORT(1),
        .LATCHED_MEM_RDATA(0), .TWO_STAGE_SHIFT(1),
        .BARREL_SHIFTER(1), .TWO_CYCLE_COMPARE(0), .TWO_CYCLE_ALU(0),
        .COMPRESSED_ISA(1), .CATCH_MISALIGN(1), .CATCH_ILLINSN(1),
        .ENABLE_PCPI(1), .ENABLE_MUL(1), .ENABLE_FAST_MUL(0), .ENABLE_DIV(1),
        .ENABLE_IRQ(0), .ENABLE_IRQ_QREGS(0), .ENABLE_IRQ_TIMER(0),
        .ENABLE_TRACE(0), .REGS_INIT_ZERO(0),
        .PROGADDR_RESET(32'h00000000), .STACKADDR(32'h00003FFC)
    ) core (
        .clk(clk), .resetn(resetn), .trap(trap),
        .mem_valid(core_valid), .mem_instr(core_instr), .mem_ready(core_ready),
        .mem_addr(core_addr), .mem_wdata(core_wdata), .mem_wstrb(core_wstrb),
        .mem_rdata(mem_rdata),
        .pcpi_valid(pcpi_valid), .pcpi_insn(pcpi_insn),
        .pcpi_rs1(pcpi_rs1), .pcpi_rs2(pcpi_rs2),
        .pcpi_wr(pcpi_wr), .pcpi_rd(pcpi_rd),
        .pcpi_wait(pcpi_wait), .pcpi_ready(pcpi_ready),
        .irq(32'b0)
    );

    rv32a_pcpi amo (
        .clk(clk), .resetn(resetn),
        .pcpi_valid(pcpi_valid), .pcpi_insn(pcpi_insn),
        .pcpi_rs1(pcpi_rs1), .pcpi_rs2(pcpi_rs2),
        .pcpi_wr(pcpi_wr), .pcpi_rd(pcpi_rd),
        .pcpi_wait(pcpi_wait), .pcpi_ready(pcpi_ready),
        .mem_valid(a_valid), .mem_write(a_write), .mem_addr(a_addr),
        .mem_wdata(a_wdata), .mem_wstrb(a_wstrb),
        .mem_ready(a_ready), .mem_rdata(mem_rdata),
        .core_store(core_valid && |core_wstrb)
    );

    assign mem_valid = core_valid ? core_valid : a_valid;
    assign mem_instr = core_valid ? core_instr : 1'b0;
    assign mem_waddr = core_valid ? core_addr[13:2] : a_addr[13:2];
    assign mem_wdata = core_valid ? core_wdata : a_wdata;
    assign mem_wstrb = core_valid ? core_wstrb : a_wstrb;
    assign core_ready = core_valid && mem_ready;
    assign a_ready = a_valid && !core_valid && mem_ready;
endmodule


