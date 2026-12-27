// RV32A extension coprocessor for PicoRV32's PCPI interface.
// Handles LR.W / SC.W and all RV32A AMO instructions in one small state machine.
module rv32a_pcpi(
    input  wire        clk,
    input  wire        resetn,
    input  wire        pcpi_valid,
    input  wire [31:0] pcpi_insn,
    input  wire [31:0] pcpi_rs1,
    input  wire [31:0] pcpi_rs2,
    output reg         pcpi_wr,
    output reg  [31:0] pcpi_rd,
    output reg         pcpi_wait,
    output reg         pcpi_ready,
    output reg         mem_valid,
    output reg         mem_write,
    output wire [31:0] mem_addr,
    output reg  [31:0] mem_wdata,
    output wire [3:0]  mem_wstrb,
    input  wire        mem_ready,
    input  wire [31:0] mem_rdata,
    input  wire        core_store
);
    localparam S_IDLE = 3'd0, S_READ = 3'd1, S_WRITE = 3'd2, S_DONE = 3'd3;
    reg [2:0]  state;
    reg [4:0]  funct5_r;
    reg [31:0] rs1_r, rs2_r, old_r;
    reg        reservation_valid;
    reg [31:0] reservation_addr;

    wire [6:0] opcode = pcpi_insn[6:0];
    wire [2:0] funct3 = pcpi_insn[14:12];
    wire [4:0] funct5 = pcpi_insn[31:27];
    wire is_amo = pcpi_valid && opcode == 7'b0101111 && funct3 == 3'b010;
    wire is_lr  = is_amo && funct5 == 5'b00010;
    wire is_sc  = is_amo && funct5 == 5'b00011;
    wire known_amo = is_amo && (
        funct5 == 5'b00000 || funct5 == 5'b00001 || funct5 == 5'b00100 ||
        funct5 == 5'b01000 || funct5 == 5'b01100 || funct5 == 5'b10000 ||
        funct5 == 5'b10100 || funct5 == 5'b11000 || funct5 == 5'b11100
    );

    function [31:0] amo_calc;
        input [31:0] oldv;
        input [31:0] srcv;
        input [4:0] op;
        begin
            case (op)
                5'b00000: amo_calc = oldv + srcv;
                5'b00001: amo_calc = srcv;
                5'b00100: amo_calc = oldv ^ srcv;
                5'b01000: amo_calc = oldv | srcv;
                5'b01100: amo_calc = oldv & srcv;
                5'b10000: amo_calc = ($signed(oldv) < $signed(srcv)) ? oldv : srcv;
                5'b10100: amo_calc = ($signed(oldv) > $signed(srcv)) ? oldv : srcv;
                5'b11000: amo_calc = (oldv < srcv) ? oldv : srcv;
                5'b11100: amo_calc = (oldv > srcv) ? oldv : srcv;
                default:  amo_calc = oldv;
            endcase
        end
    endfunction
    assign mem_addr  = rs1_r;
    assign mem_wstrb = mem_write ? 4'b1111 : 4'b0000;

    always @(posedge clk) begin
        if (!resetn) begin
            state <= S_IDLE;
            funct5_r <= 5'b0; rs1_r <= 32'b0; rs2_r <= 32'b0; old_r <= 32'b0;
            reservation_valid <= 1'b0; reservation_addr <= 32'b0;
            pcpi_wr <= 1'b0; pcpi_rd <= 32'b0; pcpi_wait <= 1'b0; pcpi_ready <= 1'b0;
            mem_valid <= 1'b0; mem_write <= 1'b0; mem_wdata <= 32'b0;
        end else begin
            if (core_store) reservation_valid <= 1'b0;

            case (state)
                S_IDLE: begin
                    pcpi_wr <= 1'b0; pcpi_ready <= 1'b0; pcpi_wait <= 1'b0;
                    mem_valid <= 1'b0; mem_write <= 1'b0;
                    if (known_amo || is_lr || is_sc) begin
                        funct5_r <= funct5;
                        rs1_r <= pcpi_rs1;
                        rs2_r <= pcpi_rs2;
                        if (is_sc) begin
                            if (!reservation_valid || reservation_addr != pcpi_rs1) begin
                                // SC fails: rd = 1, no write.
                                reservation_valid <= 1'b0;
                                pcpi_rd <= 32'd1;
                                pcpi_wr <= 1'b1;
                                state <= S_DONE;
                            end else begin
                                // SC succeeds: write rs2, rd = 0.
                                reservation_valid <= 1'b0;
                                mem_wdata <= pcpi_rs2;
                                pcpi_rd <= 32'd0;
                                pcpi_wr <= 1'b1;
                                state <= S_WRITE;
                            end
                        end else begin
                            state <= S_READ;
                        end
                    end
                end

                S_READ: begin
                    mem_valid <= 1'b1; mem_write <= 1'b0;
                    pcpi_wait <= 1'b1; pcpi_ready <= 1'b0;
                    if (mem_ready) begin
                        old_r <= mem_rdata;
                        if (is_lr) begin
                            reservation_valid <= 1'b1;
                            reservation_addr <= rs1_r;
                            pcpi_rd <= mem_rdata;
                            pcpi_wr <= 1'b1;
                            state <= S_DONE;
                        end else begin
                            mem_wdata <= amo_calc(mem_rdata, rs2_r, funct5_r);
                            state <= S_WRITE;
                        end
                    end
                end

                S_WRITE: begin
                    mem_valid <= 1'b1; mem_write <= 1'b1;
                    pcpi_wait <= 1'b1; pcpi_ready <= 1'b0;
                    if (mem_ready) begin
                        reservation_valid <= 1'b0;
                        if (!is_sc) pcpi_rd <= old_r;
                        pcpi_wr <= 1'b1;
                        state <= S_DONE;
                    end
                end

                S_DONE: begin
                    mem_valid <= 1'b0; mem_write <= 1'b0; pcpi_wait <= 1'b0;
                    pcpi_ready <= 1'b1;
                    if (!pcpi_valid) begin
                        state <= S_IDLE;
                        pcpi_ready <= 1'b0;
                        pcpi_wr <= 1'b0;
                    end
                end

                default: state <= S_IDLE;
            endcase
        end
    end
endmodule

