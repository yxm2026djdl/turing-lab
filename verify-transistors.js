// 把 CPU 子集展开成晶体管级网表，并做结构与单元真值表验证
// 用法：node verify-transistors.js [preset4004|preset8086] [输出.json]
const fs = require('fs');
const path = require('path');

const html = fs.readFileSync(path.join(__dirname, 'turing-lab.html'), 'utf8');
const all = html.split('<script>')[1].split('</script>')[0];
const sMark = all.indexOf('CORE START'), eMark = all.indexOf('CORE END');
const core = all.slice(all.indexOf('\n', sMark) + 1, all.lastIndexOf('/*', eMark));

// ---- 1. 门级模型 ----
const presetFn = process.argv[2] || 'preset4004';
const outJson  = process.argv[3] || (presetFn.replace('preset', '').toLowerCase() + '-transistors.json');
const model = new Function(core + `
applyModel(${presetFn}());
globalThis.M = exportModel();
`)();
const M = globalThis.M;
const nodes = M.nodes, wires = M.wires;
const byId = new Map(nodes.map(n => [n.id, n]));

// ---- 2. CMOS 单元：每个门展开成器件 ----
const devs = [];
const cells = {};
const units = [];          // 每个单元的器件区间，供逐单元验证
function dev(kind, gate, d, s){ devs.push({ kind, gate, d, s }); return devs.length - 1; }
function count(name){ cells[name] = (cells[name]||0) + 1; }
function startUnit(){ return devs.length; }

function inv(a, out){
  dev('p', a, 'VDD', out);
  dev('n', a, out, 'GND');
}
function nand(a, b, out, mid){
  dev('p', a, 'VDD', out);
  dev('p', b, 'VDD', out);
  dev('n', a, out, mid);
  dev('n', b, mid, 'GND');
}
function nor(a, b, out, mid){
  dev('p', a, 'VDD', mid);
  dev('p', b, mid, out);
  dev('n', a, out, 'GND');
  dev('n', b, out, 'GND');
}
function tg(x, y, c, cb){                     // c=1 时导通
  dev('p', cb, x, y);
  dev('n', c,  x, y);
}

const TPL = {
  NOT: (a, b, o) => { count('NOT'); inv(a, o); },
  AND: (a, b, o) => { count('AND2'); nand(a, b, o + '#n', o + '#m'); inv(o + '#n', o); },
  OR:  (a, b, o) => { count('OR2');  nor(a, b, o + '#n', o + '#m');  inv(o + '#n', o); },
  NOR: (a, b, o) => { count('NOR2'); nor(a, b, o + '#n', o + '#m'); inv(o + '#n', o); },
  XOR: (a, b, o) => {
    count('XOR2');
    const ia = o + '#ia', ib = o + '#ib';
    inv(a, ia); inv(b, ib);
    tg(b,  o, ia, a);                          // A=0 放行 B
    tg(ib, o, a,  ia);                         // A=1 放行 ¬B
  },
  DFF: (d, clk, o) => {
    count('DFF');
    const cb = o + '#cb';
    const m = o + '#m', mb = o + '#mb', mb2 = o + '#mb2';
    const sb = o + '#sb', sb2 = o + '#sb2';
    inv(clk, cb);
    tg(d,  m,  cb, clk);                        // CLK=0：主锁存器透明
    inv(m, mb); inv(mb, mb2);                   // 双反相保持环
    tg(mb2, m, clk, cb);                        // CLK=1：主锁存器保持
    tg(m,  o,  clk, cb);                        // CLK=1：从锁存器透明
    inv(o, sb); inv(sb, sb2);
    tg(sb2, o, cb, clk);                        // CLK=0：从锁存器保持
  }
};

function outNet(node, port){
  if(node.type === 'CLK') return 'CLK';
  if(node.type === 'ROM') return 'rom' + node.id + '_' + (port||0);
  return 'n' + node.id;
}
const inWire = new Map();
for(const w of wires) inWire.set(w.to + ':' + (w.toPort||0), w);
function inNet(nodeId, port){
  const w = inWire.get(nodeId + ':' + (port||0));
  if(!w) return 'GND';
  return outNet(byId.get(w.from), w.fromPort||0);
}

for(const n of nodes){
  if(n.type === 'ROM' || n.type === 'CLK' || n.type === 'LED') continue;
  const tpl = TPL[n.type];
  if(!tpl) throw new Error('未支持的元件：' + n.type);
  const o = outNet(n, 0);
  const a = n.type === 'NOT' ? inNet(n.id, 0) : inNet(n.id, 0);
  const b = n.type === 'NOT' ? null : inNet(n.id, 1);
  units.push({ id: n.id, type: n.type, out: o, inputs: n.type==='DFF' ? [inNet(n.id,0), inNet(n.id,1)] : (n.type==='NOT' ? [a] : [a,b]), from: startUnit() });
  tpl(a, b, o);
  units[units.length-1].to = devs.length;
}

