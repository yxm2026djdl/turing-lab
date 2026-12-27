module clock32_scan(
    input  clk,
    input  [2:0] t,
    output xp,
    output yp,
    output d,
    output s
);
    reg [9:0] scan;
    reg [2:0] t_frame;
    reg wrap;
    always @(posedge clk) begin
        scan <= scan + 10'd1;
        wrap <= (x == 5'd31);
        if(scan == 10'd1023) t_frame <= t;
    end
    wire [4:0] x = scan[4:0];
    wire [4:0] y = scan[9:5];
    assign xp = clk;
    assign yp = wrap;
    clock_pixel px(.x(x), .y(y), .t(t_frame), .d(d));
    assign s = ~d;
endmodule

module clock_pixel(
    input  [4:0] x,
    input  [4:0] y,
    input  [2:0] t,
    output reg d
);
    // doubled coordinates around pixel-centre (15.5,15.5): -31..31
    wire signed [5:0] dx = ($signed({1'b0,x}) << 1) - 6'sd31;
    wire signed [5:0] dy = ($signed({1'b0,y}) << 1) - 6'sd31;
    wire [5:0] adx = dx[5] ? -dx : dx;
    wire [5:0] ady = dy[5] ? -dy : dy;
    wire [6:0] sum = {1'b0,adx} + {1'b0,ady};
    wire ring = (sum == 7'd28);
    wire [5:0] dsum = dx + dy;
    wire [5:0] ddif = dx - dy;
    wire [5:0] ads = dsum[5] ? -dsum : dsum;
    wire [5:0] add = ddif[5] ? -ddif : ddif;
    reg hand;
    always @* begin
        hand = 1'b0;
        case (t)
            3'd0: hand = (adx <= 6'd1) && (dy < 0) && (ady <= 6'd20);                 // N
            3'd1: hand = (dx > 0) && (dy < 0) && (ads <= 6'd1) && (sum <= 7'd20);    // NE
            3'd2: hand = (ady <= 6'd1) && (dx > 0) && (adx <= 6'd20);                // E
            3'd3: hand = (dx > 0) && (dy > 0) && (add <= 6'd1) && (sum <= 7'd20);     // SE
            3'd4: hand = (adx <= 6'd1) && (dy > 0) && (ady <= 6'd20);                 // S
            3'd5: hand = (dx < 0) && (dy > 0) && (ads <= 6'd1) && (sum <= 7'd20);     // SW
            3'd6: hand = (ady <= 6'd1) && (dx < 0) && (adx <= 6'd20);                 // W
            3'd7: hand = (dx < 0) && (dy < 0) && (add <= 6'd1) && (sum <= 7'd20);     // NW
        endcase
    end
    wire center = (adx <= 6'd1) && (ady <= 6'd1);
    always @* d = ring | hand | center;
endmodule



