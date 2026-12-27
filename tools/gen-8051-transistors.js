// 从 oc8051 的门级网表生成 CMOS 晶体管级网表。
// 门级部分（AND/OR/XOR/NOT/MUX/DFF）逐个展开成 p/n MOSFET；
// 内部 256×8 RAM、4 KB 程序存储器、64 KB 外部数据 RAM 是宏单元，不展开。
const fs = require('fs');
const path = require('path');
const net = JSON.parse(fs.readFileSync(path.join(__dirname, '8051-netlist.json'), 'utf8'));
const devs = [], cells = {};
function count(k){ cells[k] = (cells[k]||0) + 1; }
function dev(kind, gate, d, s){ devs.push({ kind, gate, d, s }); return devs.length - 1; }
function inv(a, o){ dev('p', a, 'VDD', o); dev('n', a, o, 'GND'); }
function nand(a, b, o, mid){ dev('p', a, 'VDD', o); dev('p', b, 'VDD', o); dev('n', a, o, mid); dev('n', b, mid, 'GND'); }
function nor(a, b, o, mid){ dev('p', a, 'VDD', mid); dev('p', b, mid, o); dev('n', a, o, 'GND'); dev('n', b, o, 'GND'); }
function tg(x, y, c, cb){ dev('p', cb, x, y); dev('n', c, x, y); }
function mux(a, b, s, o){
  const sb = o + '#sb';
  inv(s, sb);
  tg(a, o, sb, s);
  tg(b, o, s, sb);
}
function dff(d, clk, o){
  const cb = o + '#cb', m = o + '#m', mb = o + '#mb', mb2 = o + '#mb2', sb = o + '#sb', sb2 = o + '#sb2';
  inv(clk, cb);
  tg(d, m, cb, clk);
  inv(m, mb); inv(mb, mb2);
  tg(mb2, m, clk, cb);
  tg(m, o, clk, cb);
  inv(o, sb); inv(sb, sb2);
  tg(sb2, o, cb, clk);
}
const TPL = {
  NOT: (a,b,o) => { count('NOT'); inv(a,o); },
  AND: (a,b,o) => { count('AND2'); nand(a,b,o+'#n',o+'#m'); inv(o+'#n',o); },
  OR:  (a,b,o) => { count('OR2'); nor(a,b,o+'#n',o+'#m'); inv(o+'#n',o); },
  XOR: (a,b,o) => {
    count('XOR2');
    const ia=o+'#ia', ib=o+'#ib';
    inv(a,ia); inv(b,ib);
    tg(b,o,ia,a); tg(ib,o,a,ia);
  },
  MUX2: (a,b,s,o) => { count('MUX2'); mux(a,b,s,o); },
  DFF: (d,clk,o) => { count('DFF'); dff(d,clk,o); }
};

/* 命名：顶层端口和内部 RAM 宏的引脚优先，其余网用 n<bit>。 */
const names = new Map();
function setName(bit, name){
  if(bit === '0' || bit === '1') return;
  if(names.has(bit)) return;
  names.set(bit, name);
}
for (const [port, bits] of Object.entries(net.ports.inputs)) bits.forEach((b,i)=>setName(b, 'in_' + port + '_' + i));
for (const [port, bits] of Object.entries(net.ports.outputs)) bits.forEach((b,i)=>setName(b, 'out_' + port + '_' + i));
for (const c of net.cells) for (const b of c.o) if (!names.has(b) && b !== '0' && b !== '1') names.set(b, 'n' + b);
for (const c of net.cells) for (const b of c.i) if (!names.has(b) && b !== '0' && b !== '1') names.set(b, 'n' + b);
for (const dp of net.dpram) (dp.p.do||[]).forEach((b,i)=>{ if(!names.has(b)) names.set(b,'n'+b); });
function nameOf(bit){
  if(bit === '0') return 'GND';
  if(bit === '1') return 'VDD';
  return names.get(bit) || ('u' + bit);
}

const drivers = new Set(['VDD','GND']);
for (const [port, bits] of Object.entries(net.ports.inputs)) bits.forEach(b => drivers.add(nameOf(b)));
for (const dp of net.dpram) for (const b of dp.p.do || []) drivers.add(nameOf(b));
for (const [port, bits] of Object.entries(net.ports.outputs)) { /* outputs are drivers only via cells */ }
let units = 0;
for (const c of net.cells) {
  const t = c.t;
  if (!TPL[t]) throw new Error('unsupported gate cell ' + t);
  const ins = c.i.map(nameOf);
  if (t === 'NOT') { TPL.NOT(ins[0], null, nameOf(c.o[0])); }
  else if (t === 'MUX2') { TPL.MUX2(ins[0], ins[1], ins[2], nameOf(c.o[0])); }
  else if (t === 'DFF') { TPL.DFF(ins[0], ins[1], nameOf(c.o[0])); }
  else { TPL[t](ins[0], ins[1], nameOf(c.o[0])); }
  for (const b of c.o) drivers.add(nameOf(b));
  units++;
}
/* 检查网表完整性：每个使用中的网都必须有门/DFF/顶层输入/RAM 宏输出驱动 */
const uses = new Set(['VDD','GND']);
for (const c of net.cells) for (const b of c.i) uses.add(nameOf(b));
for (const [port, bits] of Object.entries(net.ports.outputs)) bits.forEach(b => uses.add(nameOf(b)));
for (const dp of net.dpram) for (const [pin, bits] of Object.entries(dp.p)) if (pin !== 'do') bits.forEach(b => uses.add(nameOf(b)));
const missing = [...uses].filter(n => !drivers.has(n));
if (missing.length) throw new Error('undriven transistor nets: ' + missing.slice(0,20).join(', '));

const expected = cells.NOT*2 + cells.AND2*6 + cells.OR2*6 + cells.XOR2*8 + cells.MUX2*6 + cells.DFF*18;
if (devs.length !== expected) throw new Error('device count mismatch ' + devs.length + ' != ' + expected);

const out = {
  meta: {
    chip: 'Intel 8051（oc8051 RTL，Yosys 门级综合后展开 CMOS）',
    level: 'transistor netlist（标准 CMOS 单元展开）',
    transistors: devs.length,
    cells,
    units,
    frequency: 'instructions: 111（oc8051 指令集）',
    ports: {
      inputs: 'in_<port>_<bit>', outputs: 'out_<port>_<bit>'
    },
    memoryMacros: {
      internalRAM: '256×8 双口 RAM（generic_dpram，未展开）；引脚=' + JSON.stringify(Object.fromEntries(Object.entries(net.dpram[0].p).map(([k,v])=>[k,v.map(nameOf)]))),
      programMemory: '4 KB 程序 RAM（WBI 接口，外部宏；顶层 in_wbi_* / out_wbi_*）',
      externalData: '64 KB XRAM（WBD 接口，外部宏；顶层 in_wbd_* / out_wbd_*）'
    },
    note: 'VDD/GND 是电源；CLK/RST 是顶层端口；ROM/RAM 阵列与程序存储器是宏单元，不展开成 MOSFET。门级核心包含 CPU、Timer0/1、UART、中断和 P0–P3 端口。'
  },
  devices: devs
};
fs.writeFileSync(path.join(__dirname, '..', '8051-transistors.json'), JSON.stringify(out, null, 1), 'utf8');
console.log('transistors', devs.length, 'cells', cells, 'units', units, 'bytes', fs.statSync(path.join(__dirname, '..', '8051-transistors.json')).size);
