// Convert flattened Yosys JSON (oc8051) into a compact cell netlist for Turing Lab.
const fs = require('fs');
const inFile = process.argv[2];
const outFile = process.argv[3];
const j = JSON.parse(fs.readFileSync(inFile, 'utf8'));
const modName = Object.keys(j.modules).find(k => j.modules[k].attributes && j.modules[k].attributes.top) || 'oc8051_top';
const m = j.modules[modName];
const cells = [];
const pinOrder = {
  '$_AND_': ['A','B'], '$_OR_': ['A','B'], '$_XOR_': ['A','B'], '$_NOT_': ['A'],
  '$_MUX_': ['A','B','S'], '$_DFF_P_': ['D','C']
};
const map = {
  '$_AND_': 'AND', '$_OR_': 'OR', '$_NOT_': 'NOT', '$_XOR_': 'XOR',
  '$_MUX_': 'MUX2', '$_DFF_P_': 'DFF'
};
for (const [name, c] of Object.entries(m.cells)) {
  if (c.type === 'generic_dpram' || c.type === '$scopeinfo') continue;
  const t = map[c.type];
  if (!t) throw new Error('unsupported cell type ' + c.type + ' ' + name);
  const ins = [];
  for (const p of pinOrder[c.type]) {
    for (const b of (c.connections[p] || [])) ins.push(b);
  }
  const outs = [];
  for (const [port, dir] of Object.entries(c.port_directions)) {
    if (dir !== 'output') continue;
    for (const b of (c.connections[port] || [])) outs.push(b);
  }
  cells.push({ t, i: ins, o: outs });
}
const dpram = [];
for (const [name, c] of Object.entries(m.cells)) {
  if (c.type !== 'generic_dpram') continue;
  dpram.push({ t: 'DPRAM', p: c.connections, params: c.parameters });
}
const model = {
  ports: {
    inputs: Object.fromEntries(Object.entries(m.ports).filter(([,p]) => p.direction === 'input').map(([n,p]) => [n, p.bits])),
    outputs: Object.fromEntries(Object.entries(m.ports).filter(([,p]) => p.direction === 'output').map(([n,p]) => [n, p.bits]))
  },
  cells,
  dpram
};
fs.writeFileSync(outFile, JSON.stringify(model), 'utf8');
console.log('cells', cells.length, 'dpram', dpram.length, 'bytes', fs.statSync(outFile).size);
