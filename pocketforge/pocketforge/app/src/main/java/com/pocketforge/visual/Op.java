package com.pocketforge.visual;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One visual operation (block / node type).  Everything is defined by a compact catalog: the same
 * definitions drive the block palette and the node palette, so both programming styles cover the
 * same domains.
 *
 * <p>Line format (TAB separated):
 * {@code category | id | kind | title | template | fields | inputs | bodies}
 * <ul>
 * <li>kind: event / stmt / expr / container</li>
 * <li>fields: {@code key|label|default} separated by commas</li>
 * <li>inputs: {@code key|label|type|default} (type = text / num / bool / any)</li>
 * <li>bodies: comma separated body slot names (blocks) / exec-out names (nodes)</li>
 * </ul>
 */
public final class Op {

    public static final class Field {
        public final String key;
        public final String label;
        public final String def;

        Field(String key, String label, String def) {
            this.key = key;
            this.label = label;
            this.def = def;
        }
    }

    public static final class Input {
        public final String key;
        public final String label;
        public final String type;
        public final String def;

        Input(String key, String label, String type, String def) {
            this.key = key;
            this.label = label;
            this.type = type;
            this.def = def;
        }
    }

    public final String cat;
    public final String id;
    public final String kind;
    public final String title;
    public final String template;
    public final List<Field> fields = new ArrayList<Field>();
    public final List<Input> inputs = new ArrayList<Input>();
    public final String[] bodies;

    private Op(String line) {
        String[] c = line.split("\t", -1);
        cat = c[0];
        id = c[1];
        kind = c[2];
        title = c[3];
        template = c[4];
        parseFields(c.length > 5 ? c[5] : "");
        parseInputs(c.length > 6 ? c[6] : "");
        bodies = (c.length > 7 && c[7].length() > 0) ? c[7].split(",") : new String[0];
    }

    private void parseFields(String s) {
        for (String p : s.split(",")) {
            if (p.trim().isEmpty()) {
                continue;
            }
            String[] a = p.split("\\|", -1);
            fields.add(new Field(a[0], a.length > 1 ? a[1] : a[0], a.length > 2 ? a[2] : ""));
        }
    }

    private void parseInputs(String s) {
        for (String p : s.split(",")) {
            if (p.trim().isEmpty()) {
                continue;
            }
            String[] a = p.split("\\|", -1);
            inputs.add(new Input(a[0], a.length > 1 ? a[1] : a[0],
                    a.length > 2 ? a[2] : "any", a.length > 3 ? a[3] : ""));
        }
    }

    public boolean isExpr() {
        return "expr".equals(kind);
    }

    public boolean isEvent() {
        return "event".equals(kind);
    }

    public boolean isContainer() {
        return "container".equals(kind);
    }

    public boolean isStmt() {
        return "stmt".equals(kind);
    }

    public Field field(String key) {
        for (Field f : fields) {
            if (f.key.equals(key)) {
                return f;
            }
        }
        return null;
    }

    public Input input(String key) {
        for (Input i : inputs) {
            if (i.key.equals(key)) {
                return i;
            }
        }
        return null;
    }

    /* --------------------------------- catalog -------------------------------- */

