// RISC-V RV32IMAC gate-level core: scale, demo (M/A/C/LR-SC), DIV/REM, SC failure
const fs=require('fs'), path=require('path');
const html=fs.readFileSync(path.join(__dirname,'turing-lab.html'),'utf8');
const all=html.split('<script>')[1].split('</script>')[0];
const sMark=all.indexOf('CORE START'), eMark=all.indexOf('CORE END');
const core=all.slice(all.indexOf('\n',sMark)+1, all.lastIndexOf('/*',eMark));
const code = `
applyModel(presetRV32IMAC());
const nodes=CIRC.nodes;
const mem=nodes.find(n=>n.type==='RV32MEM');
const chip=nodes.find(n=>n.type==='CHIP');
function run(prog,cycles){
  if(prog){
    mem.mem=new Uint32Array(4096);
    for(let i=0;i<prog.length;i++) mem.mem[i]=prog[i]>>>0;
  }
  resetSim(true);
  for(let i=0;i<cycles;i++) clockPulse();
  return {m800:mem.mem[0x800]>>>0, m801:mem.mem[0x801]>>>0, osc:SIM.osc};
}
const first = mem.mem[0]>>>0;
const demo = run(null, 800);
const div = run([0x01136089,0x419d0640,0x02314233,0x023162b3,0x0040a023,0x0050a223,0x0000006f], 600);
const scfail = run([0x02136089,0xa2af0220,0xa0231840,0x006f0050], 400);
const result = {
  cells:RV32IMAC_NET.cells.length,
  dff:nodes.filter(n=>n.type==='DFF').length,
  mem:mem && mem.mem.length,
  chip:!!chip,
  first,
  demo, div, scfail
};
`;
const res = new Function(core+code+'; return result;')();
const assert=(ok,msg)=>{ if(!ok) throw new Error('FAIL: '+msg); console.log('  [ok] '+msg); };
assert(res.cells===19204 && res.dff===2299, 'RV32IMAC 门级规模：19,204 个单元 / 2,299 个 DFF');
assert(res.chip && res.mem===4096, 'RV32IMAC 默认封装为芯片，4096×32 RAM 宏存在');
assert(res.demo.m800===0x1288 && !res.demo.osc, '演示 M+A+C+LR/SC：结果 0x1288');
assert((res.first & 3)===1, '演示程序含 16 位压缩指令（C 扩展）');
assert(res.div.m800===14 && res.div.m801===2, 'M 扩展 DIV/REM：100/7 = 14 余 2');
assert(res.scfail.m800===1, 'A 扩展 SC 无预约时返回 1');
assert(res.demo.m801===0x1234, 'A 扩展 LR/SC 成功写入 0x1234');
console.log(''); console.log('ALL PASS (7 assertions)');

