// 8051 晶体管网表结构校验（门级网表与 CMOS 展开的一致性）。
const fs = require('fs');
const path = require('path');
const net = JSON.parse(fs.readFileSync(path.join(__dirname, 'tools/8051-netlist.json'), 'utf8'));
const out = JSON.parse(fs.readFileSync(path.join(__dirname, '8051-transistors.json'), 'utf8'));
const sizes = { NOT:2, AND:6, OR:6, XOR:8, MUX2:6, DFF:18 };
const pn = { NOT:[1,1], AND:[3,3], OR:[3,3], XOR:[4,4], MUX2:[3,3], DFF:[9,9] };
let pass=0, fail=0;
function check(ok,msg){ if(ok){pass++;} else {fail++; console.log('FAIL: '+msg);} }
const cells = out.meta.cells;
check(out.meta.transistors === out.devices.length, 'transistors 字段等于 devices 数量');
check(out.devices.length === cells.NOT*2 + cells.AND2*6 + cells.OR2*6 + cells.XOR2*8 + cells.MUX2*6 + cells.DFF*18, '器件总数与单元构成一致');
check(cells.NOT===667 && cells.AND2===3952 && cells.OR2===2773 && cells.XOR2===237 && cells.MUX2===622 && cells.DFF===629, '各类单元数与 oc8051 门级网表一致');
check(out.devices.every(d=>d.kind==='p'||d.kind==='n'), '每个器件都有 p/n 极性');
check(out.devices.every(d=>typeof d.gate==='string' && typeof d.d==='string' && typeof d.s==='string'), '每个器件都有 gate/d/s 网名');
// 按门级网表顺序重建单元区间，检查每类单元 p/n 器件数。
let pos=0, unitCount=0;
for(const c of net.cells){
  const n = sizes[c.t]; if(!n) { fail++; console.log('未知单元 '+c.t); break; }
  const slice = out.devices.slice(pos, pos+n);
  if(slice.length !== n){ fail++; console.log('单元长度错误 '+c.t); break; }
  const pc = slice.filter(d=>d.kind==='p').length, nc = slice.filter(d=>d.kind==='n').length;
  if(pc!==pn[c.t][0] || nc!==pn[c.t][1]){ fail++; console.log('单元 p/n 数错误 '+c.t+' p='+pc+' n='+nc); break; }
  pos += n; unitCount++;
}
check(unitCount===net.cells.length, '门级单元全部展开为晶体管单元');
check(out.meta.units===unitCount, 'meta.units 与展开单元数一致');
check(out.meta.memoryMacros && out.meta.memoryMacros.internalRAM && out.meta.memoryMacros.internalRAM.indexOf('256×8')>=0, '内部 RAM 宏已注明');
check(out.meta.note.indexOf('不展开成 MOSFET')>=0, 'RAM/ROM 宏未展开的说明存在');
console.log(fail ? `\n${fail} FAILED` : `\nALL PASS (${pass} assertions)`);
process.exit(fail?1:0);
