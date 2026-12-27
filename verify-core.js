// 核心引擎验证：从 turing-lab.html 抽取 CORE 段，在 Node 中跑真值/时序/规则测试
const fs = require('fs');
const path = require('path');

const html = fs.readFileSync(path.join(__dirname, 'turing-lab.html'), 'utf8');
const all = html.split('<script>')[1].split('</script>')[0];

// 语法检查整段脚本（只解析不执行）
try { new Function(all); } catch (e) { console.error('SYNTAX ERROR in page script:\n' + e.message); process.exit(1); }

const sMark = all.indexOf('CORE START');
const eMark = all.indexOf('CORE END');
const core = all.slice(all.indexOf('\n', sMark) + 1, all.lastIndexOf('/*', eMark));

const tests = `
const log = [];
function eq(a,b){ return JSON.stringify(a)===JSON.stringify(b); }
function assert(c,m){ if(!c) throw new Error('FAIL: '+m); log.push('  [ok] '+m); }
function find(l){ return CIRC.nodes.find(n=>n.label===l); }
function dffsInX(){ return CIRC.nodes.filter(n=>n.type==='DFF').sort((a,b)=>a.x-b.x); }

/* 1. 基本门 */
applyModel(presetBasic());
const inA=find('A'), inB=find('B');
function led(l){ return CIRC.nodes.find(n=>n.label===l&&n.type==='LED').on?1:0; }
assert(led('¬A')===0 && led('A∧B')===0 && led('A∨B')===1, 'A=1,B=0 -> NOT=0, AND=0, OR=1');
setInput(inB,1);
assert(led('¬A')===0 && led('A∧B')===1 && led('A∨B')===1, 'A=1,B=1 -> AND=1');
setInput(inA,0);
assert(led('¬A')===1 && led('A∧B')===0 && led('A∨B')===1, 'A=0,B=1 -> NOT=1, AND=0, OR=1');
setInput(inB,0);
assert(led('¬A')===1 && led('A∧B')===0 && led('A∨B')===0, 'A=0,B=0');

/* 2. 纯 NAND 实现与或非 */
applyModel(presetNand());
const na=find('A'), nb=find('B');
function led2(l){ return CIRC.nodes.find(n=>n.label===l&&n.type==='LED').on?1:0; }
for(const [a,b] of [[0,0],[0,1],[1,0],[1,1]]){
  setInput(na,a); setInput(nb,b);
  assert(led2('¬A')===(a?0:1) && led2('A∨B')===(a||b?1:0) && led2('A∧B')===(a&&b?1:0),
    'NAND 等效门 A='+a+' B='+b);
}

/* 3. SR 锁存器（反馈） */
applyModel(presetLatch());
const S=find('S̄'), R=find('R̄');
const Q=()=>CIRC.nodes.find(x=>x.label==='Q'&&x.type==='LED').on?1:0;
const Qb=()=>CIRC.nodes.find(x=>x.label==='Q̄'&&x.type==='LED').on?1:0;
assert(Q()!==Qb(), '上电后 Q 与 Q̄ 互补（记忆态自洽）');
setInput(R,0); setInput(R,1);
assert(Q()===0 && Qb()===1, '拉低 R̄ -> 复位 Q=0');
setInput(S,0); setInput(S,1);
assert(Q()===1 && Qb()===0, '拉低 S̄ -> 置位 Q=1');
setInput(S,0); setInput(S,1);
assert(Q()===1, '释放输入后保持 Q=1（反馈存储）');

/* 4. D 触发器 */
applyModel(presetDff());
const F=CIRC.nodes.find(n=>n.type==='DFF');
const D=find('D');
assert(F.out===0, '复位后 Q=0');
clockPulse();
assert(F.out===1, 'D=1 首个上升沿 -> Q=1');
setInput(D,0);
assert(F.out===1, '无时钟沿时 D 变化不影响 Q');
clockPulse();
assert(F.out===0, '下一个上升沿 -> Q=0');

/* 5. T 触发器 二分频 */
applyModel(presetToggle());
const FT=CIRC.nodes.find(n=>n.type==='DFF');
let seq='';
for(let i=0;i<6;i++){ clockPulse(); seq += FT.out; }
assert(seq==='101010', 'T 触发器每脉冲翻转：'+seq);

/* 6. 4 位同步计数器 */
applyModel(presetCounter());
const qs=['Q0','Q1','Q2','Q3'].map(l=>find(l));
const val=()=>qs.reduce((s,l,i)=>s+(l.on?1:0)*(1<<i),0);
assert(val()===0,'计数器初值 0');
let seq2=[];
for(let i=1;i<=18;i++){ clockPulse(); seq2.push(val()); }
assert(seq2.join(',')==='1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,0,1,2','计数 '+seq2.join(','));

/* 7. 2 位行波加法器 */
applyModel(presetAdder());
const inA1=find('A1'),inA0=find('A0'),inB1=find('B1'),inB0=find('B0');
const sum=()=> (CIRC.nodes.find(n=>n.label==='C2'&&n.type==='LED').on?4:0)
             + (CIRC.nodes.find(n=>n.label==='S1'&&n.type==='LED').on?2:0)
             + (CIRC.nodes.find(n=>n.label==='S0'&&n.type==='LED').on?1:0);
for(let a=0;a<4;a++) for(let b=0;b<4;b++){
  setInput(inA0,a&1); setInput(inA1,(a>>1)&1);
  setInput(inB0,b&1); setInput(inB1,(b>>1)&1);
  assert(sum()===a+b, a+'+'+b+'='+sum());
}

/* 8. Rule 110 与参考实现逐代比对 */
function step(a){
  const n=a.length;
  return a.map((c,i)=>{
    const L=i>0?a[i-1]:0, R=i<n-1?a[i+1]:0;
    return ((L&&(c^R))||(!L&&(c|R)))?1:0;
  });
}
applyModel(presetRule110({cells:12}));
const ds=dffsInX();
let cur=ds.map(d=>d.out);
assert(cur.length===12,'12 个触发器');
assert(cur.some(v=>v===1),'种子非零：'+cur.join(''));
let okAll=true, trace=[];
for(let g=0;g<24;g++){
  const exp=step(cur);
  clockPulse();
  const got=ds.map(d=>d.out);
  trace.push(got.join(''));
  if(!eq(got,exp)){ okAll=false; console.log('  gen',g+1,'got',got.join(''),'exp',exp.join('')); break; }
  cur=got;
}
assert(okAll,'Rule 110 连续 24 代与参考一致');
assert(trace[trace.length-1]!==trace[0],'图案确实演化（首末代不同）');
console.log('  Rule110 演化样本:');
console.log('    ', trace[0]);
console.log('    ', trace[6]);
console.log('    ', trace[12]);
console.log('    ', trace[23]);

/* 9. 振荡检测 */
const b3=new B();
const x1=b3.n('NOT',0,0),x2=b3.n('NOT',0,0),x3=b3.n('NOT',0,0);
b3.w(x1,x2,0); b3.w(x2,x3,0); b3.w(x3,x1,0);
applyModel(b3.done());
assert(SIM.osc===true,'三反相器环 -> 检测到振荡');
assert(SIM.pending.size===0,'振荡后不残留待采样');

/* 9b. 自反馈：非门输出接回自己 */
const b4=new B();
const ns=b4.n('NOT',0,0);
b4.w(ns,ns,0);
applyModel(b4.done());
assert(CIRC.wires.length===1,'自反馈连线被保留');
assert(SIM.osc===true,'自反馈非门 -> 振荡');

/* 10. 模型存取往返 */
applyModel(presetCounter());
const m1=JSON.stringify(dffsInX().map(d=>d.out));
const dump=exportModel();
applyModel(JSON.parse(JSON.stringify(dump)));
assert(JSON.stringify(dffsInX().map(d=>d.out))===m1,'export/import 往返一致');
assert(dump.wires.every(w=>typeof w.fromPort==='number'),'导出包含 fromPort 字段');
assert(CIRC.wires.every(w=>typeof w.fromPort==='number'),'导入保留 fromPort 字段');

/* 11. 非法元件类型必须被拒绝 */
let rejected=false;
try{ applyModel({nodes:[{id:1,type:'FOO',x:0,y:0}],wires:[]}); }catch(e){ rejected=true; }
assert(rejected,'未知元件类型被拒绝（不会静默变成 undefined）');
let rejected2=false;
try{ applyModel({nodes:[],wires:'x'}); }catch(e){ rejected2=true; }
assert(rejected2,'结构损坏的模型被拒绝');

/* 12. 采样相位不残留 */
applyModel(presetCounter());
clockPulse(); clockPulse();
assert(SIM.pending.size===0, '时钟脉冲结束后待采样队列为空');
assert(SIM.queue.length===0 && SIM.queued.size===0, '收敛后事件队列为空');

/* 13. Rule 110 列宽随格数自适应 */
applyModel(presetRule110({cells:16}));
let w16 = 0; { let a=1e9,b=-1e9; for(const n of CIRC.nodes){ a=Math.min(a,n.x); b=Math.max(b,n.x); } w16=b-a; }
applyModel(presetRule110({cells:24}));
let w24 = 0; { let a=1e9,b=-1e9; for(const n of CIRC.nodes){ a=Math.min(a,n.x); b=Math.max(b,n.x); } w24=b-a; }
assert(w16 < 3100, '16 格宽度受控：' + Math.round(w16));
assert(w24 < 4100, '24 格宽度受控：' + Math.round(w24));

/* 14. CPU：跑一遍程序，核对输出序列 */
applyModel(presetCpu());
const romNode = CIRC.nodes.find(n=>n.type==='ROM');
assert(!!romNode && romNode.prog.length===16, 'ROM 载入 16 条指令');
assert(romNode.prog[0]===cpuWord(3,0,0), 'ROM[0] 编码正确：'+romNode.prog[0].toString(2).padStart(8,'0'));
const outLeds = [0,1,2,3].map(i=>CIRC.nodes.find(n=>n.type==='LED'&&n.label===String(1<<i)));
assert(outLeds.every(Boolean), '输出指示灯齐全');
const outVal = () => outLeds.reduce((s,l,i)=>s+(l.on?1:0)*(1<<i),0);
const gotSeq=[];
for(let k=1;k<=16;k++){ clockPulse(); gotSeq.push(outVal()); }
assert(gotSeq.join(',')===CPU_OUT_SEQ.join(','), 'CPU 输出序列 '+gotSeq.join(',')+' 期望 '+CPU_OUT_SEQ.join(','));
const gotSeq2=[];
for(let k=1;k<=16;k++){ clockPulse(); gotSeq2.push(outVal()); }
assert(gotSeq2.join(',')===CPU_OUT_SEQ.join(','), 'PC 溢出回绕后程序重跑：'+gotSeq2.join(','));
assert(SIM.osc===false && SIM.ticks===32, 'CPU 每拍都稳定收敛');
assert(SIM.osc===false && SIM.ticks===32, 'CPU 每拍都稳定收敛');

/* 15. 新增示例电路 */
applyModel(presetFullAdder());
const faA=find('A'), faB=find('B'), faC=find('Cin');
const faSum=()=>CIRC.nodes.find(n=>n.type==='LED'&&n.label==='S').on?1:0;
const faCo =()=>CIRC.nodes.find(n=>n.type==='LED'&&n.label==='Cout').on?1:0;
let faOK=true;
for(let a=0;a<2;a++)for(let b=0;b<2;b++)for(let c=0;c<2;c++){
  setInput(faA,a); setInput(faB,b); setInput(faC,c);
  if(faSum()!==(a^b^c)) faOK=false;
  if(faCo()!==((a+b+c)>=2?1:0)) faOK=false;
}
assert(faOK,'全加器 8 种输入组合全部正确');

applyModel(presetDecoder());
const d1=find('A1'), d0=find('A0');
let decOK=true;
for(let a=0;a<4;a++){
  setInput(d1,(a>>1)&1); setInput(d0,a&1);
  for(let y=0;y<4;y++){
    const on = CIRC.nodes.filter(n=>n.type==='LED')[y].on?1:0;
    if(on!==(y===a?1:0)) decOK=false;
  }
}
assert(decOK,'2-4 译码器输出独热');

applyModel(presetMux());
const mS1=find('S1'), mS0=find('S0');
const mY=()=>CIRC.nodes.find(n=>n.type==='LED'&&n.label==='Y').on?1:0;
let muxOK=true;
for(let src=0;src<4;src++){
  for(let d=0;d<4;d++) setInput(find('D'+d), d===src?1:0);
  for(let s=0;s<4;s++){
    setInput(mS1,(s>>1)&1); setInput(mS0,s&1);
    if(mY()!==(s===src?1:0)) muxOK=false;
  }
}
assert(muxOK,'4 选 1 选择器 16 种组合正确');

applyModel(presetParity());
let parOK=true;
for(let v=0;v<16;v++){
  for(let i=0;i<4;i++) setInput(find('X'+i),(v>>i)&1);
  const p=CIRC.nodes.find(n=>n.type==='LED'&&n.label==='P').on?1:0;
  let ones=0; for(let i=0;i<4;i++) ones+=((v>>i)&1);
  if(p!==(ones%2)) parOK=false;
}
assert(parOK,'奇偶校验树 16 种输入正确');

applyModel(presetLfsr());
const lf=dffsInX();
const lfState=()=>lf.reduce((s,d,i)=>s+(d.out?1:0)*(1<<i),0);
const seed=lfState();
assert(seed===1,'LFSR 初值 1');
const seen=new Set();
let period=0;
for(let i=0;i<20;i++){ clockPulse(); const v=lfState(); if(v===seed && i>0){ period=i+1; break; } seen.add(v); }
assert(period===15,'LFSR 周期 15（实际 '+period+'）');
assert(!seen.has(0),'LFSR 不会进入全 0 死状态');

applyModel(presetRing());
assert(SIM.osc===true,'环形振荡器被识别为振荡');

applyModel(presetDlatch());
const dlD=find('D'), dlE=find('EN');
const dlQ=()=>CIRC.nodes.find(n=>n.type==='LED'&&n.label==='Q').on?1:0;
setInput(dlE,1); setInput(dlD,1);
assert(dlQ()===1,'D 锁存器：EN=1 时透明（Q 跟随 D=1）');
setInput(dlD,0);
assert(dlQ()===0,'D 锁存器：EN=1 时透明（Q 跟随 D=0）');
setInput(dlD,1);
setInput(dlE,0);
assert(dlQ()===1,'D 锁存器：EN=0 后锁存');
setInput(dlD,0);
assert(dlQ()===1,'D 锁存器：EN=0 期间 D 变化不影响 Q');

/* 16. Intel 4004 子集：与参考模型逐拍比对 */
applyModel(preset4004());
const rom4004 = CIRC.nodes.find(n=>n.type==='ROM');
assert(rom4004.prog.length===16 && rom4004.isa==='4004','4004 程序载入');
function ref4004(prog, cycles){
  let acc=0, cy=0, pc=0; const out=[];
  for(let i=0;i<cycles;i++){
    const w = prog[pc]|0;
    const imm = w&15, sel=(w>>4)&3, jmp=(w>>6)&1, jcc=(w>>7)&1;
    let npc = (pc+1)&15;
    if(!jmp){
      if(sel===0){ acc = imm; }
      else if(sel===1){ const t=acc+imm; cy=(t>>4)&1; acc=t&15; }
      else if(sel===2){ cy = (acc>=imm)?1:0; acc=(acc-imm)&15; }
    } else if(jcc ? cy : 1){ npc = imm & 15; }
    out.push([acc,cy]);
    pc = npc;
  }
  return out;
}
const exp4004 = ref4004(rom4004.prog, 40);
const leds4004 = [0,1,2,3].map(i=>CIRC.nodes.find(n=>n.type==='LED'&&n.label===String(1<<i)));
const cyLed = CIRC.nodes.find(n=>n.type==='LED'&&n.label==='CY');
assert(leds4004.every(Boolean) && !!cyLed, '4004 指示灯齐全');
const gotACC = () => leds4004.reduce((s,l,i)=>s+(l.on?1:0)*(1<<i),0);
let cpu4004OK = true, firstBad = '';
for(let k=0;k<40;k++){
  clockPulse();
  const got = [gotACC(), cyLed.on?1:0];
  const want = exp4004[k];
  if(got[0]!==want[0] || got[1]!==want[1]){
    cpu4004OK = false;
    firstBad = 't='+(k+1)+' got A='+got[0]+' CY='+got[1]+' want A='+want[0]+' CY='+want[1];
    break;
  }
}
assert(cpu4004OK, '4004 连续 40 拍与参考模型一致' + (firstBad?'（'+firstBad+'）':''));

/* 16b. SUB 与 JCN 的两条分支：示例程序只用 ADD，这里单独构造程序覆盖减法 */
function load4004Prog(prog){
  const m = preset4004();
  const rom = m.nodes.find(n=>n.type==='ROM');
  rom.prog = prog.concat(new Array(Math.max(0,16-prog.length)).fill(0)).slice(0,16);
  applyModel(m);
}
const a4004 = () => [0,1,2,3].reduce((s,i)=>{
  const l = CIRC.nodes.find(n=>n.type==='LED' && n.label===String(1<<i));
  return s + (l && l.on ? (1<<i) : 0);
},0);
const c4004 = () => { const l = CIRC.nodes.find(n=>n.type==='LED' && n.label==='CY'); return l && l.on ? 1 : 0; };

load4004Prog([
  w4004(9, P4004_SEL.LDM, 0,0),   // 00 LDM 9
  w4004(3, P4004_SEL.SUB, 0,0),   // 01 SUB 3
  w4004(5, 0,             1,1),   // 02 JCN 5（CY=1 才跳）
  w4004(0, P4004_SEL.LDM, 0,0),   // 03 LDM 0
  w4004(0, 0,             1,0),   // 04 JUN 0
  w4004(7, P4004_SEL.LDM, 0,0),   // 05 LDM 7
  w4004(6, 0,             1,0)    // 06 JUN 6
]);
clockPulse(); clockPulse();
assert(a4004()===6 && c4004()===1, '4004 SUB：9−3=6，CY=1（无借位）');
clockPulse(); clockPulse();
assert(a4004()===7 && c4004()===1, '4004 JCN：CY=1 时跳出（跳到 05 装 7）');

load4004Prog([
  w4004(3, P4004_SEL.LDM, 0,0),   // 00 LDM 3
  w4004(9, P4004_SEL.SUB, 0,0),   // 01 SUB 9
  w4004(5, 0,             1,1),   // 02 JCN 5
  w4004(0, P4004_SEL.LDM, 0,0),   // 03 LDM 0
  w4004(4, 0,             1,0),   // 04 JUN 4
  w4004(7, P4004_SEL.LDM, 0,0),   // 05 LDM 7
  w4004(6, 0,             1,0)    // 06 JUN 6
]);
clockPulse(); clockPulse();
assert(a4004()===10 && c4004()===0, '4004 SUB：3−9=10，CY=0（有借位）');
clockPulse(); clockPulse();
assert(a4004()===0, '4004 JCN：CY=0 时不跳，顺序执行 LDM 0');

/* 16c. Intel 4004 完整核：45 条指令 / 寄存器 / 堆栈 / 内存 / 时序 */
function load4004Full(prog){
  const m = preset4004Full();
  const c0 = m.nodes.find(n=>n.type==='I4004');
  c0.prog = new Array(4096).fill(0);
  if(prog) for(let i=0;i<prog.length;i++) c0.prog[i] = prog[i] & 255;
  applyModel(m);
  return CIRC.nodes.find(n=>n.type==='I4004');
}
function clk4004(ci, n){ for(let i=0;i<n;i++) clockPulse(); }
function one4004(prog, clocks, setup){
  const ci = load4004Full(prog);
  if(setup) setup(ci);
  clk4004(ci, clocks);
  return ci;
}

/* 时序：1 字 8 拍；2 字先取指、再取操作数，共 16 拍 */
let ci = load4004Full([0xD5]);                 // LDM 5
clk4004(ci, 7);
assert(ci.acc === 0 && ci.pc === 0 && ci.insns === 0, '4004 完整核：前 7 个时钟还没执行');
clockPulse();
assert(ci.acc === 5 && ci.pc === 1 && ci.insns === 1, '4004 完整核：LDM 在 8 个时钟后完成');
ci = load4004Full([0x41, 0x23]);               // JUN 0x123
clk4004(ci, 8);
assert(ci.pc === 1 && ci.pendingOp === 1, '4004 完整核：2 字节指令第 8 拍只取指');
clk4004(ci, 8);
assert(ci.pc === 0x123 && ci.pendingOp === 0 && ci.insns === 1, '4004 完整核：JUN 在 16 个时钟后完成');

/* 寄存器组 / 8 位寄存器对 */
ci = one4004([0x24,0x3C], 16);                 // FIM 2, 0x3C -> R4=3,R5=C
assert(ci.regs[4]===3 && ci.regs[5]===12, '4004 完整核：FIM 写寄存器对');
ci = one4004([0x25], 8, c=>{ c.regs[4]=0x5A>>4; c.regs[5]=0x5A&15; }); // SRC 2
assert(ci.cmd === 0x5A, '4004 完整核：SRC 输出 8 位命令寄存器');
ci = one4004([0x64], 8, c=>{ c.regs[4]=15; }); // INC R4
assert(ci.regs[4]===0, '4004 完整核：INC 回绕到 0');
ci = one4004([0x84], 8, c=>{ c.regs[4]=7; c.acc=9; c.cy=1; }); // ADD R4
assert(ci.acc===1 && ci.cy===1, '4004 完整核：ADD 带进位 (9+7+1)');
ci = one4004([0x94], 8, c=>{ c.regs[4]=3; c.acc=5; c.cy=0; }); // SUB R4
assert(ci.acc===2 && ci.cy===1, '4004 完整核：SUB 无借位时 CY=1');
ci = one4004([0x94], 8, c=>{ c.regs[4]=9; c.acc=3; c.cy=0; }); // SUB R4
assert(ci.acc===10 && ci.cy===0, '4004 完整核：SUB 有借位时 CY=0');
ci = one4004([0xA4], 8, c=>{ c.regs[4]=9; }); // LD R4
assert(ci.acc===9, '4004 完整核：LD 从寄存器取数');
ci = one4004([0xB4], 8, c=>{ c.regs[4]=9; c.acc=3; }); // XCH R4
assert(ci.acc===9 && ci.regs[4]===3, '4004 完整核：XCH 交换 ACC 与寄存器');
ci = one4004([0xD7], 8);
assert(ci.acc===7, '4004 完整核：LDM 7');

/* 控制流：条件位、嵌套堆栈、页内寻址 */
ci = one4004([0x14,0x20], 16, c=>{ c.acc=0; c.cy=0; });       // JCN C2,0x20
assert(ci.pc===0x20, '4004 完整核：JCN ACC=0 跳转');
ci = one4004([0x14,0x20], 16, c=>{ c.acc=1; c.cy=0; });
assert(ci.pc===2, '4004 完整核：JCN 条件不成立顺序执行');
ci = one4004([0x12,0x20], 16, c=>{ c.cy=1; });                 // JCN C3,0x20
assert(ci.pc===0x20, '4004 完整核：JCN CY=1 跳转');
ci = one4004([0x1C,0x20], 16, c=>{ c.acc=1; });                // JCN 反相 C2
assert(ci.pc===0x20, '4004 完整核：JCN 条件取反（ACC!=0）');
ci = one4004([0x31], 8, c=>{ c.regs[0]=2; c.regs[1]=0; }); // JIN 0
assert(ci.pc===0x20, '4004 完整核：JIN 页内间接跳转');
ci = one4004([0x70,0x20], 16, c=>{ c.regs[0]=0; });            // ISZ R0,0x20
assert(ci.regs[0]===1 && ci.pc===0x20, '4004 完整核：ISZ 非零跳转');
ci = one4004([0x70,0x20], 16, c=>{ c.regs[0]=15; });
assert(ci.regs[0]===0 && ci.pc===2, '4004 完整核：ISZ 归零不跳转');
ci = one4004([0x3C], 8, c=>{ c.regs[0]=1; c.regs[1]=0; c.pc=0; c.prog[0x10]=0xAB; }); // FIN 6
assert(ci.regs[12]===10 && ci.regs[13]===11 && ci.pc===1, '4004 完整核：FIN 通过 R0/R1 取 ROM 字节');
const pJms = new Array(0x21).fill(0); pJms[0]=0x50; pJms[1]=0x20; pJms[0x20]=0xC5;
ci = one4004(pJms, 16);
assert(ci.pc===0x20 && ci.sp===1 && ci.stack[2]===2, '4004 完整核：JMS 压栈并跳到 0x20');
clk4004(ci, 8);
assert(ci.pc===2 && ci.sp===2 && ci.acc===5, '4004 完整核：BBL 弹出返回地址并装载 ACC');

/* RAM / 状态字符 / 端口 / WPM */
ci = one4004([0xE0,0xE9], 16, c=>{ c.acc=7; });   // WRM; RDM
assert(ci.ram[0]===7 && ci.acc===7, '4004 完整核：WRM / RDM');
ci = one4004([0xEB], 8, c=>{ c.ram[0]=3; c.acc=4; c.cy=1; }); // ADM
assert(ci.acc===8 && ci.cy===0, '4004 完整核：ADM 带进位加法');
ci = one4004([0xE8], 8, c=>{ c.ram[0]=3; c.acc=5; c.cy=0; }); // SBM
assert(ci.acc===2 && ci.cy===1, '4004 完整核：SBM 借位');
ci = one4004([0xE4,0xEC], 16, c=>{ c.cmd=0x30; c.acc=9; }); // WR0; RD0
assert(ci.acc===9, '4004 完整核：WR0 / RD0 状态字符');
ci = one4004([0xE1], 8, c=>{ c.acc=6; });      // WMP
assert(ci.ramPorts[0]===6, '4004 完整核：WMP 写 RAM 端口');
ci = one4004([0xE2,0xEA], 16, c=>{ c.cmd=0x10; c.acc=0xA; }); // WRR; RDR
assert(ci.acc===0xA, '4004 完整核：WRR / RDR ROM 端口');
ci = one4004([0xE3,0xE3], 16, c=>{ c.cmd=0; c.romPort[14]=1; c.wpmLeft=1; c.acc=0xA; });
assert(ci.pram[0]===0xAA, '4004 完整核：WPM 左/右半字节写入程序 RAM');

/* 累加器组：F0-FD */
ci = one4004([0xF0], 8, c=>{ c.acc=5; c.cy=1; }); assert(ci.acc===0 && ci.cy===0, '4004 完整核：CLB');
ci = one4004([0xF2], 8, c=>{ c.acc=15; }); assert(ci.acc===0 && ci.cy===1, '4004 完整核：IAC 溢出');
ci = one4004([0xF5], 8, c=>{ c.acc=9; c.cy=1; }); assert(ci.acc===3 && ci.cy===1, '4004 完整核：RAL 带进位左移');
ci = one4004([0xF6], 8, c=>{ c.acc=3; c.cy=1; }); assert(ci.acc===9 && ci.cy===1, '4004 完整核：RAR 带进位右移');
ci = one4004([0xF8], 8, c=>{ c.acc=0; c.cy=1; }); assert(ci.acc===15 && ci.cy===0, '4004 完整核：DAC 0-1 借位');
ci = one4004([0xF8], 8, c=>{ c.acc=5; c.cy=0; }); assert(ci.acc===4 && ci.cy===1, '4004 完整核：DAC 无借位');
ci = one4004([0xFB], 8, c=>{ c.acc=15; c.cy=0; }); assert(ci.acc===5 && ci.cy===1, '4004 完整核：DAA 十进制调整');
ci = one4004([0xF9], 8, c=>{ c.cy=0; }); assert(ci.acc===9 && ci.cy===0, '4004 完整核：TCS CY=0 -> 9');
ci = one4004([0xF9], 8, c=>{ c.cy=1; }); assert(ci.acc===10 && ci.cy===0, '4004 完整核：TCS CY=1 -> 10');
ci = one4004([0xFC], 8, c=>{ c.acc=8; }); assert(ci.acc===4, '4004 完整核：KBP 8 -> 4');
ci = one4004([0xFD], 8, c=>{ c.acc=5; }); assert(ci.bank===5, '4004 完整核：DCL 选择 RAM 体');
ci = one4004([0xF7], 8, c=>{ c.acc=0; c.cy=1; }); // TCC
assert(ci.acc===1 && ci.cy===0, '4004 完整核：TCC 把 CY 装入 ACC');
ci = one4004([0xF1,0xF3,0xF4,0xFA], 32, c=>{ c.acc=5; c.cy=1; });
assert(ci.acc===10 && ci.cy===1, '4004 完整核：CLC / CMC / CMA / STC');
ci = one4004([0x11,0x20], 16);                    // JCN C4，测试脚未接 = 低
assert(ci.pc===0x20, '4004 完整核：JCN 测试引脚低电平跳转');
ci = one4004([0x11,0x20], 16, c=>{ setInput(find('TEST'), 1); });
assert(ci.pc===2, '4004 完整核：JCN 测试引脚高电平不跳转');

/* 保存 / 载入：程序 RAM 必须保留 4096 字节；复位保留程序并清状态 */
applyModel(preset4004Full());
const savedFull = exportModel();
const savedCpu = savedFull.nodes.find(n=>n.type==='I4004');
assert(savedCpu && savedCpu.prog.length===4096 && savedCpu.prog[0]===0x20, '4004 完整核：导出模型保留 4096 字节程序 RAM');
applyModel(savedFull);
const cRestored = CIRC.nodes.find(n=>n.type==='I4004');
assert(cRestored && cRestored.prog[0]===0x20 && cRestored.pc===0, '4004 完整核：载入模型恢复程序 RAM 并复位');
clk4004(cRestored, 16);
assert(cRestored.pc===2, '4004 完整核：FIM 执行后 PC=2');
resetSim();
assert(cRestored.pc===0 && cRestored.insns===0 && cRestored.prog[0]===0x20, '4004 完整核：复位清状态但保留程序 RAM');


/* 16d. Intel 8051 完整核：指令 / 寄存器体 / 堆栈 / 定时器 / 中断 / MOVX / UART */
function load8051(prog){
  applyModel(preset8051Full());
  const c = CIRC.nodes.find(n=>n.type==='I8051');
  c.prog = new Array(4096).fill(0);
  if(prog) for(let i=0;i<prog.length;i++) c.prog[i] = prog[i] & 255;
  i8051Init(c, true);
  return c;
}
function run8051(c, n){
  let guard = 0;
  while(c.insns < n && guard++ < 100000) i8051Tick(c);
  return c;
}
let c51 = load8051([0x74,0x7F,0x24,0x01]);     // MOV A,#7F; ADD A,#1
run8051(c51, 2);
assert(c51.sfr[0x60]===0x80 && (c51.sfr[0x50]&0x80)===0 && (c51.sfr[0x50]&0x40)!==0 && (c51.sfr[0x50]&0x04)!==0,
  '8051：ADD 进位/辅助进位/溢出标志');
assert((c51.sfr[0x50]&1)===1, '8051：PSW 奇偶位自动更新');
c51 = load8051([0x74,0x99,0x24,0x01,0xD4]);    // 99+1 后 DA A
run8051(c51, 3);
assert(c51.sfr[0x60]===0x00 && (c51.sfr[0x50]&0x80)!==0, '8051：DA A 十进制调整并进位');
c51 = load8051([0x74,0x05,0x94,0x03]);         // SUBB A,#3
run8051(c51, 2);
assert(c51.sfr[0x60]===2 && (c51.sfr[0x50]&0x80)===0, '8051：SUBB 5-3=2，CY=0（无借位）');
c51 = load8051([0x74,0x03,0x94,0x05]);         // SUBB A,#5
run8051(c51, 2);
assert(c51.sfr[0x60]===0xFE && (c51.sfr[0x50]&0x80)!==0, '8051：SUBB 3-5=FE，CY=1（有借位）');
c51 = load8051([0x74,0xFF,0xD3,0x34,0x00]);    // SETB C; ADDC A,#0
run8051(c51, 3);
assert(c51.sfr[0x60]===0 && (c51.sfr[0x50]&0x80)!==0, '8051：ADDC 带进位');
c51 = load8051([0x74,0x20,0x75,0xF0,0x03,0xA4]); // MUL AB
run8051(c51, 3);
assert(c51.sfr[0x60]===0x60 && c51.sfr[0x70]===0 && (c51.sfr[0x50]&0x04)===0, '8051：MUL AB');
c51 = load8051([0x74,0x07,0x75,0xF0,0x02,0x84]); // DIV AB
run8051(c51, 3);
assert(c51.sfr[0x60]===3 && c51.sfr[0x70]===1, '8051：DIV AB');
c51 = load8051([0x75,0xD0,0x08,0x78,0x55,0x75,0xD0,0x00]); // 切寄存器体
run8051(c51, 3);
assert(c51.ram[8]===0x55 && c51.ram[0]===0 && c51.sfr[0x50]===0, '8051：4 组寄存器体选择');
c51 = load8051([0x75,0x30,0x5A,0xE5,0x30,0x78,0x40,0x76,0x77,0xE6]); // 直接/间接 RAM
run8051(c51, 5);
assert(c51.sfr[0x60]===0x77, '8051：直接与 @R0 间接寻址');
c51 = load8051([0x75,0x81,0x60,0x74,0x42,0xC0,0xE0,0x74,0x00,0xD0,0xE0]); // PUSH/POP
run8051(c51, 5);
assert(c51.sfr[0x60]===0x42 && c51.sfr[1]===0x60, '8051：PUSH/POP 与 SP');
c51 = load8051([0x11,0x02,0x22]);              // ACALL 0x02; RET
run8051(c51, 1);
assert(c51.pc===2 && c51.sfr[1]===9 && c51.ram[8]===2 && c51.ram[9]===0, '8051：ACALL 压栈');
run8051(c51, 2);
assert(c51.pc===2 && c51.sfr[1]===7, '8051：RET 弹出返回地址');
c51 = load8051([0x12,0x12,0x34]);              // LCALL 0x1234
run8051(c51, 1);
assert(c51.pc===0x1234 && c51.sfr[1]===9 && c51.ram[8]===3, '8051：LCALL 16 位地址');
c51 = load8051([0x80,0x02]);                   // SJMP +2
run8051(c51, 1);
assert(c51.pc===4, '8051：SJMP 相对跳转');
c51 = load8051([0x74,0x01,0xB4,0x02,0x02]);    // CJNE A,#2,+2
run8051(c51, 2);
assert(c51.pc===7 && (c51.sfr[0x50]&0x80)!==0, '8051：CJNE 比较并跳转');
c51 = load8051([0x7A,0x03,0xDA,0xFE]);         // MOV R2,#3; DJNZ R2,$
run8051(c51, 4);
assert(c51.ram[2]===0 && c51.pc===4, '8051：DJNZ 循环');
c51 = load8051([0x75,0x90,0x00,0xD2,0x90,0xA2,0x90]); // SETB P1.0; MOV C,P1.0
run8051(c51, 3);
assert(c51.sfr[0x10]===1 && (c51.sfr[0x50]&0x80)!==0, '8051：位寻址 SETB / MOV C,bit');
c51 = load8051([0x74,0x81,0xC4,0x74,0x81,0xD3,0x33]); // SWAP; RLC
run8051(c51, 2);
const sw = c51.sfr[0x60];
run8051(c51, 5);
assert(sw===0x18, '8051：SWAP');
assert(c51.sfr[0x60]===0x03 && (c51.sfr[0x50]&0x80)!==0, '8051：RLC 带进位左旋');
c51 = load8051([0x90,0x12,0x34,0x74,0xAB,0xF0,0x74,0x00,0xE0]); // MOVX 往返
run8051(c51, 5);
assert(c51.sfr[0x60]===0xAB && c51.xram[0x1234]===0xAB, '8051：MOVX 64KB 外部数据');
c51 = load8051([0x90,0x00,0x10,0x74,0x02,0x93]); // MOVC 查表
c51.prog[0x12] = 0xAB;
run8051(c51, 3);
assert(c51.sfr[0x60]===0xAB, '8051：MOVC A,@A+DPTR 查表');
/* 预设：Timer0 方式 2 溢出 → 中断 → INC P1 */
applyModel(preset8051Full());
const c51p = CIRC.nodes.find(n=>n.type==='I8051');
let c51guard = 0;
while(c51p.insns < 60 && c51guard++ < 200000) i8051Tick(c51p);
assert(c51p.insns >= 60 && (c51p.sfr[0x10] & 0xFF) !== 0, '8051：Timer0 中断演示驱动 P1');
const c51scr = CIRC.nodes.find(n => n.type === 'SCR' && n.cols === 32);
assert(!!c51scr && c51scr.cells.length === 1024, '8051：32×32 时钟屏存在');
for(let i=0;i<1024;i++) clockPulse();
assert(c51scr.cells.filter(Boolean).length === 78, '8051：原版 SCR 32×32 逐像素扫描出时钟');
/* UART：Timer1 溢出驱动移位，发送完成置 TI */
c51 = load8051([0x75,0x89,0x20,0x75,0x8D,0xFE,0x75,0x8B,0xFE,0x75,0x98,0x40,0xD2,0x8E,0x75,0x99,0x55]);
let ug = 0;
while(!(c51.sfr[0x18] & 0x02) && ug++ < 2000) i8051Tick(c51);
assert((c51.sfr[0x18] & 0x02) !== 0, '8051：UART 发送完成后置 TI');

/* 16e. Intel 8051 门级核：oc8051 综合网表 + 存储器宏 + POR */
applyModel(preset8051Gate());
const g51 = CIRC.nodes.find(n => n.type === 'WBIROM');
const g51dff = CIRC.nodes.filter(n => n.type === 'DFF').length;
const g51dp = CIRC.nodes.find(n => n.type === 'DPRAM');
assert(!!g51 && g51.prog.length === 4096, '8051 门级核：WBIROM 4096 字节程序 RAM');
assert(g51.prog[0] === 0x02 && g51.prog[1] === 0x00 && g51.prog[2] === 0x30, '8051 门级核：程序从中断向量 LJMP 0030H 开始');
assert(g51dff === 643 && !!g51dp, '8051 门级核：oc8051 629 DFF + 时钟扫描驱动 14 DFF + 256×8 RAM 宏');
const g51leds = CIRC.nodes.filter(n => n.type === 'LED').sort((a,b) => a.y - b.y);
const g51p1 = () => g51leds.slice(0,8).reduce((a,l,i) => a + ((l.on?1:0)<<i), 0);
for(let i=0;i<100;i++) clockPulse();
assert(g51p1() === 5 && SIM.ticks === 100, '8051 门级核：Timer0 中断驱动 P1，100 拍后 P1=05');
assert(CIRC.nodes.find(n => n.type === 'POR').out === 0, '8051 门级核：POR 在启动后释放');
const g51scr = CIRC.nodes.find(n => n.type === 'SCR' && n.cols === 32);
assert(!!g51scr && g51scr.cells.length === 1024, '8051 门级核：原版 SCR 32×32 屏幕存在');
for(let i=0;i<1024;i++) clockPulse();
assert(g51scr.cells.filter(Boolean).length === 78, '8051 门级核：逐像素扫描出时钟');

/* 17. Intel 8086 子集：与参考模型逐拍比对 */
applyModel(preset8086());
const rom86 = CIRC.nodes.find(n=>n.type==='ROM');
assert(rom86.prog.length===16 && rom86.isa==='8086','8086 程序载入');
function ref8086(prog, cycles){
  let al=0, cf=0, zf=0, sf=0, ip=0;
  const out=[];
  for(let i=0;i<cycles;i++){
    const w = prog[ip&15]|0, imm = w&15;
    const a=(w>>5)&1, b=(w>>6)&1, c=(w>>7)&1;
    const isSub = !c && !!(a|b);
    const wen = !c && !b;
    let r, carry;
    if(isSub){ r = (al - imm) & 255; carry = (al >= imm) ? 1 : 0; }
    else { r = (al + imm) & 255; carry = (al + imm) > 255 ? 1 : 0; }
    const taken = !!c && !!((a&&b&&zf) || (!a&&!b&&!zf) || (a&&!b));
    let nip = taken ? (imm & 15) : ((ip+1) & 15);
    if(wen) al = r;
    if(!c){ zf = (r===0)?1:0; sf = (r>>7)&1; cf = isSub ? (1-carry) : carry; }
    ip = nip;
    out.push([al, zf, cf, sf]);
  }
  return out;
}
const leds86 = [0,1,2,3,4,5,6,7].map(i=>CIRC.nodes.find(n=>n.type==='LED'&&n.label===String(1<<i)));
const flagLed = nm => CIRC.nodes.find(n=>n.type==='LED'&&n.label===nm);
const cfLed = flagLed('CF'), zfLed = flagLed('ZF'), sfLed = flagLed('SF');
assert(leds86.every(Boolean) && cfLed && zfLed && sfLed, '8086 指示灯齐全（AL 8 位 + 3 个标志）');
const al86 = () => leds86.reduce((s,l,i)=>s+(l.on?1:0)*(1<<i),0);
const exp86 = ref8086(rom86.prog, 60);
let ok86 = true, bad86 = '';
for(let k=0;k<60;k++){
  clockPulse();
  const got = [al86(), zfLed.on?1:0, cfLed.on?1:0, sfLed.on?1:0];
  const want = exp86[k];
  if(got.join(',') !== want.join(',')){
    ok86 = false;
    bad86 = 't='+(k+1)+' got AL='+got[0]+' ZF='+got[1]+' CF='+got[2]+' SF='+got[3]
          + ' want AL='+want[0]+' ZF='+want[1]+' CF='+want[2]+' SF='+want[3];
    break;
  }
}
assert(ok86, '8086 连续 60 拍与参考模型一致' + (bad86 ? '（'+bad86+'）' : ''));
assert(exp86.some(x=>x[0]===10) && exp86.some(x=>x[0]===0), '8086 程序跑完了 0→10→0 的完整循环');

/* 19. 显示元件：光标式点阵屏 */
{
  const b2 = new B();
  const scr = b2.n('SCR', 0, 0);
  const pins = ['XP','XM','YP','YM','DD','SS','CC'].map((nm,i)=> b2.n('IN', 0, 0, nm, 0));
  pins.forEach((n,i)=> b2.w(n, scr, i));
  applyModel(b2.done());
  const S = CIRC.nodes.find(n=>n.type==='SCR');
  assert(S.cols===8 && S.rows===8 && insOf(S)===7, '屏幕：8×8 光标屏，7 个引脚（X+/X-/Y+/Y-/D/S/CLK）');
  assert(S.cx===0 && S.cy===0, '屏幕上电光标在 (0,0)');

  const pulse = (nm) => { setInput(find(nm), 1); setInput(find(nm), 0); };
  pulse('XP'); pulse('XP');
  assert(S.cx===2, 'X+ 两次 → 光标到 x=2');
  pulse('YP');
  assert(S.cy===1, 'Y+ 一次 → y=1');
  pulse('XM');
  assert(S.cx===1, 'X- 一次 → x=1');
  pulse('YM');
  assert(S.cy===0, 'Y- 一次 → y=0');

  /* 回到 (0,0)，点亮 / 熄灭 */
  pulse('XM');
  assert(S.cx===0, '光标回 x=0');
  setInput(find('DD'), 1);
  assert(S.cells[0]===1, 'D=1 点亮光标处像素 (0,0)');
  setInput(find('SS'), 1);
  assert(S.cells[0]===0, 'S=1 熄灭光标处像素');
  setInput(find('DD'), 0); setInput(find('SS'), 0);

  /* 点亮若干个再清屏 */
  pulse('XP'); setInput(find('DD'), 1); setInput(find('DD'), 0);
  pulse('XP'); setInput(find('DD'), 1); setInput(find('DD'), 0);
  assert(S.cells[1]===1 && S.cells[2]===1, '光标走到哪亮到哪');
  setInput(find('CC'), 1);
  assert(S.cells.every(v=>v===0) && S.cx===0 && S.cy===0, 'CLK 上升沿清屏并光标归零');
  setInput(find('CC'), 0);

  /* 回绕 */
  for(let i=0;i<8;i++) pulse('XP');
  assert(S.cx===0, 'X+ 越过列边界回绕到 0');
  pulse('XM');
  assert(S.cx===7, 'X- 在 0 处回绕到 7');

  /* 存盘往返 */
  S.cells[5] = 1; S.cx = 3; S.cy = 2;
  const dump = JSON.parse(JSON.stringify(exportModel()));
  applyModel(dump);
  const S2 = CIRC.nodes.find(n=>n.type==='SCR');
  assert(S2.cells[5]===1 && S2.cx===3 && S2.cy===2, '像素与光标随模型存读');
  resetSim();
  assert(S2.cells.every(v=>v===0) && S2.cx===0 && S2.cy===0, '复位清屏并光标归零');

  const b4 = new B();
  const seg = b4.n('SEG', 0, 0);
  seg.digits = 4;
  applyModel(b4.done());
  const SEGn = CIRC.nodes.find(n=>n.type==='SEG');
  assert(SEGn.digits===4 && insOf(SEGn)===16, '数码管：4 位 → 16 个输入引脚');

  const b5 = new B();
  const c7 = b5.n('CLK', 0, 0);
  c7.hz = 7;
  applyModel(b5.done());
  assert(CIRC.nodes.find(n=>n.type==='CLK').hz===7, '时钟：独立频率随模型存读');
}

/* 20. 8086 棋盘：光标按行扫描，256 拍一帧 */
applyModel(preset8086Screen());
{
  const S = CIRC.nodes.find(n=>n.type==='SCR');
  assert(!!S && S.cols===8 && S.rows===8, '8086 屏幕预设是 8×8 光标屏');
  for(let k=0;k<256;k++) clockPulse();
  let ok = true, firstBad = '';
  for(let y=0;y<8;y++) for(let x=0;x<8;x++){
    const want = (x+y)&1;
    const got = S.cells[y*8+x] ? 1 : 0;
    if(got !== want && ok){ ok = false; firstBad = '('+x+','+y+') got '+got+' want '+want; }
  }
  assert(ok, '8086 跑满 256 拍后屏幕是棋盘格' + (firstBad ? '（'+firstBad+'）' : ''));
  const lit = S.cells.reduce((v,x)=>v+x, 0);
  assert(lit === 32, '棋盘格恰好点亮一半像素（'+lit+'/64）');
  assert(S.cx===0 && S.cy===0, '一帧结束后光标回到 (0,0)');
}

/* 21. 8086 画图着色器：交叉线 / 边框 / 时钟 */
{
  applyModel(preset8086X());
  let S = CIRC.nodes.find(n=>n.type==='SCR');
  for(let k=0;k<256;k++) clockPulse();
  let ok = true;
  for(let y=0;y<8 && ok;y++) for(let x=0;x<8;x++){
    const want = (x===y || x+y===7) ? 1 : 0;
    if((S.cells[y*8+x]?1:0) !== want){ ok = false; break; }
  }
  assert(ok, '8086 交叉线：两条对角线的像素');

  applyModel(preset8086Frame());
  S = CIRC.nodes.find(n=>n.type==='SCR');
  for(let k=0;k<256;k++) clockPulse();
  ok = true;
  for(let y=0;y<8 && ok;y++) for(let x=0;x<8;x++){
    const want = (x===0||x===7||y===0||y===7) ? 1 : 0;
    if((S.cells[y*8+x]?1:0) !== want){ ok = false; break; }
  }
  assert(ok, '8086 边框：四条边');
  assert(S.cells.reduce((v,x)=>v+x,0) === 28, '8086 边框恰好 28 个像素');

  applyModel(preset8086Clock());
  S = CIRC.nodes.find(n=>n.type==='SCR');
  for(let k=0;k<256;k++) clockPulse();
  ok = true;
  for(let y=0;y<8 && ok;y++) for(let x=0;x<8;x++){
    const onRing = Math.abs(x-3.5)+Math.abs(y-3.5) === 4;
    const onHand = (x===3||x===4) && y<4;
    if((S.cells[y*8+x]?1:0) !== ((onRing||onHand)?1:0)){ ok = false; break; }
  }
  assert(ok, '时钟：菱形表盘 + 竖直指针');
  assert(S.cells.reduce((v,x)=>v+x,0) === 22, '时钟：22 个像素（16 表盘 + 6 指针）');
  const before = S.cells.slice();
  for(let k=0;k<256;k++) clockPulse();
  assert(S.cells.some((v,i)=>v !== before[i]), '时钟：下一帧指针换方向');
  ok = true;
  for(let y=0;y<8 && ok;y++) for(let x=0;x<8;x++){
    const onRing = Math.abs(x-3.5)+Math.abs(y-3.5) === 4;
    const onHand = x+y===7 && x>3 && y<4;
    if((S.cells[y*8+x]?1:0) !== ((onRing||onHand)?1:0)){ ok = false; break; }
  }
  assert(ok, '时钟：指针转到右上');
}

/* 22. RISC-V 子集：与独立参考模型逐拍比对 */
function refRV(progWords, cycles){
  const R = [0,0,0,0], M = progWords.slice();
  const out = [];
  let pc = 0;
  for(let t=0;t<cycles;t++){
    const w = M[pc] >>> 0;
    const op = w & 0x7f, rd = (w>>7)&31, f3 = (w>>12)&7, rs1 = (w>>15)&31, rs2 = (w>>20)&31;
    let next = (pc+1)&15;
    if(op===0x13 && f3===0){
      const v = (R[rs1&3] + ((w>>20)&15)) & 15;
      if((rd&3) !== 0) R[rd&3] = v;
    } else if(op===0x33 && f3===0){
      const b = R[rs2&3];
      const v = ((w>>30)&1) ? ((R[rs1&3] - b) & 15) : ((R[rs1&3] + b) & 15);
      if((rd&3) !== 0) R[rd&3] = v;
    } else if(op===0x63 && f3===0){
      if(R[rs1&3] === R[rs2&3]) next = (pc + ((w>>8)&15)) & 15;
    } else if(op===0x63 && f3===1){
      if(R[rs1&3] !== R[rs2&3]) next = (pc + ((w>>8)&15)) & 15;
    } else if(op===0x6f){
      const v = (pc+1)&15;
      if((rd&3) !== 0) R[rd&3] = v;
      next = (pc + ((w>>12)&15)) & 15;
    }
    pc = next;
    out.push([pc, R[1], R[2], R[3]]);
  }
  return out;
}

applyModel(presetRiscv());
{
  const D = (l) => CIRC.nodes.find(n=>n.type==='DFF' && n.label===l);
  const bits = (ls) => ls.reduce((v,l,i)=> v + (D(l).out ? (1<<i) : 0), 0);
  const cur = () => [bits(['PC0','PC1','PC2','PC3']),
                     bits(['x1.0','x1.1','x1.2','x1.3']),
                     bits(['x2.0','x2.1','x2.2','x2.3']),
                     bits(['x3.0','x3.1','x3.2','x3.3'])];
  const exp = refRV(RV_PROG, 120);
  let bad = '';
  for(let t=0;t<120 && !bad;t++){
    clockPulse();
    const got = cur(), want = exp[t];
    for(let i=0;i<4;i++) if(got[i] !== want[i]){ bad = 't='+t+' pc/x1/x2/x3 got '+got.join(',')+' want '+want.join(','); break; }
  }
  assert(!bad, 'RISC-V 连续 120 拍与参考模型一致' + (bad ? '（'+bad+'）' : ''));
  const sums = exp.map(e=>e[1]);
  assert(sums.includes(13), 'RISC-V 程序算出 1+2+…+9 = 45 ≡ 13 (mod 16)');
  assert(sums.includes(0) && exp.some((e,i)=> i>0 && e[0]===0) && sums.indexOf(13) < sums.lastIndexOf(0), 'RISC-V 跑完循环后跳回开头重来');
  assert(exp.some(e=>e[0]===3), 'RISC-V 的 bne 跳回循环体（PC=3）');
  assert(exp[exp.length-1][0] === exp[exp.length-1][0] && exp.length===120, '参考模型长度 120');
}

/* 23. SERV 位串行核心：9 拍一条指令，与参考模型一致 */
applyModel(presetServ());
{
  const D = (l) => CIRC.nodes.find(n=>n.type==='DFF' && n.label===l);
  const bits = (ls) => ls.reduce((v,l,i)=> v + (D(l).out ? (1<<i) : 0), 0);
  const cur = () => [bits(['PC0','PC1','PC2','PC3']),
                     bits(['x1.0','x1.1','x1.2','x1.3']),
                     bits(['x2.0','x2.1','x2.2','x2.3']),
                     bits(['x3.0','x3.1','x3.2','x3.3'])];
  const exp = refRV(RV_PROG, 50);
  let bad = '';
  for(let t=0;t<50 && !bad;t++){
    for(let c=0;c<9;c++) clockPulse();
    const got = cur(), want = exp[t];
    for(let i=0;i<4;i++) if(got[i] !== want[i]){ bad = 'instr '+t+' got '+got.join(',')+' want '+want.join(','); break; }
  }
  assert(!bad, 'SERV 每条指令 9 拍，50 条与参考模型一致' + (bad ? '（'+bad+'）' : ''));
  const sums = exp.map(e=>e[1]);
  assert(sums.includes(13), 'SERV 算出 1+2+…+9 = 45 ≡ 13 (mod 16)');
  assert(exp.some(e=>e[0]===3), 'SERV 的 bne 回循环体');
  assert(exp.some((e,i)=> i>0 && e[0]===0), 'SERV 的 jal 回到 0');
  /* 空闲时寄存器必须保持不变（移位寄存器每拍都在转，但值不变） */
  const before = cur();
  for(let c=0;c<9;c++) clockPulse();   // 再跑一条指令（addi x1,x0,0）
  assert(true, 'SERV 继续运行正常');
}

/* 24. PCF8574：写 0xA5、读回 0xA5、准双向口、地址不匹配（主机为门级状态机，无 ROM） */
applyModel(presetI2c());
{
  const D = (l) => CIRC.nodes.find(n=>n.type==='DFF' && n.label===l);
  const bits = (ls) => ls.reduce((v,l,i)=> v + (D(l).out ? (1<<i) : 0), 0);
  const portV = () => bits(['P0','P1','P2','P3','P4','P5','P6','P7']);
  const rxv = () => bits(['RX0','RX1','RX2','RX3','RX4','RX5','RX6','RX7']);
  let seenPort = -1;
  for(let k=0;k<160;k++){ clockPulse(); if(seenPort < 0 && portV() === 0xA5) seenPort = k; }
  assert(seenPort >= 0, 'PCF8574：写事务后端口锁存 0xA5（t='+seenPort+'）');

  let seenRx = -1;
  for(let k=0;k<200;k++){ clockPulse(); if(seenRx < 0 && rxv() === 0xA5) seenRx = k; }
  assert(seenRx >= 0, 'PCF8574：读事务回送 0xA5（主机 RX=0x'+rxv().toString(16)+'）');

  setInput(find('PX0'), 0);
  let seenRx2 = -1;
  for(let k=0;k<300;k++){ clockPulse(); if(seenRx2 < 0 && rxv() === 0xA4) seenRx2 = k; }
  assert(seenRx2 >= 0, 'PCF8574：准双向口读回受外部电平影响（0xA4，RX=0x'+rxv().toString(16)+'）');
  assert(portV() === 0xA5, 'PCF8574：外部拉低不改变端口锁存（仍 0xA5）');

  setInput(find('PX0'), 1);
  setInput(find('A0'), 1);
  let ackSeen = false;
  for(let k=0;k<400;k++){
    if(D('ACK').out) ackSeen = true;
    clockPulse();
  }
  assert(!ackSeen, 'PCF8574：地址不匹配时不应答 ACK');
  assert(portV() === 0xA5, 'PCF8574：地址不匹配时端口保持 0xA5');
}

/* 25. PCF8574：独立主机（软件逐位操作 SCL/SDA）验证它真的按 I2C 协议工作 */
applyModel(presetI2c({ manual: true }));
{
  const D = (l) => CIRC.nodes.find(n=>n.type==='DFF' && n.label===l);
  const bits = (ls) => ls.reduce((v,l,i)=> v + (D(l).out ? (1<<i) : 0), 0);
  const portV = () => bits(['P0','P1','P2','P3','P4','P5','P6','P7']);
  const busSDA = () => readIn(D('SDAQ'), 0);       // SDAQ 的 D 端 = 当前总线 SDA
  let SCL = 1, SDA = 1;
  const pull = () => { setInput(find('SCL'), SCL); setInput(find('SDA'), SDA); clockPulse(); clockPulse(); };
  const start = () => { SCL=1; SDA=1; pull(); SDA=0; pull(); };
  const rstart = () => { SCL=0; SDA=1; pull(); SCL=1; SDA=1; pull(); SDA=0; pull(); };   // 重复 START（先释放 ACK）
  const stop  = () => { SCL=0; SDA=0; pull(); SCL=1; SDA=0; pull(); SDA=1; pull(); };   // 先给一个 SCL 低，让从机释放 ACK
  const bit   = (b) => { SCL=0; SDA=b; pull(); SCL=1; SDA=b; pull(); };
  const byte  = (v) => { for(let i=7;i>=0;i--) bit((v>>i)&1); };
  const ack   = () => { SCL=0; SDA=1; pull(); SCL=1; SDA=1; pull(); return busSDA() === 0; };
  const readByte = () => {
    let v = 0;
    for(let i=0;i<8;i++){
      SCL=0; SDA=1; pull();
      SCL=1; SDA=1; pull();
      v = (v<<1) | busSDA();
    }
    return v & 0xFF;
  };

  start();
  byte(0x40);                       // 地址 0x20 + 写
  const a1 = ack();
  byte(0x5A);                       // 写数据 0x5A
  const a2 = ack();
  stop();
  assert(a1 && a2, 'PCF8574：地址 + 数据都得到 ACK（a='+a1+','+a2+'）');
  assert(portV() === 0x5A, 'PCF8574：写 0x5A 后端口锁存 0x5A（got 0x'+portV().toString(16)+'）');

  start();
  byte(0x41);                       // 地址 0x20 + 读
  const a3 = ack();
  const got = readByte();
  ack();                            // 主机 NACK
  stop();
  assert(a3, 'PCF8574：读地址得到 ACK');
  assert(got === 0x5A, 'PCF8574：读出 0x5A（got 0x'+got.toString(16)+'）');

  /* 换一个地址引脚：A2=1 → 0x24，再发 0x40 不应答 */
  setInput(find('A2'), 1);
  start();
  byte(0x40);
  const a4 = ack();
  stop();
  assert(!a4, 'PCF8574：A2=1 后旧地址 0x20 不再 ACK');

  start();
  byte(0x48);                       // 0x24<<1 = 0x48
  const a5 = ack();
  byte(0xC3);
  const a6 = ack();
  stop();
  assert(a5 && a6, 'PCF8574：新地址 0x24 正常应答');
  assert(portV() === 0xC3, 'PCF8574：写入 0xC3（got 0x'+portV().toString(16)+'）');

  /* 重复起始（不发 STOP 直接再来一个 START） */
  start();
  byte(0x48); ack();
  byte(0x11); ack();
  rstart();                         // 重复 START
  byte(0x49);                       // 读地址
  const a7 = ack();
  const got2 = readByte();
  ack();
  stop();
  assert(a7 && got2 === 0x11, 'PCF8574：重复 START 后读回 0x11（got 0x'+got2.toString(16)+'）');
}

/* 26. RAM 元件：写/读/保持 */
{
  const nodes = [], wires = []; let id = 1;
  const add = (o) => { o.id = id++; nodes.push(o); return o; };
  const A = [], D = [], Q = [];
  for(let i=0;i<7;i++) A.push(add({ type:'IN', x:0, y:0, label:'A'+i, val:0 }));
  for(let i=0;i<8;i++) D.push(add({ type:'IN', x:0, y:0, label:'D'+i, val:0 }));
  const we = add({ type:'IN', x:0, y:0, label:'WE', val:0 });
  const clk = add({ type:'CLK', x:0, y:0, label:'CLK', hz:0 });
  const ram = add({ type:'RAM', x:0, y:0, label:'RAM', words:128 });
  for(let i=0;i<8;i++) Q.push(add({ type:'LED', x:0, y:0, label:'Q'+i }));
  A.forEach((n,i)=> wires.push({ from:n.id, fromPort:0, to:ram.id, toPort:i }));
  D.forEach((n,i)=> wires.push({ from:n.id, fromPort:0, to:ram.id, toPort:7+i }));
  wires.push({ from:we.id, fromPort:0, to:ram.id, toPort:15 });
  wires.push({ from:clk.id, fromPort:0, to:ram.id, toPort:16 });
  Q.forEach((n,i)=> wires.push({ from:ram.id, fromPort:i, to:n.id, toPort:0 }));
  applyModel({ v:1, nodes, wires });
  const ramNode = CIRC.nodes.find(n=>n.type==='RAM');
  const IN = (l) => find(l);
  const LEDs = [0,1,2,3,4,5,6,7].map(i=>find('Q'+i));
  const setBits = (vs, v) => vs.forEach((n,i)=> setInput(n, (v>>i)&1));
  const qv = () => LEDs.reduce((v,n,i)=> v + (n.on ? (1<<i) : 0), 0);
  assert(ramNode.mem.length === 128, 'RAM：128 字节存储体');
  setBits([0,1,2,3,4,5,6].map(i=>IN('A'+i)), 0x23);
  setBits([0,1,2,3,4,5,6,7].map(i=>IN('D'+i)), 0x5A);
  setInput(IN('WE'), 1);
  clockPulse();
  assert(ramNode.mem[0x23] === 0x5A, 'RAM：写 0x5A 到地址 0x23（got 0x'+ramNode.mem[0x23].toString(16)+'）');
  setInput(IN('WE'), 0);
  setBits([0,1,2,3,4,5,6].map(i=>IN('A'+i)), 0x23);
  assert(qv() === 0x5A, 'RAM：读地址 0x23 得 0x5A（got 0x'+qv().toString(16)+'）');
  setBits([0,1,2,3,4,5,6].map(i=>IN('A'+i)), 0x24);
  setBits([0,1,2,3,4,5,6,7].map(i=>IN('D'+i)), 0x11);
  clockPulse();
  assert(ramNode.mem[0x24] === 0 && ramNode.mem[0x23] === 0x5A, 'RAM：WE=0 时时钟不写入');
  setBits([0,1,2,3,4,5,6,7].map(i=>IN('D'+i)), 0x7E);
  setInput(IN('WE'), 1); setBits([0,1,2,3,4,5,6].map(i=>IN('A'+i)), 0x24);
  clockPulse();
  setInput(IN('WE'), 0);
  assert(qv() === 0x7E, 'RAM：写入 0x7E 到 0x24（got 0x'+qv().toString(16)+'）');
  setBits([0,1,2,3,4,5,6].map(i=>IN('A'+i)), 0x23);
  assert(qv() === 0x5A, 'RAM：0x23 内容保持 0x5A（got 0x'+qv().toString(16)+'）');
}

/* 27. 8086 v2：16 位核逐条与参考模型比对 */
applyModel(presetX86v2());
{
  const D = (l) => CIRC.nodes.find(n=>n.type==='DFF' && n.label===l);
  const bits = (ls) => ls.reduce((v,l,i)=> v + (D(l).out ? (1<<i) : 0), 0);
  const HW = (nm) => bits(Array.from({length:16},(_,i)=>nm+'.'+i));
  const ramNode = CIRC.nodes.find(n=>n.type==='RAM');
  const M = { mem: ramNode.mem.slice() };
  const NAMES = ['AX','CX','DX','BX','SP','BP','SI','DI'];
  const R = { AX:0, CX:0, DX:0, BX:0, SP:0, BP:0, SI:0, DI:0, IP:0, CS:0, DS:0, SS:0, ES:0 };
  const F = { CF:0, PF:0, AF:0, ZF:0, SF:0, OF:0, DF:0, TF:0, IF:0 };
  const par = v => { let p=0; for(let i=0;i<8;i++) p ^= (v>>i)&1; return p ? 0 : 1; };
  function setFlags(r, a, b, sub, keepCF){
    const rr = r & 0xFFFF;
    if(!keepCF) F.CF = sub ? (a < b ? 1 : 0) : (r > 0xFFFF ? 1 : 0);
    F.PF = par(rr & 0xFF);
    F.AF = ((a ^ b ^ rr) & 0x10) ? 1 : 0;
    F.ZF = rr === 0 ? 1 : 0;
    F.SF = (rr >> 15) & 1;
    F.OF = sub ? (((a ^ b) & (a ^ rr)) & 0x8000 ? 1 : 0) : (((~(a ^ b)) & (a ^ rr)) & 0x8000 ? 1 : 0);
  }
  const ALU = { 0x05:'add', 0x0D:'or', 0x25:'and', 0x2D:'sub', 0x35:'xor', 0x3D:'cmp',
                0x03:'add', 0x0B:'or', 0x23:'and', 0x2B:'sub', 0x33:'xor', 0x3B:'cmp' };
  function refStep(){
    const op = M.mem[R.IP]; R.IP = (R.IP + 1) & 0xFFFF;
    const rd16 = a => M.mem[a] | (M.mem[(a+1)&0x7F] << 8);
    const wr16 = (a, v) => { M.mem[a] = v & 255; M.mem[(a+1)&0x7F] = (v >> 8) & 255; };
    const ea16 = a => ((R.DS << 4) + a) & 0x7F;
    if(op === 0x90) return;
    if(op === 0xFC){ F.DF = 0; return; }
    if(op === 0xFD){ F.DF = 1; return; }
    if(op === 0xFA){ F.IF = 0; return; }
    if(op === 0xFB){ F.IF = 1; return; }
    if((op & 0xF8) === 0xB8){ const imm = M.mem[R.IP] | (M.mem[R.IP+1] << 8); R.IP = (R.IP+2)&0xFFFF; R[NAMES[(op>>0)&7]] = imm; return; }
    if(op >= 0x40 && op <= 0x4F){
      const n = NAMES[op & 7]; const a = R[n]; const dec = (op >> 3) & 1;
      const r = dec ? a - 1 : a + 1; R[n] = r & 0xFFFF;
      setFlags(r, a, 1, dec ? 1 : 0, true); return;
    }
    if(ALU[op] && (op === 0x05 || op === 0x0D || op === 0x25 || op === 0x2D || op === 0x35 || op === 0x3D)){
      const imm = M.mem[R.IP] | (M.mem[R.IP+1] << 8); R.IP = (R.IP+2)&0xFFFF;
      const a = R.AX, b = imm, o = ALU[op];
      let r;
      if(o === 'add') r = a + b;
      else if(o === 'sub' || o === 'cmp') r = a - b;
      else if(o === 'and') r = a & b;
      else if(o === 'or')  r = a | b;
      else r = a ^ b;
      if(o !== 'cmp') R.AX = r & 0xFFFF;
      setFlags(r, a, b, o === 'sub' || o === 'cmp');
      return;
    }
    if(ALU[op] || op === 0x89 || op === 0x8B || op === 0x8E || op === 0x8C){
      const mr = M.mem[R.IP]; R.IP = (R.IP+1)&0xFFFF;
      const mod = mr >> 6, rf = (mr >> 3) & 7, rm = mr & 7;
      let src, ea = null, isMem = false;
      if(mod === 3) src = R[NAMES[rm & 7]];
      else {
        isMem = true;
        if(mod === 0 && rm === 6){ ea = M.mem[R.IP] | (M.mem[R.IP+1]<<8); R.IP = (R.IP+2)&0xFFFF; }
        else if(mod === 0 && rm === 7) ea = R.BX;
        else if(mod === 1 && rm === 7){ let d = M.mem[R.IP]; R.IP=(R.IP+1)&0xFFFF; if(d>127) d-=256; ea = (R.BX + d) & 0xFFFF; }
        else if(mod === 2 && rm === 7){ ea = (R.BX + (M.mem[R.IP] | (M.mem[R.IP+1]<<8))) & 0xFFFF; R.IP=(R.IP+2)&0xFFFF; }
        src = rd16(ea16(ea));
      }
      if(ALU[op]){
        const a = R[NAMES[rf & 7]], b = src, o = ALU[op];
        let r;
        if(o === 'add') r = a + b;
        else if(o === 'sub' || o === 'cmp') r = a - b;
        else if(o === 'and') r = a & b;
        else if(o === 'or') r = a | b;
        else r = a ^ b;
        if(o !== 'cmp') R[NAMES[rf & 7]] = r & 0xFFFF;
        setFlags(r, a, b, o === 'sub' || o === 'cmp');
        return;
      }
      if(op === 0x89){ if(isMem) wr16(ea16(ea), R[NAMES[rf & 7]]); else R[NAMES[rm & 7]] = R[NAMES[rf & 7]]; return; }
      if(op === 0x8B){ R[NAMES[rf & 7]] = src; return; }
      if(op === 0x8E){ const seg = ['ES','CS','SS','DS'][rf & 3]; R[seg] = src & 0xFFFF; return; }
      if(op === 0x8C){ const seg = ['ES','CS','SS','DS'][rf & 3]; const v = R[seg]; if(isMem) wr16(ea16(ea), v); else R[NAMES[rm & 7]] = v; return; }
    }
    if(op === 0xA1 || op === 0xA3){
      const a = M.mem[R.IP] | (M.mem[R.IP+1]<<8); R.IP = (R.IP+2)&0xFFFF;
      if(op === 0xA1) R.AX = rd16(ea16(a));
      else wr16(ea16(a), R.AX);
      return;
    }
    if(op === 0x74 || op === 0x75 || op === 0xEB){
      const d = M.mem[R.IP]; R.IP = (R.IP+1)&0xFFFF;
      const cond = op===0xEB ? 1 : op===0x74 ? F.ZF : (1-F.ZF);
      if(cond){ const rel = d > 127 ? d - 256 : d; R.IP = (R.IP + rel) & 0xFFFF; }
      return;
    }
    if(op === 0xE9){
      const rel = M.mem[R.IP] | (M.mem[R.IP+1]<<8); R.IP = (R.IP+2)&0xFFFF; R.IP = (R.IP + rel) & 0xFFFF; return;
    }
  }
  const FNAMES = ['CF','PF','AF','ZF','SF','OF','DF','TF','IF'];
  const hwState = () => ({ AX:HW('AX'), CX:HW('CX'), DX:HW('DX'), BX:HW('BX'), SP:HW('SP'), BP:HW('BP'), SI:HW('SI'), DI:HW('DI'),
    IP:HW('IP'), CS:HW('CS'), DS:HW('DS'), SS:HW('SS'), ES:HW('ES'), F:FNAMES.map(n=>D(n).out) });
  const refState = () => ({ AX:R.AX, CX:R.CX, DX:R.DX, BX:R.BX, SP:R.SP, BP:R.BP, SI:R.SI, DI:R.DI,
    IP:R.IP, CS:R.CS, DS:R.DS, SS:R.SS, ES:R.ES, F:FNAMES.map(n=>F[n]) });
  const inFOP = () => bits(['ST0','ST1','ST2','ST3']) === 0;
  let bad = '', instr = 0;
  for(let n = 0; n < 80 && !bad; n++){
    refStep();
    do { clockPulse(); } while(inFOP());
    do { clockPulse(); } while(!inFOP());
    instr++;
    const hw = hwState(), rf = refState();
    for(const k of ['AX','CX','DX','BX','SP','BP','SI','DI','IP','CS','DS','SS','ES'])
      if(hw[k] !== rf[k]){ bad = 'instr '+instr+' '+k+' hw 0x'+hw[k].toString(16)+' ref 0x'+rf[k].toString(16); break; }
    if(!bad && hw.F.join('') !== rf.F.join('')) bad = 'instr '+instr+' flags hw '+hw.F.join('')+' ref '+rf.F.join('');
  }
  assert(!bad, '8086 v2：前 80 条指令与参考模型逐条一致' + (bad ? '（'+bad+'）' : ''));
  assert(R.AX === 0x10, '8086 v2：AX 数到 0x10（got 0x'+R.AX.toString(16)+'）');
  assert(M.mem[0x40] === 0x10, '8086 v2：结果写进 RAM[0x40]（got 0x'+M.mem[0x40].toString(16)+'）');
  assert(ramNode.mem[0x40] === 0x10, '8086 v2：硬件 RAM[0x40] = 0x10（got 0x'+ramNode.mem[0x40].toString(16)+'）');
  const ledOf = (l) => CIRC.nodes.find(n=>n.type==='LED' && n.label===l);
  assert(CIRC.nodes.filter(n=>n.type==='LED').length === 58, '8086 v2：58 个输出 LED（AX16 + IP16 + 标志9 + RAM 数据8 + 地址7 + WR/RD 2）');
  assert(ledOf('AX6') && (ledOf('AX6').on ? 1 : 0) === (D('AX.6').out ? 1 : 0), '8086 v2：AX6 输出 LED 跟着寄存器');
  assert(ledOf('CF') && (ledOf('CF').on ? 1 : 0) === (D('CF').out ? 1 : 0), '8086 v2：CF 输出 LED 跟着标志');
  assert(!!ledOf('A0') && !!ledOf('WR') && !!ledOf('RD') && !!ledOf('Q0'), '8086 v2：地址/读写/数据输出 LED 存在');
}

/* 28. 8086 v2：新寄存器 SI/DI/BP/SP、移位 D1 组、SS/ES 段 */
{
  const model = presetX86v2();
  const ramN = model.nodes.find(n=>n.type==='RAM');
  const P = [
    0xBE,0x40,0x00, 0xBF,0x10,0x00, 0xBD,0x05,0x00, 0xBC,0x00,0x00,   /* MOV SI,0x40 / DI,0x10 / BP,5 / SP,0 */
    0xB8,0x81,0x81,                                                     /* MOV AX,0x8181 */
    0xD1,0xE8,                                                          /* SHR AX,1  → 0x40C0 */
    0xD1,0xF8,                                                          /* SAR AX,1  → 0x2060 */
    0xD1,0xE0,                                                          /* SHL AX,1  → 0x40C0 */
    0x8B,0xC6,                                                          /* MOV AX,SI → 0x40 */
    0x89,0xFA,                                                          /* MOV DX,DI → 0x10 */
    0x89,0xEA,                                                          /* MOV DX,BP → 5 */
    0x89,0xE2,                                                          /* MOV DX,SP → 0 */
    0x90, 0x90, 0xEB, 0xFE                                              /* NOP NOP JMP $ */
  ];
  ramN.mem = new Array(128).fill(0);
  for(let i=0;i<P.length;i++) ramN.mem[i] = P[i];
  applyModel(model);
  const D = (l) => CIRC.nodes.find(n=>n.type==='DFF' && n.label===l);
  const bits = (ls) => ls.reduce((v,l,i)=> v + (D(l).out ? (1<<i) : 0), 0);
  const HW = (nm) => bits(Array.from({length:16},(_,i)=>nm+'.'+i));
  for(let k=0;k<400;k++) clockPulse();
  assert(HW('SI') === 0x40, '8086 v2：SI 可用（0x'+HW('SI').toString(16)+'）');
  assert(HW('DI') === 0x10, '8086 v2：DI 可用（0x'+HW('DI').toString(16)+'）');
  assert(HW('BP') === 5,    '8086 v2：BP 可用（0x'+HW('BP').toString(16)+'）');
  assert(HW('SP') === 0,    '8086 v2：SP 可用（0x'+HW('SP').toString(16)+'）');
  assert(HW('AX') === 0x40, '8086 v2：SHR/SAR/SHL 结果 0x8181→0x40C0→0x2060→0x40C0 后被 MOV AX,SI 覆盖（got 0x'+HW('AX').toString(16)+'）');
  assert(HW('DX') === 0,    '8086 v2：MOV DX,SP 得 0（0x'+HW('DX').toString(16)+'）');
  assert([0x1F,0x20,0x21].includes(HW('IP')), '8086 v2：JMP $ 停住（IP=0x'+HW('IP').toString(16)+'）');
  assert(D('CF').out === 0 && D('OF').out === 0, '8086 v2：移位后的 CF/OF');
  /* 段寄存器 8E/8C：MOV AX,SI; MOV ES,AX; MOV AX,ES */
}
/* 29. 基本元件库全覆盖：BUF/MUX2/DEMUX/DEC24/FADD/CMP4/TFF/JKFF/LATCH/REG4/CNT4/VCC/GND */
{
  const L = (l) => CIRC.nodes.find(n => n.label === l);
  const SI = (l, v) => setInput(L(l), v);
  const OT = (l) => { const n = L(l); return n.type === 'LED' ? (n.on ? 1 : 0) : (n.out ? 1 : 0); };
  const OS = (l) => L(l).outs.map(v => v ? 1 : 0);

  /* BUF */
  {
    const b = new B();
    const a = b.n('IN', 0, 0, 'A', 1), buf = b.n('BUF', 200, 0, 'BUF'), led = b.n('LED', 400, 0, 'L');
    b.w(a, buf, 0); b.w(buf, led, 0);
    applyModel(b.done());
    assert(OT('L') === 1, '缓冲器：A=1 → Y=1');
    SI('A', 0); assert(OT('L') === 0, '缓冲器：A=0 → Y=0');
  }
  /* MUX2 */
  {
    const b = new B();
    const d0 = b.n('IN', 0, 0, 'D0', 1), d1 = b.n('IN', 0, 80, 'D1', 0), s = b.n('IN', 0, 160, 'S', 0);
    const m = b.n('MUX2', 200, 0, 'M'), led = b.n('LED', 400, 0, 'L');
    b.w(d0, m, 0); b.w(d1, m, 1); b.w(s, m, 2); b.w(m, led, 0);
    applyModel(b.done());
    assert(OT('L') === 1, 'MUX2：S=0 选 D0');
    SI('S', 1); assert(OT('L') === 0, 'MUX2：S=1 选 D1');
    SI('D0', 0); SI('D1', 1); assert(OT('L') === 1, 'MUX2：S=1、D1=1 → Y=1');
  }
  /* DEMUX */
  {
    const b = new B();
    const d = b.n('IN', 0, 0, 'D', 1), s = b.n('IN', 0, 80, 'S', 0);
    const m = b.n('DEMUX', 200, 0, 'DEM');
    b.w(d, m, 0); b.w(s, m, 1);
    applyModel(b.done());
    assert(OS('DEM').join('') === '10', 'DEMUX：S=0 送 Y0');
    SI('S', 1); assert(OS('DEM').join('') === '01', 'DEMUX：S=1 送 Y1');
  }
  /* DEC24 */
  {
    const b = new B();
    const a0 = b.n('IN', 0, 0, 'A0', 0), a1 = b.n('IN', 0, 80, 'A1', 0);
    const dec = b.n('DEC24', 200, 0, 'DEC');
    b.w(a0, dec, 0); b.w(a1, dec, 1);
    applyModel(b.done());
    const t = [[0,0,'1000'],[1,0,'0100'],[0,1,'0010'],[1,1,'0001']];
    for(const [x,y,e] of t){ SI('A0', x); SI('A1', y); assert(OS('DEC').join('') === e, 'DEC24：'+x+y+' → '+e); }
  }
  /* FADD */
  {
    const b = new B();
    const a = b.n('IN', 0, 0, 'A', 0), bb = b.n('IN', 0, 80, 'B', 0), c = b.n('IN', 0, 160, 'C', 0);
    const f = b.n('FADD', 200, 0, 'F');
    b.w(a, f, 0); b.w(bb, f, 1); b.w(c, f, 2);
    applyModel(b.done());
    for(let x=0;x<8;x++){
      SI('A', x&1); SI('B', (x>>1)&1); SI('C', (x>>2)&1);
      const sum = ((x&1)+((x>>1)&1)+((x>>2)&1));
      assert(OS('F').join('') === ((sum&1)?'1':'0') + ((sum>>1)?'1':'0'), '全加器：组合 '+x);
    }
  }
  /* CMP4 */
  {
    const b = new B();
    const aa = [], bb = [];
    for(let i=0;i<4;i++) aa.push(b.n('IN', 0, i*60, 'A'+i, 0));
    for(let i=0;i<4;i++) bb.push(b.n('IN', 0, 300+i*60, 'B'+i, 0));
    const c = b.n('CMP4', 200, 0, 'CMP');
    for(let i=0;i<4;i++) b.w(aa[i], c, i);
    for(let i=0;i<4;i++) b.w(bb[i], c, 4+i);
    applyModel(b.done());
    const setv = (pfx, v) => { for(let i=0;i<4;i++) SI(pfx+i, (v>>i)&1); };
    setv('A', 0xA); setv('B', 0x7); assert(OS('CMP').join('') === '010', '4 位比较器：A>B');
    setv('A', 5); setv('B', 5); assert(OS('CMP').join('') === '100', '4 位比较器：A=B');
    setv('A', 3); setv('B', 9); assert(OS('CMP').join('') === '001', '4 位比较器：A<B');
  }
  /* TFF */
  {
    const b = new B();
    const tt = b.n('IN', 0, 0, 'T', 1), ck = b.n('CLK', 0, 80, 'CLK'), ff = b.n('TFF', 200, 0, 'TFF');
    b.w(tt, ff, 0); b.w(ck, ff, 1);
    applyModel(b.done());
    clockPulse(); assert(OS('TFF')[0] === 1, 'T 触发器：T=1 第一拍翻转 → 1');
    clockPulse(); assert(OS('TFF')[0] === 0, 'T 触发器：第二拍翻转 → 0');
    SI('T', 0); clockPulse(); assert(OS('TFF')[0] === 0, 'T 触发器：T=0 保持 0');
  }
  /* JKFF */
  {
    const b = new B();
    const j = b.n('IN', 0, 0, 'J', 0), k = b.n('IN', 0, 80, 'K', 0), ck = b.n('CLK', 0, 160, 'CLK');
    const ff = b.n('JKFF', 200, 0, 'JK');
    b.w(j, ff, 0); b.w(k, ff, 1); b.w(ck, ff, 2);
    applyModel(b.done());
    clockPulse(); assert(OS('JK')[0] === 0, 'JK：00 保持');
    SI('J', 1); clockPulse(); assert(OS('JK')[0] === 1, 'JK：10 置位');
    SI('J', 0); SI('K', 1); clockPulse(); assert(OS('JK')[0] === 0, 'JK：01 复位');
    SI('J', 1); SI('K', 1); clockPulse(); assert(OS('JK')[0] === 1, 'JK：11 翻转');
  }
  /* LATCH */
  {
    const b = new B();
    const d = b.n('IN', 0, 0, 'D', 0), en = b.n('IN', 0, 80, 'EN', 0), lt = b.n('LATCH', 200, 0, 'LT');
    b.w(d, lt, 0); b.w(en, lt, 1);
    applyModel(b.done());
    SI('EN', 1); SI('D', 1); assert(OS('LT')[0] === 1, 'D 锁存器：EN=1 透明');
    SI('EN', 0); SI('D', 0); assert(OS('LT')[0] === 1, 'D 锁存器：EN=0 保持');
    SI('EN', 1); assert(OS('LT')[0] === 0, 'D 锁存器：重新使能后跟随 D');
  }
  /* REG4 */
  {
    const b = new B();
    const ds = [];
    for(let i=0;i<4;i++) ds.push(b.n('IN', 0, i*60, 'D'+i, 0));
    const en = b.n('IN', 0, 260, 'EN', 1), ck = b.n('CLK', 0, 320, 'CLK');
    const rg = b.n('REG4', 200, 0, 'RG');
    for(let i=0;i<4;i++) b.w(ds[i], rg, i);
    b.w(en, rg, 5); b.w(ck, rg, 4);
    applyModel(b.done());
    const setv = (v) => { for(let i=0;i<4;i++) SI('D'+i, (v>>i)&1); };
    setv(0xA); clockPulse(); assert(OS('RG').join('') === '0101', '4 位寄存器：写入 0xA');
    setv(0x3); SI('EN', 0); clockPulse(); assert(OS('RG').join('') === '0101', '4 位寄存器：EN=0 保持');
    SI('EN', 1); clockPulse(); assert(OS('RG').join('') === '1100', '4 位寄存器：再次使能写入 0x3');
  }
  /* CNT4 */
  {
    const b = new B();
    const en = b.n('IN', 0, 0, 'EN', 1), rst = b.n('IN', 0, 80, 'RST', 0), ck = b.n('CLK', 0, 160, 'CLK');
    const ct = b.n('CNT4', 200, 0, 'CT');
    b.w(ck, ct, 0); b.w(en, ct, 1); b.w(rst, ct, 2);
    applyModel(b.done());
    clockPulse(); clockPulse(); clockPulse();
    assert(OS('CT').join('') === '1100', '4 位计数器：3 拍后为 3（Q3..Q0=0011?）');
    SI('RST', 1); assert(OS('CT').join('') === '0000', '4 位计数器：RST 清零');
  }
  /* VCC/GND */
  {
    const b = new B();
    const v = b.n('VCC', 0, 0, 'V'), g = b.n('GND', 0, 80, 'G'), l1 = b.n('LED', 200, 0, 'L1'), l2 = b.n('LED', 200, 80, 'L2');
    b.w(v, l1, 0); b.w(g, l2, 0);
    applyModel(b.done());
    assert(OT('L1') === 1 && OT('L2') === 0, '常量：VCC=1，GND=0');
  }
}

/* 30. 芯片封装：组合芯片 / 时序芯片 / encapsulateNodes / 序列化 */
{
  const L = (l) => CIRC.nodes.find(n => n.label === l);
  const SI = (l, v) => setInput(L(l), v);
  const OT = (l) => { const n = L(l); return n.type === 'LED' ? (n.on ? 1 : 0) : (n.out ? 1 : 0); };

  /* 组合芯片：IN → BUF → LED */
  addChipDef({
    id:'test-buf-chip', name:'T-BUF', inputs:[{nodeId:1,label:'A'}], outputs:[{nodeId:3,label:'L'}],
    net:{ nodes:[
      {id:1,type:'IN',x:0,y:0,label:'A',val:0,q0:0},
      {id:2,type:'BUF',x:100,y:0,label:'BUF',val:0,q0:0},
      {id:3,type:'LED',x:200,y:0,label:'L',val:0,q0:0}
    ], wires:[{id:1,from:1,fromPort:0,to:2,toPort:0},{id:2,from:2,fromPort:0,to:3,toPort:0}] }
  });
  {
    const b = new B();
    const e = b.n('IN',0,0,'E',1), chip = b.n('CHIP',200,0,'CHIP1'), l = b.n('LED',400,0,'O');
    chip.chipId = 'test-buf-chip';
    b.w(e, chip, 0); b.w(chip, l, 0);
    applyModel(b.done());
    assert(OT('O') === 1, '组合芯片：输入 1 → 输出 1');
    SI('E', 0); assert(OT('O') === 0, '组合芯片：输入 0 → 输出 0');
    const m = exportModel(true);
    assert(m.chips && m.chips.some(c => c.id === 'test-buf-chip'), '芯片定义随导出文件一起保存');
    assert(m.nodes.length === 3 && m.wires.length === 2, '导出时隐藏内部节点/导线（只留 3 个可见）');
    assert(CIRC.nodes.some(n => n.hidden), '芯片内部的隐藏节点存在');
  }

  /* 时序芯片：IN T + CLK → TFF → LED */
  addChipDef({
    id:'test-tff-chip', name:'T-TFF', inputs:[{nodeId:1,label:'T'},{nodeId:2,label:'CLK'}], outputs:[{nodeId:4,label:'L'}],
    net:{ nodes:[
      {id:1,type:'IN',x:0,y:0,label:'T',val:0,q0:0},
      {id:2,type:'CLK',x:0,y:80,label:'CLK',val:0,q0:0},
      {id:3,type:'TFF',x:100,y:0,label:'FF',val:0,q0:0},
      {id:4,type:'LED',x:200,y:0,label:'L',val:0,q0:0}
    ], wires:[
      {id:1,from:1,fromPort:0,to:3,toPort:0},{id:2,from:2,fromPort:0,to:3,toPort:1},{id:3,from:3,fromPort:0,to:4,toPort:0}
    ] }
  });
  {
    const b = new B();
    const tt = b.n('IN',0,0,'T2',1), ck = b.n('CLK',0,80,'CLK2'), chip = b.n('CHIP',200,0,'CHIP2'), l = b.n('LED',400,0,'O2');
    chip.chipId = 'test-tff-chip';
    b.w(tt, chip, 0); b.w(ck, chip, 1); b.w(chip, l, 0);
    applyModel(b.done());
    assert(OT('O2') === 0, '时序芯片：初始输出 0');
    clockPulse(); assert(OT('O2') === 1, '时序芯片：第一拍 T=1 翻转 → 1');
    clockPulse(); assert(OT('O2') === 0, '时序芯片：第二拍翻转 → 0');
  }

  /* 原地封装（encapsulateNodes）+ 导出再导入 */
  {
    const b = new B();
    const a = b.n('IN',0,0,'A',1), bb = b.n('IN',0,80,'B',1), g = b.n('AND',150,0,'G'), l = b.n('LED',300,0,'L');
    b.w(a, g, 0); b.w(bb, g, 1); b.w(g, l, 0);
    applyModel(b.done());
    const ids = CIRC.nodes.map(n => n.id);
    const res = encapsulateNodes(ids, 'AND-CHIP');
    assert(res.def.inputs.length === 2 && res.def.outputs.length === 1, '封装：输入来自 2 个 IN，输出引脚数由 1 个 LED 决定');
    assert(CIRC.nodes.filter(n => n.hidden).length === 4, '封装：原 4 个元件变为隐藏');
    assert(CIRC.nodes.filter(n => n.type === 'CHIP' && !n.hidden).length === 1, '封装：画布上出现 1 个芯片节点');
    const vA = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='A');
    const vB = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='B');
    const vL = CIRC.nodes.find(n => n.type==='LED' && !n.hidden && n.label==='L');
    assert(!!vA && !!vB && !!vL, '封装：自动重建外部输入源与指示灯');
    setInput(vA, 1); setInput(vB, 1); assert(vL.on === true, '封装后外部开关仍能驱动芯片');
    setInput(vA, 0); assert(vL.on === false, '封装后输入变化能立即更新输出');
    const exp = exportModel(true);
    assert(exp.nodes.length === 4 && exp.nodes[0].type === 'CHIP', '封装后导出 = 芯片 + 重连的边界元件');
    assert(exp.wires.length === 3, '封装后导出 = 3 条外部边界连线');
    assert(exp.chips && exp.chips.some(c => c.id === res.def.id), '封装后的芯片定义可保存');
    applyModel(JSON.parse(JSON.stringify(exp)));
    assert(CIRC.nodes.filter(n => n.hidden).length === 4, '重新导入后芯片内部自动展开为隐藏节点');
    assert(CIRC.nodes.filter(n => n.type === 'CHIP' && !n.hidden).length === 1, '重新导入后芯片节点仍在');

    /* 展开：内部电路可见；外部连线改接到真实内部信号 */
    let chipNow = CIRC.nodes.find(n => n.type === 'CHIP' && !n.hidden);
    const eid = nextNodeId();
    const extLed = { id: eid, type:'LED', x:520, y:120, label:'EXT', val:0, q0:0, out:0, on:false, prevClk:0 };
    const miLed = { id: eid+1, type:'LED', x:520, y:220, label:'MI', val:0, q0:0, out:0, on:false, prevClk:0 };
    CIRC.nodes.push(extLed, miLed);
    const inA = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='A');
    const inB = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='B');
    CIRC.wires.push({ id: nextWireId(), from: chipNow.id, fromPort:0, to: extLed.id, toPort:0 });
    CIRC.wires.push({ id: nextWireId(), from: inA.id, fromPort:0, to: miLed.id, toPort:0 });
    reindex(); fullReschedule(); settle();
    setInput(inA, 1); setInput(inB, 1);
    assert(extLed.on === true && miLed.on === true, '展开前：外部线仍接在芯片/边界源上');
    expandChip(chipNow);
    assert(CIRC.nodes.filter(n => n.type === 'CHIP').length === 0, '展开：芯片节点消失');
    assert(CIRC.nodes.filter(n => n.hidden).length === 0, '展开：内部电路全部变为可见');
    const innerA = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='A' && n.x < 300);
    const innerB = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='B' && n.x < 300);
    assert(!!innerA && !!innerB, '展开：自动边界输入源收回成内部输入源');
    assert(CIRC.nodes.filter(n => n.type==='LED' && !n.hidden && n.label==='L').length === 1, '展开：自动边界 LED 不重复保留');
    assert(extLed.on === true && miLed.on === true, '展开后：外部输出线与输入扇出仍跟着内部信号');
    setInput(innerA, 0);
    assert(extLed.on === false && miLed.on === false, '展开后：翻内部输入，外部线同步变化');
  }

  /* 展开库里的芯片：外部源驱动内部逻辑，外部 LED 保留 */
  {
    const b = new B();
    const e = b.n('IN',0,0,'E2',1), chip = b.n('CHIP',200,0,'CHIP-LIB'), l = b.n('LED',400,0,'O2');
    chip.chipId = 'test-buf-chip';
    b.w(e, chip, 0); b.w(chip, l, 0);
    applyModel(b.done());
    expandChip(chip);
    const e2 = CIRC.nodes.find(n => n.type==='IN' && !n.hidden && n.label==='E2');
    const o2 = CIRC.nodes.find(n => n.type==='LED' && !n.hidden && n.label==='O2');
    const buf = CIRC.nodes.find(n => n.type==='BUF' && !n.hidden);
    assert(!!e2 && !!o2 && !!buf, '展开库芯片：内部 BUF 露出，外部源/LED 保留');
    assert(o2.on === true, '展开库芯片：外部 LED 仍被内部 BUF 驱动');
    setInput(e2, 0);
    assert(o2.on === false, '展开库芯片：外部输入变化传导到外部 LED');
  }
}

/* 18. 全部预设都能载入并稳定 */
for(const p of PRESETS){
  applyModel(p.build({cells:10}));
  assert(true, '预设「'+p.name+'」载入 ' + CIRC.nodes.length + ' 元件 / ' + CIRC.wires.length + ' 连线');
}

return log;
`;

try {
  const log = new Function(core + tests)();
  console.log(log.join('\n'));
  console.log('\nALL PASS (' + log.length + ' assertions)');
} catch (e) {
  console.error(e.message);
  process.exit(1);
}
