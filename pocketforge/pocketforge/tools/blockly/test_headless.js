const vm=require('vm'), fs=require('fs');
const dir=process.argv[2];
const ctx={console, setTimeout, clearTimeout, setInterval, clearInterval};
ctx.window=ctx; ctx.self=ctx; ctx.globalThis=ctx;
function el(){return {setAttribute:function(){},setAttributeNS:function(){},getAttribute:function(){return null},appendChild:function(){},removeChild:function(){},cloneNode:function(){return el()},hasAttribute:function(){return false},firstChild:null,childNodes:[],tagName:'x',textContent:'',style:{},classList:{add:function(){},remove:function(){},contains:function(){return false}}};} ctx.document={ getElementById:function(){return el();}, createElement:function(){return el();}, createElementNS:function(){return el();}, createTextNode:function(){return el();}, querySelector:function(){return null;}, addEventListener:function(){} };
ctx.navigator={userAgent:'node'}; ctx.location={href:'file:///x'};
vm.createContext(ctx);
vm.runInContext(fs.readFileSync(dir+'/blockly.min.js','utf8'), ctx, {filename:'blockly.min.js'});
vm.runInContext(fs.readFileSync(dir+'/blockly-zh.js','utf8'), ctx, {filename:'blockly-zh.js'});
// headless inject: a normal workspace, ignore toolbox/dom options
ctx.Blockly.inject = function(){ return new ctx.Blockly.Workspace(); };
const saved=[];
ctx.Android={ onReady:function(){ ctx.__ready=true; }, onSave:function(s){ saved.push(s); } };
vm.runInContext(fs.readFileSync(dir+'/pf-blockly.js','utf8'), ctx, {filename:'pf-blockly.js'});
const catalog={cats:[{name:'界面',colour:'#4DA3FF'},{name:'事件',colour:'#E3B341'},{name:'控制',colour:'#FF7B72'},{name:'文本',colour:'#D2A8FF'}],
 ops:[
  {id:'ui.button',cat:'界面',kind:'stmt',title:'按钮',fields:[{key:'name',label:'控件名',def:'btn1'}],inputs:[{key:'text',label:'文字',type:'text',def:'点我'}],bodies:[]},
  {id:'ui.text',cat:'界面',kind:'stmt',title:'显示文本',fields:[{key:'name',label:'控件名',def:'label1'}],inputs:[{key:'text',label:'文字',type:'text',def:'你好'}],bodies:[]},
  {id:'ui.setText',cat:'界面',kind:'stmt',title:'设置文本',fields:[{key:'name',label:'控件名',def:'label1'}],inputs:[{key:'value',label:'新内容',type:'any',def:'新文字'}],bodies:[]},
  {id:'ui.clear',cat:'界面',kind:'stmt',title:'清空界面',fields:[],inputs:[],bodies:[]},
  {id:'event.click',cat:'事件',kind:'event',title:'当按钮被点击',fields:[{key:'name',label:'控件名',def:'btn1'}],inputs:[],bodies:[{key:'body',label:'内容'}]},
  {id:'control.if',cat:'控制',kind:'container',title:'如果',fields:[],inputs:[{key:'cond',label:'条件',type:'bool',def:'true'}],bodies:[{key:'then',label:'那么'},{key:'else',label:'否则'}]},
  {id:'const.text',cat:'文本',kind:'expr',title:'文字',fields:[{key:'value',label:'内容',def:'文字'}],inputs:[],bodies:[]},
  {id:'const.number',cat:'文本',kind:'expr',title:'数字',fields:[{key:'value',label:'数值',def:'0'}],inputs:[],bodies:[]},
  {id:'math.op',cat:'文本',kind:'expr',title:'运算',fields:[{key:'op',label:'运算',def:'+'}],inputs:[{key:'a',label:'左',type:'num',def:'0'},{key:'b',label:'右',type:'num',def:'0'}],bodies:[]}
 ]};
ctx.PF.setup(catalog);
console.log('ready:', ctx.__ready, 'defs:', Object.keys(ctx.Blockly.Blocks).length, 'has ui.button def:', !!ctx.Blockly.Blocks['ui.button']);
const state={blocks:{languageVersion:0,blocks:[
 {type:'ui.button',id:'b1',x:10,y:20,fields:{F_name:'btn1'},inputs:{V_text:{shadow:{type:'pf_text',fields:{VALUE:'点我'}}}}},
 {type:'event.click',id:'ev',x:200,y:30,fields:{F_name:'btn1'},next:{block:{type:'ui.setText',id:'st',fields:{F_name:'label1'},inputs:{V_value:{block:{type:'math.op',id:'m',fields:{F_op:'+'},inputs:{V_a:{block:{type:'const.number',id:'n',fields:{F_value:'2'}}},V_b:{shadow:{type:'pf_num',fields:{VALUE:'3'}}}}}}}}}}
]}};
// ui.toast is not in this mini catalog; remove that part of the test state
const st={blocks:{languageVersion:0,blocks:[state.blocks.blocks[0],state.blocks.blocks[1],{type:'event.click',id:'sv',x:400,y:40,fields:{F_name:'btn2'},next:{block:{type:'control.if',id:'if1',inputs:{V_cond:{shadow:{type:'pf_bool',fields:{VALUE:'true'}}},B_then:{block:{type:'ui.clear',id:'cl'}},B_else:{block:{type:'ui.text',id:'tx',fields:{F_name:'label1'},inputs:{V_text:{shadow:{type:'pf_text',fields:{VALUE:'else'}}}}}}}}}}]}};
console.log('STACK TYPES:', st.blocks.blocks.map(function(x){return x.type;})); try { ctx.PF.load(st); } catch(e){ console.log('LOAD ERR', e.message, e.stack); } console.log('ws blocks:', ctx.Blockly.getMainWorkspace ? ctx.Blockly.getMainWorkspace() : 'n/a');
console.log('after load blocks:', ctx.PF && ctx.PF.save().length);
var sv=ctx.PF.save(); require('fs').writeFileSync(process.argv[3], sv); console.log('SAVED bytes:', sv.length);