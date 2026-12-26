// 布局验证：所有预设里，任意两个元件的矩形不得显著重叠
// 用法：node verify-layout.js
const fs = require('fs');

const html = fs.readFileSync('turing-lab.html', 'utf8');
const all = html.split('<script>')[1].split('</script>')[0];
const sMark = all.indexOf('CORE START');
const eMark = all.indexOf('CORE END');
const core = all.slice(all.indexOf('\n', sMark) + 1, all.lastIndexOf('/*', eMark));

const dbg = `
const bad = [];
let presets = 0, boxes = 0;
for(const p of PRESETS){
  presets++;
  const m = p.build({cells:16});
  const ns = m.nodes;
  boxes += ns.length;
  for(let i=0;i<ns.length;i++){
    for(let j=i+1;j<ns.length;j++){
      const a = ns[i], b = ns[j];
      const da = DEFS[a.type], d2 = DEFS[b.type];
      if(!da || !d2) continue;
      const ox = Math.min(a.x+da.w, b.x+d2.w) - Math.max(a.x, b.x);
      const oy = Math.min(a.y+da.h, b.y+d2.h) - Math.max(a.y, b.y);
      if(ox > 4 && oy > 4){
        bad.push(p.id + ': ' + a.type + '#' + a.id + ' @(' + a.x + ',' + a.y + ') 与 '
               + b.type + '#' + b.id + ' @(' + b.x + ',' + b.y + ') 重叠 ' + Math.round(ox) + 'x' + Math.round(oy));
      }
    }
  }
}
console.log('presets=' + presets + ' nodes=' + boxes);
console.log(bad.length ? bad.join('\\n') : 'no overlaps');
process.exitCode = bad.length ? 1 : 0;
`;
new Function(core + dbg)();
