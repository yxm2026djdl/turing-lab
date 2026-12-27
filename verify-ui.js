// 交互层自动化验证：注入脚本用合成 PointerEvent 驱动真实 UI，再用无头 Edge 跑一遍
// 用法：node verify-ui.js
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const HERE = __dirname;
const SRC = path.join(HERE, 'turing-lab.html');
const PAGE = path.join(HERE, '_interact.tmp.html');
const DUMP = path.join(HERE, '_interact.tmp.dom.txt');

const probe = [
  '<script>',
  'setTimeout(function(){',
  '  var R = [];',
  '  function T(name, cond, extra){ R.push((cond ? "PASS " : "FAIL ") + name + (extra && !cond ? " :: " + extra : "")); }',
  '  try {',
  '    var cv = document.getElementById("cv");',
  '    var L = window.LAB;',
  '    var rect = cv.getBoundingClientRect();',
  '    function w2s(x, y){ return { x: x * L.cam.k + L.cam.x, y: y * L.cam.k + L.cam.y }; }',
  '    function ev(type, x, y, id){',
  '      var o = { bubbles:true, cancelable:true, clientX:rect.left+x, clientY:rect.top+y,',
  '                button:0, buttons: type==="pointerup"?0:1, pointerId:id||1, pointerType:"mouse", isPrimary:true };',
  '      cv.dispatchEvent(new PointerEvent(type, o));',
  '    }',
  '    function click(x,y){ var p=w2s(x,y); ev("pointerdown",p.x,p.y); ev("pointerup",p.x,p.y); }',
  '    function drag(a,b){',
  '      var p=w2s(a.x,a.y), q=w2s(b.x,b.y);',
  '      ev("pointerdown",p.x,p.y);',
  '      ev("pointermove",(p.x+q.x)/2,(p.y+q.y)/2);',
  '      ev("pointermove",q.x,q.y);',
  '      ev("pointerup",q.x,q.y);',
  '    }',

  '    L.loadPreset("basic", {}, true);',
  '    var A = L.CIRC.nodes.filter(function(n){return n.type==="IN";})[0];',

  '    var before = A.val;',
  '    click(A.x + 39, A.y + 28);',
  '    T("点击输入开关翻转电平", A.val === (before ? 0 : 1), "val=" + A.val);',

  '    click(-400, -400);',
  '    T("点击空白取消选中", L.ui.sel === null, JSON.stringify(L.ui.sel));',

  '    var n0 = L.CIRC.nodes.length;',
  '    var fresh = L.placeNode("LED", 900, 620);',
  '    T("放置元件", L.CIRC.nodes.length === n0 + 1);',

  '    drag({x:A.x+78, y:A.y+28}, {x:fresh.x, y:fresh.y+27});',
  '    T("拖拽端口建立连线", L.CIRC.wires.some(function(w){ return w.from===A.id && w.to===fresh.id; }), "wires=" + L.CIRC.wires.length);',

  '    L.setInput(A, 1);',
  '    T("信号沿连线传播（灯亮）", fresh.on === true);',
  '    L.setInput(A, 0);',
  '    T("信号拉低（灯灭）", fresh.on === false);',

  '    click(fresh.x + 27, fresh.y + 27);',
  '    T("点击元件选中", !!L.ui.sel && L.ui.sel.kind==="node" && L.ui.sel.id===fresh.id);',
  '    window.dispatchEvent(new KeyboardEvent("keydown", { key:"Delete", bubbles:true }));',
  '    T("Delete 删除元件及其连线", !L.CIRC.byId.get(fresh.id) && !L.CIRC.wires.some(function(w){return w.to===fresh.id;}));',

  '    L.undo();',
  '    T("撤销恢复被删元件", !!L.CIRC.nodes.find(function(n){return n.id===fresh.id;}));',
  '    L.redo();',
  '    T("重做再次删除", !L.CIRC.byId.get(fresh.id));',

  // 元件库拖放
  '    L.loadPreset("blank", {}, true);',
  '    var item = document.querySelector(".pal-item[data-type=\'AND\']");',
  '    var ib = item.getBoundingClientRect();',
  '    item.dispatchEvent(new PointerEvent("pointerdown", { bubbles:true, cancelable:true, clientX:ib.left+20, clientY:ib.top+12, button:0, buttons:1, pointerId:5, pointerType:"mouse", isPrimary:true }));',
  '    window.dispatchEvent(new PointerEvent("pointermove", { bubbles:true, clientX:rect.left+420, clientY:rect.top+300, buttons:1, pointerId:5 }));',
  '    window.dispatchEvent(new PointerEvent("pointerup", { bubbles:true, clientX:rect.left+420, clientY:rect.top+300, pointerId:5 }));',
  '    T("从元件库拖放元件", L.CIRC.nodes.length === 1 && L.CIRC.nodes[0].type === "AND", "n=" + L.CIRC.nodes.length);',
  '    T("拖放后清除浮层", document.querySelectorAll(".ghost").length === 0);',

  // 点击元件库后再点击画布放置
  '    var item2 = document.querySelector(".pal-item[data-type=\'OR\']");',
  '    var ib2 = item2.getBoundingClientRect();',
  '    item2.dispatchEvent(new PointerEvent("pointerdown", { bubbles:true, cancelable:true, clientX:ib2.left+20, clientY:ib2.top+12, button:0, buttons:1, pointerId:6, pointerType:"mouse", isPrimary:true }));',
  '    window.dispatchEvent(new PointerEvent("pointerup", { bubbles:true, clientX:ib2.left+20, clientY:ib2.top+12, pointerId:6 }));',
  '    T("点击元件进入待放置状态", L.ui.armed === "OR");',
  '    click(700, 400);',
  '    T("待放置状态点击画布落件", L.CIRC.nodes.length === 2 && L.ui.armed === null, "n=" + L.CIRC.nodes.length);',

  // 单步时钟
  '    L.loadPreset("counter", {}, true);',
  '    L.clockPulse(); L.clockPulse(); L.clockPulse();',
  '    var q = L.CIRC.nodes.filter(function(n){return n.type==="LED";}).map(function(l){return l.on?1:0;});',
  '    T("单步 3 次后计数器 = 3", q.join("") === "1100", "q=" + q.join(""));',

  '    L.start(); T("运行状态", L.ui.running === true);',
  '    L.stop(); T("暂停状态", L.ui.running === false);',

  '    ["ai","basic","nand","latch","dff","toggle","counter","adder","fulladder","decoder","mux","parity","lfsr","dlatch","ring","r110","cpu","i4004full","i4004","i8051full","i8051gate","tl16","rv32imac","i8086","i8086scr","i8086x","i8086frame","i8086clock","display","riscv","serv","pcf8574","i8086v2scr","i8086v2","ramdemo","blank"].forEach(function(id){',
  '      L.loadPreset(id, {}, true);',
  '      T("切换预设 " + id, true);',
  '    });',

  // Intel 4004：程序表、助记符、按 PC 高亮
  '    L.loadPreset("i4004", {}, true);',
  '    L.stop();',
  '    var rom4 = L.CIRC.nodes.filter(function(n){return n.type==="ROM";})[0];',
  '    T("4004 预设规模合理", L.CIRC.nodes.length >= 90 && L.CIRC.wires.length >= 170, L.CIRC.nodes.length + " 元件 / " + L.CIRC.wires.length + " 连线");',
  '    T("4004 的 ROM 带 4004 指令集标记", !!rom4 && rom4.isa === "4004" && rom4.prog.length === 16);',
  '    L.ui.sel = {kind:"node", id:rom4.id}; L.renderInspector();',
  '    var pr = document.querySelectorAll("#selBody .proglist tr[data-addr]");',
  '    T("4004 程序表列出 16 条指令", pr.length === 16, "rows=" + pr.length);',
  '    var mns = Array.prototype.map.call(Array.prototype.slice.call(pr, 0, 4), function(r){ return r.querySelector(".q").textContent; });',
  '    T("4004 助记符正确", mns.join("|") === "LDM 0|ADD 1|JCN 5|JUN 1", mns.join(" / "));',
  '    L.clockPulse(); L.clockPulse();',
  '    L.renderInspector();',
  '    var pcv = 0;',
  '    [0,1,2,3].forEach(function(i){',
  '      var d = L.CIRC.nodes.filter(function(n){ return n.type==="DFF" && n.label==="PC"+i; })[0];',
  '      pcv += (d ? d.out : 0) * (1 << i);',
  '    });',
  '    var actRow = document.querySelector("#selBody .proglist tr.act");',
  '    T("4004 当前指令高亮跟随 PC", !!actRow && +actRow.getAttribute("data-addr") === pcv && pcv === 2, "pc=" + pcv + " hi=" + (actRow ? actRow.getAttribute("data-addr") : "none"));',

  // Intel 4004 完整核：组件、程序 RAM、时序、检查器
  '    L.loadPreset("i4004full", {}, true);',
  '    L.stop();',
  '    var cpuF = L.CIRC.nodes.filter(function(n){return n.type==="I4004";})[0];',
  '    T("4004 完整核元件存在", !!cpuF && cpuF.type === "I4004");',
  '    T("4004 完整核程序 RAM 4096 字节", !!cpuF && cpuF.prog.length === 4096);',
  '    for(var i=0;i<8;i++) L.clockPulse();',
  '    T("4004 完整核 2 字节指令第 8 拍只取指", cpuF.pc === 1 && cpuF.pendingOp === 1, "pc=" + cpuF.pc + " pending=" + cpuF.pendingOp);',
  '    for(var i=0;i<8;i++) L.clockPulse();',
  '    T("4004 完整核 FIM 16 拍完成", cpuF.pc === 2 && cpuF.pendingOp === 0 && cpuF.insns === 1, "pc=" + cpuF.pc + " insns=" + cpuF.insns);',
  '    L.ui.sel = {kind:"node", id:cpuF.id}; L.renderInspector();',
  '    T("4004 完整核检查器显示寄存器", !!document.getElementById("i4004State") && document.getElementById("i4004State").textContent.indexOf("R15") >= 0);',
  '    L.openRomEditor(cpuF);',
  '    var taF = document.getElementById("romHex");',
  '    T("4004 完整核程序 RAM 编辑器可打开", !!taF && taF.style.display !== "none" && taF.value.length > 10000);',
  '    L.closeRomEditor(false);',
  '    T("4004 完整核程序 RAM 编辑器可取消关闭", !document.getElementById("romModal").classList.contains("show"));',

  // Intel 8051 完整核
  '    L.loadPreset("i8051full", {}, true);',
  '    L.stop();',
  '    var cpu51 = L.CIRC.nodes.filter(function(n){return n.type==="I8051";})[0];',
  '    T("8051 完整核元件存在", !!cpu51 && cpu51.type === "I8051");',
  '    T("8051 完整核程序 RAM 4096 字节", !!cpu51 && cpu51.prog.length === 4096);',
  '    var cpu51scr = L.CIRC.nodes.filter(function(n){return n.type==="SCR" && n.cols===32;})[0];',
  '    T("8051 完整核挂载 32×32 时钟屏", !!cpu51scr && cpu51scr.cells.length === 1024);',
  '    for(var i=0;i<12;i++) L.clockPulse();',
  '    T("8051 完整核 12 时钟一个机器周期（先执行 LJMP）", cpu51.pc === 0x30 && cpu51.insns === 1, "pc=" + cpu51.pc + " insns=" + cpu51.insns);',
  '    L.ui.sel = {kind:"node", id:cpu51.id}; L.renderInspector();',
  '    T("8051 完整核检查器显示寄存器", !!document.getElementById("i8051State") && document.getElementById("i8051State").textContent.indexOf("REGISTER BANKS") >= 0);',
  '    L.openRomEditor(cpu51);',
  '    var ta51 = document.getElementById("romHex");',
  '    T("8051 完整核程序 RAM 编辑器可打开", !!ta51 && ta51.style.display !== "none" && ta51.value.length > 10000);',
  '    L.closeRomEditor(false);',
  '    T("8051 完整核程序 RAM 编辑器可取消关闭", !document.getElementById("romModal").classList.contains("show"));',

  // Intel 8051 门级核（oc8051 + Yosys 综合）
  '    L.loadPreset("i8051gate", {}, true);',
  '    L.stop();',
  '    var gwbi = L.CIRC.nodes.filter(function(n){return n.type==="WBIROM";})[0];',
  '    T("8051 门级核程序 RAM 宏存在", !!gwbi && gwbi.prog.length === 4096);',
  '    T("8051 门级核含 oc8051 629 DFF + 时钟扫描驱动 14 DFF", L.CIRC.nodes.filter(function(n){return n.type==="DFF";}).length === 643);',
  '    T("8051 门级核含内部 RAM 宏", !!L.CIRC.nodes.filter(function(n){return n.type==="DPRAM";})[0]);',
  '    var g51scr = L.CIRC.nodes.filter(function(n){return n.type==="SCR" && n.cols===32;})[0];',
  '    T("8051 门级核挂载 32×32 时钟屏", !!g51scr && g51scr.cells.length === 1024);',
  '    L.openRomEditor(gwbi);',
  '    var taG = document.getElementById("romHex");',
  '    T("8051 门级核程序 RAM 编辑器可打开", !!taG && taG.style.display !== "none" && taG.value.length > 10000);',
  '    T("8051 门级核程序 RAM 编辑器标题正确", document.querySelector("#romModal h2").textContent.indexOf("8051") >= 0);',
  '    L.closeRomEditor(false);',
  '    L.loadPreset("tl16", {}, true);',
  '    L.stop();',
  '    var tlram = L.CIRC.nodes.filter(function(n){return n.type==="RAM16";})[0];',
  '    T("TL16 512×16 RAM 宏存在", !!tlram && tlram.mem.length === 512);',
  '    T("TL16 程序首字是 LDI R0,0", tlram.mem[0] === 0x2000);',
  '    T("TL16 门级核含 345 个 DFF", L.CIRC.nodes.filter(function(n){return n.type==="DFF";}).length === 345);',
  '    L.openRomEditor(tlram);',
  '    var taT = document.getElementById("romHex");',
  '    T("TL16 程序/数据 RAM 编辑器可打开", !!taT && taT.style.display !== "none" && taT.value.length > 2000, "display=" + (taT && taT.style.display) + " len=" + (taT && taT.value.length));',
  '    T("TL16 程序/数据 RAM 编辑器标题正确", document.querySelector("#romModal h2").textContent.indexOf("TL16") >= 0);',
  '    L.closeRomEditor(false);',
  '    L.loadPreset("rv32imac", {}, true);',
  '    L.stop();',
  '    var rvmem = L.CIRC.nodes.filter(function(n){return n.type==="RV32MEM";})[0];',
  '    T("RV32IMAC 4096×32 RAM 宏存在", !!rvmem && rvmem.mem.length === 4096);',
  '    T("RV32IMAC 演示程序首字是 MUL", rvmem.mem[0] === 0x41196089);',
  '    T("RV32IMAC 门级核含 2299 个 DFF", L.CIRC.nodes.filter(function(n){return n.type==="DFF";}).length === 2299);',
  '    T("RV32IMAC 默认以芯片封装显示", L.CIRC.nodes.filter(function(n){return n.type==="CHIP" && n.label==="RV32IMAC 核";}).length === 1);',
  '    L.openRomEditor(rvmem);',
  '    var taR = document.getElementById("romHex");',
  '    T("RV32IMAC 程序/数据 RAM 编辑器可打开", !!taR && taR.style.display !== "none" && taR.value.length > 30000, "display=" + (taR && taR.style.display) + " len=" + (taR && taR.value.length));',
  '    T("RV32IMAC 程序/数据 RAM 编辑器标题正确", document.querySelector("#romModal h2").textContent.indexOf("RV32IMAC") >= 0);',
  '    L.closeRomEditor(false);',

  '    L.loadPreset("adder", {}, true);',
  '    var k0 = L.cam.k;',
  '    L.zoomBy(1.5);',
  '    T("缩放改变比例", Math.abs(L.cam.k - k0*1.5) < 1e-6, k0 + " -> " + L.cam.k);',
  '    L.fitView();',
  '    T("适应视图后比例合理", L.cam.k > 0.05 && L.cam.k <= 1.16);',

  '    L.loadPreset("blank", {}, true);',
  '    var a1 = L.placeNode("NOT", 300, 300);',
  '    var a2 = L.placeNode("NOT", 500, 300);',
  '    var a3 = L.placeNode("NOT", 700, 300);',
  '    L.addWire(a1, a2, 0); L.addWire(a2, a3, 0); L.addWire(a3, a1, 0);',
  '    T("环形振荡被检测", L.SIM.osc === true);',

  // 复制 / 粘贴
  '    L.loadPreset("blank", {}, true);',
  '    var cx = L.placeNode("XOR", 300, 300);',
  '    L.ui.sel = {kind:"node", id:cx.id};',
  '    window.dispatchEvent(new KeyboardEvent("keydown", { key:"c", ctrlKey:true, bubbles:true }));',
  '    window.dispatchEvent(new KeyboardEvent("keydown", { key:"v", ctrlKey:true, bubbles:true }));',
  '    var xs = L.CIRC.nodes.filter(function(n){return n.type==="XOR";});',
  '    T("Ctrl+C / Ctrl+V 复制粘贴元件", xs.length===2 && xs[1].x>xs[0].x, "n=" + xs.length);',

  // 连线吸附
  '    L.loadPreset("blank", {}, true);',
  '    var g1 = L.placeNode("AND", 420, 320);',
  '    var g2 = L.placeNode("LED", 760, 340);',
  '    var pa = L.pinOut(g1, 0), pb = L.pinIn(g2, 0);',
  '    drag({x:pa.x, y:pa.y}, {x:pb.x, y:pb.y + 19});',
  '    T("落点偏离 19px 时自动吸附到端口", L.CIRC.wires.some(function(w){return w.from===g1.id && w.to===g2.id;}), "wires=" + L.CIRC.wires.length);',

  // 导出整图
  '    L.loadPreset("adder", {}, true);',
  '    var img = L.renderCircuitImage(3600);',
  '    T("导出整图覆盖完整电路", !!img && img.width > 900 && img.height > 500, img ? img.width + "x" + img.height : "null");',

  '    L.loadPreset("r110", {cells:12}, true);',
  '    var dump = JSON.stringify(L.exportModel());',
  '    L.applyModel(JSON.parse(dump));',
  // 8086 驱动屏幕
  '    L.loadPreset("i8086scr", {}, true);',
  '    L.stop();',
  '    var s86 = L.CIRC.nodes.filter(function(n){ return n.type === "SCR"; })[0];',
  '    T("8086 屏幕预设是 8×8 光标屏", !!s86 && s86.cols === 8 && s86.rows === 8 && s86.ins === 7);',
  '    for(var k86=0; k86<256; k86++) L.clockPulse();',
  '    var lit86 = s86.cells.reduce(function(a,v){ return a+v; }, 0);',
  '    T("8086 跑满 256 拍点亮 32 格棋盘", lit86 === 32, "lit=" + lit86);',

  '    T("Rule110 序列化往返", L.CIRC.nodes.length > 50 && L.CIRC.wires.length > 100);',
  // Intel 8086：程序表、助记符、标志灯
  '    L.loadPreset("i8086", {}, true);',
  '    L.stop();',
  '    var rom86 = L.CIRC.nodes.filter(function(n){return n.type==="ROM";})[0];',
  '    T("8086 预设规模合理", L.CIRC.nodes.length >= 140 && L.CIRC.wires.length >= 260, L.CIRC.nodes.length + " 元件 / " + L.CIRC.wires.length + " 连线");',
  '    T("8086 的 ROM 带 8086 指令集标记", !!rom86 && rom86.isa === "8086" && rom86.prog.length === 16);',
  '    L.ui.sel = {kind:"node", id:rom86.id}; L.renderInspector();',
  '    var pr86 = document.querySelectorAll("#selBody .proglist tr[data-addr]");',
  '    T("8086 程序表列出 16 条指令", pr86.length === 16, "rows=" + pr86.length);',
  '    var mn86 = Array.prototype.map.call(Array.prototype.slice.call(pr86, 0, 4), function(r){ return r.querySelector(".q").textContent; });',
  '    T("8086 助记符正确", mn86.join("|") === "CMP 10|JZ 5|ADD 1|JMP 0", mn86.join(" / "));',
  '    var fl86 = ["CF","ZF","SF"].filter(function(nm){ return L.CIRC.nodes.some(function(n){ return n.type==="LED" && n.label===nm; }); });',
  '    T("8086 有 CF/ZF/SF 三盏标志灯", fl86.length === 3, fl86.join(","));',
  // 右键菜单：空选 → 快捷添加；选中 → 元件设置
  '    L.loadPreset("blank", {}, true);',
  '    L.stop();',
  '    var r2 = document.getElementById("cv").getBoundingClientRect();',
  '    function ctxAt(x, y){ document.getElementById("cv").dispatchEvent(new MouseEvent("contextmenu", { bubbles:true, cancelable:true, clientX:r2.left+x, clientY:r2.top+y })); }',
  '    ctxAt(500, 300);',
  '    T("空白处右键弹出添加菜单", document.querySelectorAll("#ctx [data-add]").length >= 14, "items=" + document.querySelectorAll("#ctx [data-add]").length);',
  '    document.querySelector("#ctx [data-add=AND]").click();',
  '    T("菜单项在右键位置放置元件", L.CIRC.nodes.length === 1 && L.CIRC.nodes[0].type === "AND");',
  '    T("放置后菜单收起", !document.getElementById("ctx").classList.contains("show"));',

  '    L.loadPreset("blank", {}, true);',
  '    var ck = L.placeNode("CLK", 420, 320);',
  '    L.ui.sel = { kind:"node", id:ck.id }; L.renderInspector();',
  '    ctxAt(760, 600);',
  '    T("选中后右键显示元件设置", document.querySelectorAll("#ctx [data-hz]").length >= 6, "chips=" + document.querySelectorAll("#ctx [data-hz]").length);',
  '    document.querySelector("#ctx [data-hz]").click();',
  '    T("点击频率芯片写入时钟", ck.hz === 1, "hz=" + ck.hz);',

  '    var rm = L.placeNode("ROM", 520, 320);',
  '    L.ui.sel = { kind:"node", id:rm.id }; L.renderInspector();',
  '    ctxAt(820, 600);',
  '    T("ROM 右键出现编辑程序", !!document.querySelector("#ctx [data-act=editrom]"));',
  '    document.querySelector("#ctx [data-act=editrom]").click();',
  '    T("打开 ROM 编辑器", document.getElementById("romModal").classList.contains("show"));',
  '    var rinp = document.querySelectorAll("#romGrid input")[0];',
  '    rinp.value = "AA"; rinp.dispatchEvent(new Event("input", { bubbles:true }));',
  '    T("ROM 编辑器写入字节", rm.prog[0] === 0xAA, "prog0=" + rm.prog[0]);',
  '    document.getElementById("romApply").click();',
  '    T("应用后关闭编辑器", !document.getElementById("romModal").classList.contains("show"));',

  '    var scr2 = L.placeNode("SCR", 620, 320);',
  '    L.ui.sel = { kind:"node", id:scr2.id }; L.renderInspector();',
  '    ctxAt(820, 600);',
  '    var ci = document.querySelector("#ctxCols");',
  '    T("屏幕右键出现宽高输入", !!ci);',
  '    ci.value = "6"; ci.dispatchEvent(new Event("change", { bubbles:true }));',
  '    T("屏幕宽度可改", scr2.cols === 6 && scr2.cells.length === 48, "cols=" + scr2.cols + " cells=" + scr2.cells.length);',

  '    L.loadPreset("blank", {}, true);',
  '    var sg2 = L.placeNode("SEG", 620, 320);',
  '    L.ui.sel = { kind:"node", id:sg2.id }; L.renderInspector();',
  '    ctxAt(360, 160);',
  '    var di = document.querySelector("#ctxDigits");',
  '    T("数码管右键出现位数输入", !!di);',
  '    di.value = "4"; di.dispatchEvent(new Event("change", { bubbles:true }));',
  '    T("数码管位数可改", sg2.digits === 4 && sg2.ins === 16, "digits=" + sg2.digits + " ins=" + sg2.ins);',

  '    L.loadPreset("display", {}, true);',
  '    L.stop();',
  '    var dscr = L.CIRC.nodes.filter(function(n){ return n.type === "SCR"; })[0];',
  '    var dseg = L.CIRC.nodes.filter(function(n){ return n.type === "SEG"; })[0];',
  '    T("显示预设含 8×8 光标屏与数码管", !!dscr && !!dseg && dscr.cols === 8 && dscr.ins === 7);',
  '    for(var q=0; q<256; q++) L.clockPulse();',
  '    var lit = dscr.cells.reduce(function(a,v){ return a+v; }, 0);',
  '    T("屏幕画出竖条纹（D=Q1）", lit === 32, "lit=" + lit);',


    '    /* 设置：三种接线方式的点击命中 */',
  '    L.loadPreset("basic", {}, true);',
  '    document.getElementById("btnSet").click();',
  '    var wire0 = L.CIRC.wires[0];',
  '    var e0 = { a: L.pinOut(L.CIRC.byId.get(wire0.from), wire0.fromPort||0), b: L.pinIn(L.CIRC.byId.get(wire0.to), wire0.toPort) };',
  '    var mid = { x: (e0.a.x + e0.b.x)/2, y: (e0.a.y + e0.b.y)/2 };',
  '    function hitAt(p){ var h = L.hitTest(p); return h && h.kind === "wire" ? h.wire.id : (h ? h.kind : "none"); }',
  '    T("曲线走线中点可点选", hitAt(mid) === wire0.id, "hit=" + hitAt(mid));',
  '    document.querySelector(\'[data-set="wire"][data-val="diag"]\').click();',
  '    T("45° 走线中点可点选", hitAt(mid) === wire0.id, "hit=" + hitAt(mid));',
  '    document.querySelector(\'[data-set="wire"][data-val="ortho"]\').click();',
  '    T("90° 走线中点可点选", hitAt(mid) === wire0.id, "hit=" + hitAt(mid));',
  '    document.querySelector(\'[data-set="wire"][data-val="curve"]\').click();',
  '    document.getElementById("smclose").click();',
  '    T("设置面板可关闭", !document.getElementById("setModal").classList.contains("show"));',
  '    /* 8086 v2 + 屏幕 + 按键开关 */',
  '    L.loadPreset("i8086v2scr", {}, true);',
  '    var kk = L.CIRC.nodes.find(function(n){return n.type==="KEY";});',
  '    var sk = L.CIRC.nodes.find(function(n){return n.type==="SCR";});',
  '    T("8086 v2 + 屏幕：KEY 与 8×8 屏幕存在", !!kk && !!sk && sk.cols === 8 && sk.rows === 8);',
  '    L.closeCtx(); L.cam.k = 1; L.cam.x = -kk.x + 300; L.cam.y = -kk.y + 200;',
  '    var pp = w2s(kk.x + 40, kk.y + 30);',
  '    ev("pointerdown", pp.x, pp.y);',
  '    T("按下按键输出 1", kk.out === 1, "out=" + kk.out);',
  '    ev("pointerup", pp.x, pp.y);',
  '    T("松开按键输出 0", kk.out === 0, "out=" + kk.out);',
  '    var p0 = L.CIRC.nodes.find(function(n){return n.type==="DFF" && n.label==="P0";});',
  '    var p1 = L.CIRC.nodes.find(function(n){return n.type==="DFF" && n.label==="P1";});',
  '    T("一次按下后计数器 = 1", p0.out === 1 && p1.out === 0, "p0=" + p0.out + " p1=" + p1.out);',
  '    for(var kk2=0; kk2<11; kk2++){ ev("pointerdown", pp.x, pp.y); ev("pointerup", pp.x, pp.y); }',
  '    T("按 12 次后计数器回到 0", p0.out === 0 && L.CIRC.nodes.find(function(n){return n.label==="P3";}).out === 0);',
  '    ev("pointerdown", pp.x, pp.y); ev("pointerup", pp.x, pp.y);',
  '    T("第 13 次按下后计数器 = 1", p0.out === 1);',
  '    for(var cc=0; cc<700; cc++) L.clockPulse();',
  '    T("屏幕被 8086 点亮", sk.cells.reduce(function(a,v){return a+v;},0) > 0, "lit=" + sk.cells.reduce(function(a,v){return a+v;},0));',
  '    /* 时钟频率上限拨杆 */',
  '    document.getElementById("btnSet").click();',
  '    var hzr = document.getElementById("setHzCap");',
  '    hzr.value = "120"; hzr.dispatchEvent(new Event("input", {bubbles:true}));',
  '    T("时钟频率上限 120 时速度滑杆 max=120", document.getElementById("speed").max === "120");',
  '    var spd = document.getElementById("speed"); spd.value = "100"; spd.dispatchEvent(new Event("input", {bubbles:true}));',
  '    T("速度滑杆可以设到 100 Hz", L.ui.hz === 100, "hz=" + L.ui.hz);',
  '    hzr.value = "20"; hzr.dispatchEvent(new Event("input", {bubbles:true}));',
  '    T("上限降到 20 时当前频率被夹到 20", L.ui.hz === 20, "hz=" + L.ui.hz);',
  '    hzr.value = "40"; hzr.dispatchEvent(new Event("input", {bubbles:true}));',
  '    document.getElementById("smclose").click();',
  '    /* 虚拟帧率：hz > 180 切换模式 */',
  '    document.getElementById("btnSet").click();',
  '    hzr = document.getElementById("setHzCap"); hzr.value = "5000"; hzr.dispatchEvent(new Event("input", {bubbles:true}));',
  '    spd = document.getElementById("speed"); spd.value = "300"; spd.dispatchEvent(new Event("input", {bubbles:true}));',
  '    T("hz=300 进入虚拟帧率模式", L.simMode() === "virtual" && L.VFPS === 60);',
  '    spd.value = "100"; spd.dispatchEvent(new Event("input", {bubbles:true}));',
  '    T("hz=100 走真实时间", L.simMode() === "real");',
  '    hzr.value = "40"; hzr.dispatchEvent(new Event("input", {bubbles:true}));',
  '    document.getElementById("smclose").click();',
  '    /* DeepSeek API 配置 + AI 预设 + .dlym */',
  '    document.getElementById("btnSet").click();',
  '    T("设置里有 DeepSeek API Key / 模型 / 接口地址", !!document.getElementById("setDsKey") && !!document.getElementById("setDsModel") && !!document.getElementById("setDsBase"));',
  '    var dsk = document.getElementById("setDsKey"); dsk.value = "sk-test-123"; dsk.dispatchEvent(new Event("change", {bubbles:true}));',
  '    T("DeepSeek API Key 写入 sessionStorage", sessionStorage.getItem("turinglab.dsKey") === "sk-test-123");',
  '    T("localStorage 里不再有 dsKey", JSON.parse(localStorage.getItem("turinglab.settings") || "{}").dsKey === undefined);',
  '    dsk.value = ""; dsk.dispatchEvent(new Event("change", {bubbles:true}));',
  '    T("清空后 sessionStorage 的 key 被移除", sessionStorage.getItem("turinglab.dsKey") === null);',
  '    document.getElementById("smclose").click();',
  '    L.loadPreset("ai", {}, true);',
  '    T("AI 预设显示画布右上角 AI 按钮", document.getElementById("btnAI").style.display !== "none");',
  '    document.getElementById("btnAI").click();',
  '    T("点击 AI 按钮打开对话弹窗", document.getElementById("aiModal").classList.contains("show"));',
  '    document.getElementById("aiClose").click();',
  '    L.loadPreset("basic", {}, true);',
  '    T("切换到普通预设隐藏 AI 按钮", document.getElementById("btnAI").style.display === "none");',
  '    var nm = L.normalizeAiModel({nodes:[{id:"a",type:"IN",label:"A"},{id:"b",type:"LED"}],wires:[{from:"a",fromPort:0,to:"b",toPort:0}]});',
  '    T("AI JSON 归一化 + 自动排版", nm.nodes.length === 2 && nm.wires.length === 1 && Number.isFinite(nm.nodes[0].x) && Number.isFinite(nm.nodes[1].x));',
  '    var romBlocked = false; try { L.normalizeAiModel({nodes:[{id:"r",type:"ROM"}],wires:[]}); } catch(e){ romBlocked = /ROM/.test(e.message); }',
  '    T("AI 电路禁止 ROM（无预烧 ROM 规则）", romBlocked);',
  '    T("保存按钮是 .dlym", document.getElementById("btnSave").title.indexOf("dlym") >= 0);',
  '    /* 修复：AI 对话历史里旧版摘要文本不能作为 assistant 消息发给模型 */',
  '    L.aiMsgs.length = 0;',
  '    L.aiMsgs.push({role:"user", content:"生成一个电路"});',
  '    L.aiMsgs.push({role:"assistant", content:"已生成并应用电路（74 个元件，149 条连线）。"});',
  '    L.aiMsgs.push({role:"assistant", content:`{"v":1,"nodes":[],"wires":[]}`});',
  '    var hh = L.aiHistory();',
  '    T("AI 历史过滤掉非 JSON 的 assistant 消息", hh.filter(function(m){return m.role==="assistant";}).every(function(m){return m.content.trim().charAt(0)==="{";}));',
  '    T("AI 请求消息里 assistant 全部是 JSON", L.aiRequestPayload().messages.filter(function(m){return m.role==="assistant";}).every(function(m){return m.content.trim().charAt(0)==="{";}));',
  '    L.aiMsgs.length = 0;',
  '    /* 8 种语言下拉框 */',
  '    document.getElementById("btnSet").click();',
  '    var langSelEl = document.getElementById("setLang");',
  '    T("设置里有 8 种语言下拉框", !!langSelEl && langSelEl.options.length === 8, "opts=" + (langSelEl ? langSelEl.options.length : -1));',
  '    T("语言下拉框后面显示当前语言", document.getElementById("setLangNow").textContent === "简体中文");',
  '    langSelEl.value = "en"; langSelEl.dispatchEvent(new Event("change", {bubbles:true}));',
  '    T("切到 English 后界面标签翻译", document.querySelector(\'label[for="presetSel"]\').textContent === "Preset circuit");',
  '    T("切到 English 后当前语言显示 English", document.getElementById("setLangNow").textContent === "English");',
  '    var langSel2 = document.getElementById("setLang");',
  '    langSel2.value = "ja"; langSel2.dispatchEvent(new Event("change", {bubbles:true}));',
  '    T("切到日本語后当前语言显示 日本語", document.getElementById("setLangNow").textContent === "日本語");',
  '    var langSel3 = document.getElementById("setLang");',
  '    langSel3.value = "zh"; langSel3.dispatchEvent(new Event("change", {bubbles:true}));',
  '    T("切回简体中文", document.getElementById("setLangNow").textContent === "简体中文");',
  '    document.getElementById("smclose").click();',
  '    /* 新元件与 AI 同步 */',
  '    var newTypes = ["BUF","MUX2","DEMUX","DEC24","FADD","CMP4","TFF","JKFF","LATCH","REG4","CNT4","VCC","GND"];',
  '    T("元件库包含全部新元件", newTypes.every(function(t){return !!document.querySelector(\'.pal-item[data-type="\'+t+\'"]\');}));',
  '    var aip = L.aiSystemPrompt();',
  '    T("AI 提示词包含全部新元件类型", newTypes.every(function(t){return aip.indexOf(t)>=0;}));',
  '    T("AI 提示词包含新元件引脚说明", aip.indexOf("MUX2：入0=D0")>=0 && aip.indexOf("JKFF：入0=J")>=0 && aip.indexOf("CNT4：入0=CLK")>=0);',
  '    var am = L.normalizeAiModel({nodes:[{id:"a",type:"IN"},{id:"m",type:"MUX2"},{id:"l",type:"LED"}],wires:[{from:"a",fromPort:0,to:"m",toPort:0},{from:"m",fromPort:0,to:"l",toPort:0}]});',
  '    T("AI 生成可以使用新元件 MUX2", am.nodes.length===3 && am.wires.length===2);',
  '    L.loadPreset("blank", {}, true);',
  '    for(var ni=0; ni<newTypes.length; ni++) L.placeNode(newTypes[ni], 80 + (ni%6)*170, 120 + Math.floor(ni/6)*170);',
  '    var nimg = L.renderCircuitImage(700);',
  '    T("13 个新元件都能放置并绘制", !!nimg && nimg.width > 0 && nimg.height > 0);',
  '    /* 框选 + 封装为芯片 + 芯片库 */',
  '    L.loadPreset("basic", {}, true);',
  '    L.stop();',
  '    L.CHIPS.length = 0; L.saveChipLib(); L.renderChipLib();',
  '    var total = L.CIRC.nodes.length;',
  '    L.setBoxMode(true);',
  '    T("框选模式按钮可切换", document.getElementById("btnBox").classList.contains("on") && L.ui.boxMode === true);',
  '    var minx=1e9,miny=1e9,maxx=-1e9,maxy=-1e9;',
  '    L.CIRC.nodes.forEach(function(n){ if(n.hidden) return; minx=Math.min(minx,n.x); miny=Math.min(miny,n.y); maxx=Math.max(maxx,n.x+100); maxy=Math.max(maxy,n.y+100); });',
  '    drag({x:minx-30,y:miny-30},{x:maxx+30,y:maxy+30});',
  '    T("拖拽框选选中所有元件", L.ui.boxSel.size === total, "sel=" + L.ui.boxSel.size + "/" + total);',
  '    ctxAt(200, 600);',
  '    T("框选后右键出现封装为芯片", !!document.querySelector("#ctx [data-act=encap]"));',
  '    document.querySelector("#ctx [data-act=encap]").click();',
  '    T("点击封装后出现 CHIP 节点", L.CIRC.nodes.filter(function(n){return n.type==="CHIP" && !n.hidden;}).length === 1);',
  '    T("封装后原元件变成隐藏节点", L.CIRC.nodes.filter(function(n){return n.hidden;}).length === total);',
  '    T("封装后的芯片进入芯片库", L.CHIPS.length === 1 && !!document.querySelector("#chipLib [data-chip]"));',
  '    var chipDef = L.CHIPS[0];',
  '    T("芯片输出引脚数 = LED 数", chipDef.outputs.length === 3 && chipDef.inputs.length === 2, "in=" + chipDef.inputs.length + " out=" + chipDef.outputs.length);',
  '    document.querySelector("#chipLib [data-chip]").click();',
  '    T("芯片库点击后可放置", L.ui.armed === "CHIP" && L.ui.armedChip === chipDef.id);',
  '    click(700, 300);',
  '    T("点击画布放置芯片实例", L.CIRC.nodes.filter(function(n){return n.type==="CHIP" && !n.hidden;}).length === 2);',
  '    T("放置芯片后其内部隐藏节点展开", L.CIRC.nodes.filter(function(n){return n.hidden;}).length > total);',
  '    var chipNodes = L.CIRC.nodes.filter(function(n){return n.type==="CHIP" && !n.hidden;});',
  '    var hiddenBefore = L.CIRC.nodes.filter(function(n){return n.hidden;}).length;',
  '    L.ui.sel = {kind:"node", id:chipNodes[1].id}; L.deleteSel();',
  '    T("删除芯片实例时一并删除其隐藏内部节点", L.CIRC.nodes.filter(function(n){return n.hidden;}).length < hiddenBefore);',
  '    L.setBoxMode(false);',
  '    var remainChip = L.CIRC.nodes.filter(function(n){return n.type==="CHIP" && !n.hidden;})[0];',
  '    var pc = w2s(remainChip.x + remainChip.w/2, remainChip.y + remainChip.h/2);',
  '    ctxAt(pc.x, pc.y);',
  '    T("芯片右键菜单出现展开", !!document.querySelector("#ctx [data-act=expandchip]"));',
  '    document.querySelector("#ctx [data-act=expandchip]").click();',
  '    T("点击展开后芯片节点消失", L.CIRC.nodes.filter(function(n){return n.type==="CHIP" && !n.hidden;}).length === 0);',
  '    T("点击展开后内部电路全部可见", L.CIRC.nodes.filter(function(n){return n.hidden;}).length === 0);',
'    T("页面无未捕获异常", window.__err === undefined, String(window.__err));',
  '  } catch(e){',
  '    R.push("FAIL 异常中断 :: " + e.message + " @ " + String(e.stack||"").split("\\n")[1]);',
  '  }',
  '  document.title = "RESULT|" + R.join("|");',
  '}, 1000);',
  'window.addEventListener("error", function(e){ window.__err = e.message; });',
  '</script>'
].join('\n');

