(* blackbox *)
module generic_dpram #(parameter dwidth=8, parameter awidth=8)(
  input rclk, input rrst, input rce, input oe,
  input [awidth-1:0] raddr, output [dwidth-1:0] do,
  input wclk, input wrst, input wce, input we,
  input [awidth-1:0] waddr, input [dwidth-1:0] di
);
endmodule