    private static final String[] LINES = {
        // ---------------- 界面 UI ----------------
        "界面\tui.text\tstmt\t显示文本\tPfRt.uiText(\"{f:name}\", {i:text});\tname|控件名|label1,text|文字|你好\ttext|文字|text|你好\t",
        "界面\tui.button\tstmt\t按钮\tPfRt.uiButton(\"{f:name}\", {i:text});\tname|控件名|btn1,text|按钮文字|点我\ttext|文字|text|点我\t",
        "界面\tui.input\tstmt\t输入框\tPfRt.uiInput(\"{f:name}\", {i:hint});\tname|控件名|input1\ttext|提示|text|请输入\t",
        "界面\tui.check\tstmt\t复选框\tPfRt.uiCheck(\"{f:name}\", {i:text});\tname|控件名|check1\ttext|文字|text|选项\t",
        "界面\tui.progress\tstmt\t进度条\tPfRt.uiProgress(\"{f:name}\");\tname|控件名|bar1\t\t",
        "界面\tui.image\tstmt\t图片\tPfRt.uiImage(\"{f:name}\", \"{f:res}\");\tname|控件名|img1,res|资源名|ic_launcher\t\t",
        "界面\tui.space\tstmt\t空白间距\tPfRt.uiSpace(PfRt.dp({n:height}));\theight|高度(dp)|12\t\t",
        "界面\tui.canvas\tstmt\t画布\tPfRt.canvas(\"{f:name}\", {n:height});\tname|画布名|canvas1,height|高度(px)|240\t\t",
        "界面\tui.setText\tstmt\t设置文本\tPfRt.uiSetText(\"{f:name}\", {i:value});\tname|控件名|label1\tvalue|新内容|any|新文字\t",
        "界面\tui.setVisible\tstmt\t显示/隐藏\tPfRt.uiVisible(\"{f:name}\", PfRt.b({i:value}));\tname|控件名|label1\tvalue|显示|bool|true\t",
        "界面\tui.setEnabled\tstmt\t启用/禁用\tPfRt.uiEnabled(\"{f:name}\", PfRt.b({i:value}));\tname|控件名|btn1\tvalue|启用|bool|true\t",
        "界面\tui.setTextColor\tstmt\t文字颜色\tPfRt.uiColor(\"{f:name}\", PfRt.i({i:value}));\tname|控件名|label1\tvalue|颜色|any|0xFFFF7F3F\t",
        "界面\tui.setBg\tstmt\t背景颜色\tPfRt.uiBg(\"{f:name}\", PfRt.i({i:value}));\tname|控件名|btn1\tvalue|颜色|any|0xFFFFDD55\t",
        "界面\tui.setProgress\tstmt\t设置进度\tPfRt.uiProgressSet(\"{f:name}\", PfRt.i({i:value}));\tname|控件名|bar1\tvalue|进度0-100|num|50\t",
        "界面\tui.setChecked\tstmt\t设置勾选\tPfRt.uiSetChecked(\"{f:name}\", PfRt.b({i:value}));\tname|控件名|check1\tvalue|勾选|bool|true\t",
        "界面\tui.toast\tstmt\t弹出提示\tPfRt.toast(PfRt.s({i:text}));\t\ttext|内容|any|你好\t",
        "界面\tui.dialog\tstmt\t弹窗\tPfRt.dialog({i:title}, PfRt.s({i:text}));\t\ttitle|标题|text|提示,text|内容|text|内容\t",
        "界面\tui.title\tstmt\t设置标题\tPfRt.setTitle(PfRt.s({i:text}));\t\ttext|标题|any|标题\t",
        "界面\tui.clear\tstmt\t清空界面\tPfRt.uiClear();\t\t\t",
        "界面\tui.getText\texpr\t读取文本\tPfRt.uiGetText(\"{f:name}\")\tname|控件名|input1\t\t",
        "界面\tui.checked\texpr\t是否勾选\tPfRt.uiChecked(\"{f:name}\")\tname|控件名|check1\t\t",

        // ---------------- 事件 ----------------
        "事件\tevent.start\tevent\t当页面启动\t{b:body}\t\t\tbody",
        "事件\tevent.click\tevent\t当按钮被点击\tPfRt.onClick(\"{f:name}\", new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\tname|控件名|btn1\t\tbody",
        "事件\tevent.longClick\tevent\t当控件被长按\tPfRt.onLongClick(\"{f:name}\", new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\tname|控件名|btn1\t\tbody",
        "事件\tevent.change\tevent\t当输入框改变\tPfRt.onChange(\"{f:name}\", new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\tname|控件名|input1\t\tbody",
        "事件\tevent.timer\tevent\t每…毫秒\tPfRt.every({n:ms}, new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\tms|间隔毫秒|1000\t\tbody",
        "事件\tevent.once\tevent\t延时…毫秒\tPfRt.once({n:ms}, new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\tms|延时毫秒|1000\t\tbody",
        "事件\tevent.back\tevent\t当按返回键\tPfRt.onBack(new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\t\t\tbody",
        "事件\tevent.accel\tevent\t当手机加速度变化\tPfRt.onAccel(new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\t\t\tbody",

        // ---------------- 变量 ----------------
        "变量\tvar.set\tstmt\t设置变量\tPfRt.set(\"{f:name}\", {i:value});\tname|变量名|x\tvalue|值|any|0\t",
        "变量\tvar.add\tstmt\t变量加\tPfRt.set(\"{f:name}\", PfRt.op(\"+\", PfRt.v(\"{f:name}\"), {i:value}));\tname|变量名|x\tvalue|加|any|1\t",
        "变量\tvar.get\texpr\t读取变量\tPfRt.v(\"{f:name}\")\tname|变量名|x\t\t",
        "变量\tvar.has\texpr\t变量是否存在\tPfRt.has(\"{f:name}\")\tname|变量名|x\t\t",

        // ---------------- 数学 ----------------
        "数学\tconst.number\texpr\t数字\t{n:value}\tvalue|数值|0\t\t",
        "数学\tmath.op\texpr\t运算\tPfRt.op(\"{f:op}\", {i:a}, {i:b})\top|运算(+ - * / %)|+\ta|左|num|0,b|右|num|0\t",
        "数学\tmath.neg\texpr\t取负\tPfRt.neg({i:a})\t\ta|数值|num|0\t",
        "数学\tmath.fn\texpr\t数学函数\tPfRt.mfn(\"{f:fn}\", {i:a})\tfn|函数(abs round floor ceil sqrt sin cos tan)|abs\ta|数值|num|0\t",
        "数学\tmath.pow\texpr\t乘方\tPfRt.pow({i:a}, {i:b})\t\ta|底数|num|2,b|指数|num|8\t",
        "数学\tmath.min\texpr\t取较小\tPfRt.min({i:a}, {i:b})\t\ta|甲|num|0,b|乙|num|0\t",
        "数学\tmath.max\texpr\t取较大\tPfRt.max({i:a}, {i:b})\t\ta|甲|num|0,b|乙|num|0\t",
        "数学\tmath.random\texpr\t随机整数\tPfRt.rand({i:a}, {i:b})\t\ta|最小|num|1,b|最大|num|100\t",
        "数学\tmath.cmp\texpr\t比较\tPfRt.cmp(\"{f:op}\", {i:a}, {i:b})\top|比较(== != < > <= >=)|==\ta|甲|any|0,b|乙|any|0\t",
        "数学\tmath.logic\texpr\t并且/或者\tPfRt.lop(\"{f:op}\", {i:a}, {i:b})\top|运算(and or)|and\ta|甲|bool|true,b|乙|bool|true\t",
        "数学\tmath.not\texpr\t取反\tPfRt.not({i:a})\t\ta|布尔|bool|true\t",

        // ---------------- 文本 ----------------
        "文本\tconst.text\texpr\t文字\t\"{f:value}\"\tvalue|内容|文字\t\t",
        "文本\ttext.concat\texpr\t连接文本\tPfRt.s({i:a}) + PfRt.s({i:b})\t\ta|前|text|你好,b|后|text|世界\t",
        "文本\ttext.len\texpr\t文本长度\tPfRt.len({i:a})\t\ta|文本|text|你好\t",
        "文本\ttext.sub\texpr\t截取文本\tPfRt.sub({i:a}, {i:b}, {i:c})\t\ta|文本|text|abcdef,b|开始|num|0,c|结束|num|3\t",
        "文本\ttext.contains\texpr\t包含文本\tPfRt.contains({i:a}, {i:b})\t\ta|文本|text|abcdef,b|查找|text|cd\t",
        "文本\ttext.replace\texpr\t替换文本\tPfRt.replace({i:a}, {i:b}, {i:c})\t\ta|文本|text|abc,b|查找|text|a,c|替换为|text|x\t",
        "文本\ttext.upper\texpr\t转大写\tPfRt.upper({i:a})\t\ta|文本|text|abc\t",
        "文本\ttext.lower\texpr\t转小写\tPfRt.lower({i:a})\t\ta|文本|text|ABC\t",
        "文本\ttext.trim\texpr\t去掉首尾空格\tPfRt.trim({i:a})\t\ta|文本|text|abc\t",
        "文本\ttext.split\texpr\t分割文本\tPfRt.split({i:a}, {i:b})\t\ta|文本|text|a|b|c,b|分隔|text||\t",
        "文本\ttext.num\texpr\t文本转数字\tPfRt.num({i:a})\t\ta|文本|text|123\t",
        "文本\ttext.str\texpr\t转成文本\tPfRt.s({i:a})\t\ta|数值|any|0\t",

        // ---------------- 控制 ----------------
        "控制\tcontrol.if\tcontainer\t如果\tif (PfRt.b({i:cond})) {\n{b:then}\n} else {\n{b:else}\n}\t\tcond|条件|bool|true\tthen,else",
        "控制\tcontrol.while\tcontainer\t当…循环\twhile (PfRt.b({i:cond})) {\n{b:body}\n}\t\tcond|条件|bool|true\tbody",
        "控制\tcontrol.repeat\tcontainer\t重复…次\tfor (int __i{u} = 0; __i{u} < PfRt.i({i:n}); __i{u}++) {\n{b:body}\n}\t\tn|次数|num|10\tbody",
        "控制\tcontrol.foreach\tcontainer\t遍历列表\tfor (Object __e{u} : PfRt.lst({i:list})) {\n    PfRt.set(\"{f:name}\", __e{u});\n{b:body}\n}\tname|元素变量|item\tlist|列表|any|0\tbody",
        "控制\tcontrol.break\tstmt\t跳出循环\tbreak;\t\t\t",
        "控制\tcontrol.continue\tstmt\t继续下一次\tcontinue;\t\t\t",
        "控制\tcontrol.log\tstmt\t调试日志\tPfRt.log(PfRt.s({i:text}));\t\ttext|内容|any|hello\t",

        // ---------------- 列表 ----------------
        "列表\tlist.new\texpr\t新建列表\tPfRt.list()\t\t\t",
        "列表\tlist.add\tstmt\t添加元素\tPfRt.ladd({i:list}, {i:value});\t\tlist|列表|any|0,value|元素|any|1\t",
        "列表\tlist.get\texpr\t取元素\tPfRt.lget({i:list}, {i:index})\t\tlist|列表|any|0,index|序号|num|0\t",
        "列表\tlist.set\tstmt\t设置元素\tPfRt.lset({i:list}, {i:index}, {i:value});\t\tlist|列表|any|0,index|序号|num|0,value|值|any|0\t",
        "列表\tlist.remove\tstmt\t删除元素\tPfRt.lremove({i:list}, {i:index});\t\tlist|列表|any|0,index|序号|num|0\t",
        "列表\tlist.size\texpr\t列表长度\tPfRt.lsize({i:list})\t\tlist|列表|any|0\t",
        "列表\tlist.contains\texpr\t包含元素\tPfRt.lhas({i:list}, {i:value})\t\tlist|列表|any|0,value|元素|any|0\t",
        "列表\tlist.join\texpr\t拼接列表\tPfRt.ljoin({i:list}, {i:sep})\t\tlist|列表|any|0,sep|分隔符|text|;\t",

        // ---------------- 颜色 ----------------
        "颜色\tcolor.rgb\texpr\tRGB 颜色\tPfRt.rgb({i:r}, {i:g}, {i:b})\t\tr|红0-255|num|255,g|绿0-255|num|127,b|蓝0-255|num|63\t",
        "颜色\tcolor.hex\texpr\t十六进制颜色\tPfRt.hex({i:a})\t\ta|颜色|text|#FF7F3F\t",
        "颜色\tcolor.random\texpr\t随机颜色\tPfRt.randColor()\t\t\t",

        // ---------------- 时间 ----------------
        "时间\ttime.now\texpr\t当前时间戳\tPfRt.now()\t\t\t",
        "时间\ttime.format\texpr\t格式化时间\tPfRt.timeFmt(\"{f:pat}\")\tpat|格式|yyyy-MM-dd HH:mm:ss\t\t",

        // ---------------- 存储 ----------------
        "存储\tstore.put\tstmt\t保存设置\tPfRt.put(\"{f:key}\", {i:value});\tkey|键名|name\tvalue|值|any|0\t",
        "存储\tstore.get\texpr\t读取设置\tPfRt.get(\"{f:key}\", {i:def})\tkey|键名|name\tdef|默认|any|0\t",
        "存储\tfile.write\tstmt\t写文件\tPfRt.fileWrite(\"{f:name}\", PfRt.s({i:text}));\tname|文件名|note.txt\ttext|内容|any|你好\t",
        "存储\tfile.append\tstmt\t追加文件\tPfRt.fileAppend(\"{f:name}\", PfRt.s({i:text}));\tname|文件名|note.txt\ttext|内容|any|一行\n\t",
        "存储\tfile.read\texpr\t读文件\tPfRt.fileRead(\"{f:name}\")\tname|文件名|note.txt\t\t",
        "存储\tfile.exists\texpr\t文件是否存在\tPfRt.fileExists(\"{f:name}\")\tname|文件名|note.txt\t\t",
        "存储\tfile.delete\tstmt\t删除文件\tPfRt.fileDelete(\"{f:name}\");\tname|文件名|note.txt\t\t",

        // ---------------- 网络 ----------------
        "网络\tnet.get\tcontainer\tGET 请求\tPfRt.httpGet({i:url}, new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\t\turl|网址|text|https://example.com\tbody",
        "网络\tnet.post\tcontainer\tPOST 请求\tPfRt.httpPost({i:url}, PfRt.s({i:body}), new Runnable() {\n    public void run() {\n{b:body}\n    }\n});\t\turl|网址|text|https://example.com,body|提交内容|text|a=1\tbody",
        "网络\tnet.encode\texpr\tURL 编码\tjava.net.URLEncoder.encode(PfRt.s({i:a}), \"UTF-8\")\t\ta|文本|text|你好\t",
        "网络\tnet.decode\texpr\tURL 解码\tjava.net.URLDecoder.decode(PfRt.s({i:a}), \"UTF-8\")\t\ta|文本|text|%E4%BD%A0\t",

        // ---------------- 设备 / 系统 ----------------
        "设备\tdev.vibrate\tstmt\t震动\tPfRt.vibrate({n:ms});\tms|毫秒|200\t\t",
        "设备\tdev.clipSet\tstmt\t复制到剪贴板\tPfRt.clipSet(PfRt.s({i:text}));\t\ttext|内容|any|你好\t",
        "设备\tdev.clipGet\texpr\t读取剪贴板\tPfRt.clipGet()\t\t\t",
        "设备\tdev.battery\texpr\t电量百分比\tPfRt.battery()\t\t\t",
        "设备\tdev.model\texpr\t手机型号\tPfRt.model()\t\t\t",
        "设备\tdev.sw\texpr\t屏幕宽\tPfRt.sw()\t\t\t",
        "设备\tdev.sh\texpr\t屏幕高\tPfRt.sh()\t\t\t",
        "系统\tsys.finish\tstmt\t关闭页面\tPfRt.finish();\t\t\t",

        // ---------------- 媒体 ----------------
        "媒体\tmedia.beep\tstmt\t响提示音\tPfRt.beep();\t\t\t",
        "媒体\tmedia.say\tstmt\t朗读文字\tPfRt.say(PfRt.s({i:text}));\t\ttext|内容|any|你好\t",

        // ---------------- 动画 ----------------
        "动画\tanim.fade\tstmt\t淡入/淡出\tPfRt.fade(\"{f:name}\", {i:to}, PfRt.i({i:ms}));\tname|控件名|label1\tto|透明度|num|1,ms|时长ms|num|300\t",
        "动画\tanim.move\tstmt\t移动\tPfRt.move(\"{f:name}\", {i:dx}, {i:dy}, PfRt.i({i:ms}));\tname|控件名|label1\tdx|横移px|num|50,dy|纵移px|num|0,ms|时长ms|num|300\t",
        "动画\tanim.scale\tstmt\t缩放\tPfRt.scale(\"{f:name}\", {i:to}, PfRt.i({i:ms}));\tname|控件名|label1\tto|倍数|num|1.5,ms|时长ms|num|300\t",
        "动画\tanim.rotate\tstmt\t旋转\tPfRt.rotate(\"{f:name}\", {i:deg}, PfRt.i({i:ms}));\tname|控件名|label1\tdeg|角度|num|360,ms|时长ms|num|300\t",

        // ---------------- 画布 ----------------
        "画布\tgfx.clear\tstmt\t清空画布\tPfRt.gfxClear(\"{f:name}\");\tname|画布名|canvas1\t\t",
        "画布\tgfx.circle\tstmt\t画圆\tPfRt.gfxCircle(\"{f:name}\", {i:x}, {i:y}, {i:r}, PfRt.i({i:color}));\tname|画布名|canvas1\tx|中心X|num|100,y|中心Y|num|100,r|半径|num|40,color|颜色|any|0xFFFF7F3F\t",
        "画布\tgfx.rect\tstmt\t画矩形\tPfRt.gfxRect(\"{f:name}\", {i:x}, {i:y}, {i:w}, {i:h}, PfRt.i({i:color}));\tname|画布名|canvas1\tx|X|num|20,y|Y|num|20,w|宽|num|80,h|高|num|40,color|颜色|any|0xFF4FC3F7\t",
        "画布\tgfx.line\tstmt\t画线\tPfRt.gfxLine(\"{f:name}\", {i:x1}, {i:y1}, {i:x2}, {i:y2}, PfRt.i({i:width}), PfRt.i({i:color}));\tname|画布名|canvas1\tx1|X1|num|10,y1|Y1|num|10,x2|X2|num|100,y2|Y2|num|100,width|粗细|num|4,color|颜色|any|0xFFFFFFFF\t",
        "画布\tgfx.text\tstmt\t画文字\tPfRt.gfxText(\"{f:name}\", {i:x}, {i:y}, PfRt.s({i:text}), PfRt.i({i:size}), PfRt.i({i:color}));\tname|画布名|canvas1\tx|X|num|20,y|Y|num|40,text|文字|text|你好,size|字号|num|24,color|颜色|any|0xFFFFFFFF\t",
    };