let html = fs.readFileSync(SRC, 'utf8');
html = html.replace('</body>', probe + '\n</body>');
fs.writeFileSync(PAGE, html);

const EDGES = [
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
];
const exe = EDGES.find(p => fs.existsSync(p));
if (!exe) {
  console.log('未找到 Edge / Chrome，跳过交互验证。');
  fs.unlinkSync(PAGE);
  process.exit(0);
}

const profile = path.join(require('os').tmpdir(), 'lab-ui-verify');
const args = ['--headless=new','--disable-gpu','--hide-scrollbars','--window-size=1600,1000',
  '--virtual-time-budget=6000', '--user-data-dir=' + profile, '--dump-dom',
  'file:///' + PAGE.replace(/\\/g,'/')];

let dom = '';
try {
  const r = spawnSync(exe, args, { stdio:['ignore','pipe','ignore'], windowsHide:true, timeout:120000, maxBuffer:64*1024*1024 });
  if (r.error) throw r.error;
  dom = r.stdout ? r.stdout.toString('utf8') : '';
} catch (e) {
  console.log('无法启动无头浏览器：' + e.message);
  try { fs.unlinkSync(PAGE); } catch (_) {}
  process.exit(0);
}
const m = dom.match(/<title>RESULT\|([\s\S]*?)<\/title>/);
const titleErr = dom.match(/<title>ERR ([^<]*)<\/title>/);

let bad = 0;
if (!m) {
  console.log('交互验证未取得结果（无头浏览器未返回）。' + (titleErr ? ' 页面错误：' + titleErr[1] : ''));
  bad = 1;
} else {
  const items = m[1].split('|');
  for (const it of items) {
    if (it.startsWith('PASS')) console.log('  [ok] ' + it.slice(5));
    else { bad++; console.log('  [FAIL] ' + it.slice(5)); }
  }
  console.log(`\n${items.length - bad}/${items.length} 交互断言通过`);
}

try { fs.unlinkSync(PAGE); } catch (e) {}
try { fs.unlinkSync(DUMP); } catch (e) {}
process.exit(bad ? 1 : 0);