// ---- 3. 单元真值表：在单元内部做开关级求解（不含全片回路）----
function solveUnit(unit, fixedIn, state){
  const D = devs.slice(unit.from, unit.to);
  const vals = new Map(state instanceof Map ? state : Object.entries(state || {}));
  const fixed = new Map([['VDD',1], ['GND',0], ...Object.entries(fixedIn)]);
  for(const d of D) for(const net of [d.gate, d.d, d.s]) if(!vals.has(net) && !fixed.has(net)) vals.set(net, 0);
  for(let iter=0; iter<200; iter++){
    const parent = new Map();
    const add = x => { if(!parent.has(x)) parent.set(x, x); };
    const find = x => { while(parent.get(x) !== x) x = parent.get(x); return x; };
    const union = (a,b) => { a=find(a); b=find(b); if(a!==b) parent.set(b,a); };
    for(const [k] of fixed) add(k);
    for(const [k] of vals) add(k);
    for(const d of D){
      add(d.gate); add(d.d); add(d.s);
      const on = d.kind === 'p' ? ((fixed.has(d.gate) ? fixed.get(d.gate) : vals.get(d.gate)) === 0)
                                : ((fixed.has(d.gate) ? fixed.get(d.gate) : vals.get(d.gate)) === 1);
      if(on) union(d.d, d.s);
    }
    const comp = new Map();
    for(const [net] of parent){
      const r = find(net);
      if(!comp.has(r)) comp.set(r, { fixed:null, conflict:false, prev:[], nets:[] });
      const c = comp.get(r);
      c.nets.push(net);
      if(fixed.has(net)){
        const v = fixed.get(net);
        if(c.fixed === null) c.fixed = v; else if(c.fixed !== v) c.conflict = true;
      } else c.prev.push(vals.get(net) || 0);
    }
    const next = new Map();
    for(const [, c] of comp){
      let v;
      if(c.conflict) v = 1;
      else if(c.fixed !== null) v = c.fixed;
      else v = c.prev.every(x => x === c.prev[0]) ? (c.prev[0] || 0) : 0;
      for(const net of c.nets) next.set(net, v);
    }
    let moved = false;
    for(const [net, v] of next){
      if(fixed.has(net)) continue;
      if((vals.get(net) || 0) !== v){ moved = true; vals.set(net, v); }
    }
    if(!moved) return vals;
  }
  throw new Error('单元未收敛：' + unit.type);
}

let pass = 0, fail = 0;
function check(ok, msg, extra){
  if(ok){ pass++; console.log('  [ok] ' + msg); }
  else { fail++; console.log('  [FAIL] ' + msg + (extra ? ' :: ' + extra : '')); }
}

// 组合单元：把输入固定成 0/1，读输出网络
function testGate(type, fn, arity){
  const u = units.find(x => x.type === type);
  const rows = arity === 1 ? [[0],[1]] : [[0,0],[0,1],[1,0],[1,1]];
  let ok = true, bad = '';
  for(const row of rows){
    const fixedIn = {};
    row.forEach((v, i) => { fixedIn[u.inputs[i]] = v; });
    const vals = solveUnit(u, fixedIn, {});
    const got = vals.get(u.out) ? 1 : 0;
    const want = fn.apply(null, row);
    if(got !== want){ ok = false; bad = 'in=' + row.join('') + ' got=' + got + ' want=' + want; }
  }
  check(ok, '晶体管级 ' + type + ' 真值表（' + rows.length + ' 组）', bad);
}
testGate('NOT', (a) => a ? 0 : 1, 1);
testGate('AND', (a,b) => a & b, 2);
testGate('OR',  (a,b) => a | b, 2);
testGate('XOR', (a,b) => a ^ b, 2);

// 触发器：保持环在零延时开关模型里不收敛，这里只做结构断言；
// 边沿采样行为由门级引擎的 96 条断言覆盖（verify-core.js）。
{
  const u = units.find(x => x.type === 'DFF');
  const D = devs.slice(u.from, u.to);
  const tgs = D.filter((d,i) => (d.kind === 'p' && D[i+1] && D[i+1].kind === 'n' && D[i+1].gate !== d.gate && D[i+1].d === d.d && D[i+1].s === d.s));
  check(D.length === 18, '晶体管级 DFF 单元 = 18 个器件', 'n=' + D.length);
  check(tgs.length === 4, '晶体管级 DFF 含 4 个传输门（主/从各一进一保持）', 'n=' + tgs.length);
}

// ---- 4. 结构断言 + 落盘 ----
check(devs.length === cells.NOT*2 + cells.AND2*6 + cells.OR2*6 + (cells.NOR2||0)*6 + cells.XOR2*8 + cells.DFF*18,
  '器件数与单元构成一致（' + devs.length + '）',
  cells.NOT*2 + cells.AND2*6 + cells.OR2*6 + (cells.NOR2||0)*6 + cells.XOR2*8 + cells.DFF*18);
check(nodes.filter(n => !['ROM','CLK','LED'].includes(n.type)).every(n =>
  units.some(u => u.id === n.id)), '每个门 / 触发器都有对应单元');
check(devs.every(d => ['p','n'].includes(d.kind)), '每个器件都有 p/n 极性');

const out = {
  meta: {
    chip: presetFn === 'preset8086' ? 'Intel 8086 教学子集（本仓库 6 指令版）' : 'Intel 4004 教学子集（本仓库 5 指令版）',
    level: 'transistor netlist（标准 CMOS 单元展开）',
    transistors: devs.length,
    cells,
    note: 'ROM 视为外置 4001，未计入；LED / CLK 是观察与驱动端口'
  },
  devices: devs
};
const jsonPath = path.join(__dirname, outJson);
fs.writeFileSync(jsonPath, JSON.stringify(out, null, 1), 'utf8');
console.log('');
console.log('晶体管数 = ' + devs.length + '（' + Object.entries(cells).map(([k,v]) => k + ' ' + v + ' 个').join('，') + '）');
console.log('预设 = ' + presetFn);
console.log('网表 = ' + path.basename(jsonPath) + '（' + Math.round(fs.statSync(jsonPath).size/1024) + ' KB）');
console.log(fail ? `\n${fail} FAILED` : `\nALL PASS (${pass} assertions)`);
process.exit(fail ? 1 : 0);