    private static final Map<String, Op> BY_ID = new LinkedHashMap<String, Op>();
    private static final List<String> CATS = new ArrayList<String>();

    static {
        for (String line : LINES) {
            if (line.trim().isEmpty() || line.startsWith("#")) {
                continue;
            }
            Op op = new Op(line);
            BY_ID.put(op.id, op);
            if (!CATS.contains(op.cat)) {
                CATS.add(op.cat);
            }
        }
    }

    public static Op get(String id) {
        return BY_ID.get(id);
    }

    public static List<Op> all() {
        return new ArrayList<Op>(BY_ID.values());
    }

    public static List<String> categories() {
        return CATS;
    }

    public static List<Op> inCategory(String cat) {
        List<Op> out = new ArrayList<Op>();
        for (Op op : BY_ID.values()) {
            if (op.cat.equals(cat)) {
                out.add(op);
            }
        }
        return out;
    }

    /** statement-like ops (block palette when a statement slot is selected) */
    public static List<Op> statements() {
        List<Op> out = new ArrayList<Op>();
        for (Op op : BY_ID.values()) {
            if (op.isStmt() || op.isContainer()) {
                out.add(op);
            }
        }
        return out;
    }

    /** top-level ops: events plus statements */
    public static List<Op> topLevel() {
        List<Op> out = new ArrayList<Op>();
        for (Op op : BY_ID.values()) {
            out.add(op);
        }
        return out;
    }

    public static List<Op> expressions() {
        List<Op> out = new ArrayList<Op>();
        for (Op op : BY_ID.values()) {
            if (op.isExpr()) {
                out.add(op);
            }
        }
        return out;
    }
}
