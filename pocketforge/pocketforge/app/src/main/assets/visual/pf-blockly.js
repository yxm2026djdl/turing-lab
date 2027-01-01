/*
 * PocketForge block editor glue (runs on Blockly, renderer = zelos, i.e. Scratch style).
 *
 * The block language is not hard coded here: Android passes the Java operation catalog to
 * PF.setup(), so the on-device Java generator and the blocks in this editor are always the same
 * thing.  Blockly's own workspace serialization is handed back to Android (BlocklyCodec.java does
 * the conversion), which keeps the mapping unit testable.
 */
(function () {
  'use strict';

  var ws = null;
  var cat = null;
  var byId = {};
  var suppress = false;
  var timer = 0;

  function shadowType(t) {
    return t === 'num' ? 'pf_num' : (t === 'bool' ? 'pf_bool' : 'pf_text');
  }

  function normaliseBool(v) {
    var s = String(v == null ? '' : v).trim().toLowerCase();
    return (s === 'true' || s === '1' || s === 'yes') ? 'true' : 'false';
  }

  function shadowValue(inp, value) {
    return inp.type === 'bool' ? normaliseBool(value) : String(value == null ? '' : value);
  }

  /* ------------------------------------------------------------------ */
  /* block definitions, generated from the Java catalog                 */
  /* ------------------------------------------------------------------ */

  function escapeMsg(s) {
    // Blockly 消息里的百分号需要转义，避免被当成参数占位。
    return String(s == null ? '' : s).replace(/%/g, '%%');
  }

  // 目录把候选值写在 label 末尾括号里，例如「运算(+ - * / %)」「函数(abs round ...)」。
  // 返回显示标签、可选项（识别为枚举时）以及是否数字字段。
  function fieldView(f) {
    var raw = String(f.label == null || f.label === '' ? (f.key || '') : f.label);
    var label = raw;
    var options = null;
    var m = raw.match(/^(.*?)[（(]([^（）()]*)[）)]\s*$/);
    if (m) {
      var head = m[1].trim();
      var body = m[2].trim();
      var isRange = /^-?\d+(\.\d+)?\s*[-~～]\s*-?\d+(\.\d+)?$/.test(body);
      // 注意：不能把 / 或 | 当分隔符，它们本身可能是候选值（如除号 /）或字段协议字符。
      var parts = body.split(/[\s,，、;；]+/).filter(Boolean);
      var codeLike = parts.length > 0 && parts.every(function (p) {
        return /^[A-Za-z0-9_+\-*/%<>=!.&|:]+$/.test(p);
      });
      if (!isRange && parts.length >= 2 && codeLike) {
        options = parts;
        label = head || raw;
      }
    }
    var def = String(f.def == null ? '' : f.def).trim();
    var numeric = options === null && /^-?\d+(\.\d+)?$/.test(def);
    return { label: label, options: options, numeric: numeric };
  }

  function makeDef(op, colour) {
    var args = [];
    var msg = op.title;
    function appendSlot(label) {
      if (label) {
        msg += ' ' + escapeMsg(label);
      }
      msg += ' %' + (args.length + 1);
    }
    (op.fields || []).forEach(function (f) {
      var v = fieldView(f);
      // 下拉当前值本身已表意，且目录标题通常就是“运算/函数”，不再重复拼标签。
      appendSlot(v.options ? '' : v.label);
      var name = 'F_' + f.key;
      if (v.options) {
        var cur = String(f.def == null ? '' : f.def);
        if (cur !== '' && v.options.indexOf(cur) < 0) {
          v.options.unshift(cur);
        }
        args.push({
          type: 'field_dropdown',
          name: name,
          options: v.options.map(function (x) { return [x, x]; })
        });
      } else if (v.numeric) {
        args.push({ type: 'field_number', name: name, value: Number(f.def) || 0 });
      } else {
        args.push({ type: 'field_input', name: name, text: String(f.def == null ? '' : f.def) });
      }
    });
    (op.inputs || []).forEach(function (inp) {
      appendSlot(inp.label);
      args.push({ type: 'input_value', name: 'V_' + inp.key });
    });
    var json = { message0: msg, colour: colour, tooltip: op.id };
    if (args.length) {
      json.args0 = args;
    }
    if (op.kind === 'expr') {
      json.output = null;
    } else {
      if (op.kind !== 'event') {
        json.previousStatement = null;
      }
      json.nextStatement = null;
      if (op.kind !== 'event' && op.bodies && op.bodies.length) {
        op.bodies.forEach(function (bod, i) {
          json['message' + (i + 1)] = bod.label + ' %1';
          json['args' + (i + 1)] = [{ type: 'input_statement', name: 'B_' + bod.key }];
        });
      }
    }
    return {
      init: function () {
        this.jsonInit(json);
      }
    };
  }

  function buildToolbox() {
    var contents = [];
    (cat.cats || []).forEach(function (c) {
      var items = [];
      (cat.ops || []).forEach(function (op) {
        if (op.cat === c.name) {
          items.push({ kind: 'block', type: op.id });
        }
      });
      if (items.length) {
        contents.push({ kind: 'category', name: c.name, colour: c.colour, contents: items });
      }
    });
    contents.push({
      kind: 'category', name: '常量', colour: '#8B949E', contents: [
        { kind: 'block', type: 'pf_text' },
        { kind: 'block', type: 'pf_num' },
        { kind: 'block', type: 'pf_bool' }
      ]
    });
    return { kind: 'categoryToolbox', contents: contents };
  }

  /* a literal shadow block for every unconnected value input (defaults come from the catalog) */
  function attachShadows(block, recurse) {
    if (!block || !block.workspace) {
      return;
    }
    var op = byId[block.type];
    if (op && op.inputs) {
      op.inputs.forEach(function (inp) {
        try {
          var input = block.getInput('V_' + inp.key);
          if (!input || !input.connection || input.connection.targetBlock()) {
            return;
          }
          var s = block.workspace.newBlock(shadowType(inp.type));
          s.setShadow(true);
          s.setFieldValue(shadowValue(inp, inp.def), 'VALUE');
          s.initSvg();
          s.outputConnection.connect(input.connection);
        } catch (e) { /* a failed shadow must never break editing */ }
      });
    }
    if (recurse) {
      try {
        block.getChildren(false).forEach(function (c) {
          attachShadows(c, true);
        });
        var nx = block.getNextBlock();
        if (nx) {
          attachShadows(nx, true);
        }
      } catch (e) { }
    }
  }

  function allBlocks() {
    try {
      return ws.getAllBlocks(false);
    } catch (e) {
      return [];
    }
  }

  /* ------------------------------------------------------------------ */
  /* state <-> Android                                                   */
  /* ------------------------------------------------------------------ */

  function saveState() {
    if (!ws) {
      return '{}';
    }
    try {
      return JSON.stringify(Blockly.serialization.workspaces.save(ws));
    } catch (e) {
      return '{}';
    }
  }

  function scheduleSave() {
    if (timer) {
      clearTimeout(timer);
    }
    timer = setTimeout(function () {
      timer = 0;
      var state = saveState();
      if (window.Android && Android.onSave) {
        try {
          Android.onSave(state);
        } catch (e) { }
      }
    }, 150);
  }

  window.PF = {
    /* called once per page with the Java side catalog */
    setup: function (catalog) {
      if (ws) {
        return true;
      }
      cat = catalog;
      (cat.ops || []).forEach(function (op) {
        byId[op.id] = op;
      });
      var defs = {
        pf_text: {
          init: function () {
            this.jsonInit({
              message0: '文字 %1',
              args0: [{ type: 'field_input', name: 'VALUE', text: '文字' }],
              output: null, colour: '#9B59B6'
            });
          }
        },
        pf_num: {
          init: function () {
            this.jsonInit({
              message0: '数字 %1',
              args0: [{ type: 'field_input', name: 'VALUE', text: '0' }],
              output: null, colour: '#3CB371'
            });
          }
        },
        pf_bool: {
          init: function () {
            this.jsonInit({
              message0: '开关 %1',
              args0: [{
                type: 'field_dropdown', name: 'VALUE',
                options: [['true', 'true'], ['false', 'false']]
              }],
              output: null, colour: '#2AA7A0'
            });
          }
        }
      };
      var colours = {};
      (cat.cats || []).forEach(function (c) {
        colours[c.name] = c.colour;
      });
      (cat.ops || []).forEach(function (op) {
        if (defs[op.id]) {
          return;
        }
        defs[op.id] = makeDef(op, colours[op.cat] || '#8B949E');
      });
      Object.keys(defs).forEach(function (k) {
        Blockly.Blocks[k] = defs[k];
      });

      ws = Blockly.inject('blocklyDiv', {
        toolbox: buildToolbox(),
        renderer: 'zelos',
        grid: { spacing: 24, length: 3, colour: '#263241', snap: false },
        zoom: { controls: false, wheel: true, startScale: 0.85, maxScale: 3, minScale: 0.3 },
        move: { scrollbars: true, drag: true, wheel: true },
        trashcan: true,
        sounds: false,
        media: ''
      });

      ws.addChangeListener(function (e) {
        if (suppress || e.isUiEvent) {
          return;
        }
        if (e.type === Blockly.Events.BLOCK_CREATE) {
          var b = ws.getBlockById(e.blockId);
          if (b && byId[b.type] && !b.isShadow()) {
            suppress = true;
            try {
              attachShadows(b, true);
            } finally {
              suppress = false;
            }
          }
        }
        scheduleSave();
      });

      return true;
    },

    /* state is Blockly's serialization JSON (string or object) */
    load: function (state) {
      if (!ws) {
        return false;
      }
      suppress = true;
      try {
        ws.clear();
        if (typeof state === 'string') {
          state = JSON.parse(state);
        }
        if (state && state.blocks) {
          Blockly.serialization.workspaces.load(state, ws);
        }
      } catch (e) {
        try {
          ws.clear();
        } catch (e2) { }
      } finally {
        suppress = false;
      }
      try {
        allBlocks().forEach(function (b) {
          if (b.type === 'pf_text' || b.type === 'pf_num' || b.type === 'pf_bool') {
            b.setShadow(true);
          } else {
            attachShadows(b, true);
          }
        });
      } catch (e) { }
      return true;
    },

    save: function () {
      return saveState();
    },

    clear: function () {
      if (ws) {
        ws.clear();
      }
    },

    center: function () {
      if (ws) {
        try {
          ws.scrollCenter();
        } catch (e) { }
      }
    }
  };

  /* the page and this script are ready: Android can now call PF.setup(catalog) */
  if (window.Android && Android.onReady) {
    try {
      Android.onReady();
    } catch (e) { }
  }
})();