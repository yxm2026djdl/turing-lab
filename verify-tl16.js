// 原创 16 位芯片 TL16：程序/指令回归 + 门级晶体管数量统计
const fs=require('fs'), path=require('path');
const html=fs.readFileSync(path.join(__dirname,'turing-lab.html'),'utf8');
const all=html.split('<script>')[1].split('</script>')[0];
const sMark=all.indexOf('CORE START'), eMark=all.indexOf('CORE END');
const core=all.slice(all.indexOf('\n',sMark)+1, all.lastIndexOf('/*',eMark));
const code = `
applyModel(presetTL16());
const nodes=CIRC.nodes;
const count=t=>nodes.filter(n=>n.type===t).length;
const cells={DFF:count('DFF'),MUX2:count('MUX2'),AND:count('AND'),OR:count('OR'),XOR:count('XOR'),NOT:count('NOT')};
const logic = cells.DFF*18 + cells.MUX2*6 + cells.AND*6 + cells.OR*6 + cells.XOR*8 + cells.NOT*2;
const ramT = 512*16*6;
const total = logic + ramT;
const leds = nodes.filter(n=>n.type==='LED').sort((a,b)=>a.y-b.y);
const out = () => leds.reduce((a,l,i)=>a+((l.on?1:0)<<i),0);
function emit(op,rd,rs,imm){ return [((op&15)<<12)|((rd&15)<<8)|((rs&15)<<4), imm&0xffff]; }
function run(list,cycles){
  const prog=[]; for(const x of list) prog.push(...x);
  const ram=nodes.find(n=>n.type==='RAM16'); ram.mem=new Uint16Array(512);
  for(let i=0;i<prog.length;i++) ram.mem[i]=prog[i];
  resetSim(true);
  for(let i=0;i<cycles;i++) clockPulse();
  return out();
}
let last=0, seq=[];
for(let i=1;i<=500;i++){ clockPulse(); const v=out(); if(v!==last){ seq.push(v); last=v; } }
const demo = out();
const callret = run([emit(2,1,0,0x1234),emit(12,0,0,8),emit(10,1,0,0x1ff),emit(0,0,0,0),emit(2,1,0,0x5678),emit(13,0,0,0)],80);
const ldst = run([emit(2,1,0,0x00aa),emit(10,1,0,0x0100),emit(2,2,0,0),emit(9,2,0,0x0100),emit(10,2,0,0x1ff),emit(0,0,0,0)],80);
const jz = run([emit(2,1,0,5),emit(2,2,0,5),emit(8,1,2,0),emit(14,0,0,10),emit(2,1,0,0xdead),emit(10,1,0,0x1ff),emit(0,0,0,0)],80);
const jmp = run([emit(11,0,0,4),emit(2,1,0,0xdead),emit(2,1,0,0xbeef),emit(10,1,0,0x1ff),emit(0,0,0,0)],80);
const result = {cells,logic,ramT,total,demo,seq,callret,ldst,jz,jmp};

`;
const res = new Function(core+code+'; return result;')();
const assert=(ok,msg)=>{ if(!ok) throw new Error('FAIL: '+msg); console.log('  [ok] '+msg); };
assert(res.cells.DFF===345 && res.cells.MUX2===1119, 'TL16 门级规模：345 DFF / 1119 MUX2');
assert(res.logic===15666, 'TL16 逻辑晶体管数 = 15,666');
assert(res.total===64818, 'TL16 合计（含 512×16 6T RAM）= 64,818');
assert(res.total>10000 && res.total<100000, '晶体管总数在 10,000..100,000 内');
assert(res.demo===10946, 'TL16 演示：500 拍后 GPIO=10946（斐波那契）');
assert(res.callret===0x5678, 'TL16 CALL/RET 链接寄存器');
assert(res.ldst===0x00aa, 'TL16 LD/ST 统一 RAM');
assert(res.jz===5, 'TL16 CMP/JZ 条件分支');
assert(res.jmp===0xbeef, 'TL16 JMP 直接跳转');
console.log(''); console.log('ALL PASS (' + 8 + ' assertions)');
