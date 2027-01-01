package {{PKG}};

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runtime used by visually programmed apps (blocks / node graphs).
 * Every value travels as Object so the visual data doesn't need types.
 */
public final class PfRt {

    public static Activity act;
    public static LinearLayout root;
    public static Runnable back;
    static Handler H = new Handler(Looper.getMainLooper());
    static float D = 1f;
    static TextToSpeech tts;

    public static final HashMap<String, Object> vars = new HashMap<String, Object>();
    public static final LinkedHashMap<String, View> views = new LinkedHashMap<String, View>();

    /* -------------------------------- lifecycle -------------------------------- */

    public static void init(Activity a, String title) {
        act = a;
        D = a.getResources().getDisplayMetrics().density;
        a.setTitle(title);
        ScrollView sc = new ScrollView(a);
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(14);
        root.setPadding(p, p, p, p);
        root.setBackgroundColor(Color.rgb(250, 250, 252));
        sc.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        a.setContentView(sc);
    }

    public static int dp(float v) {
        return (int) (v * D + 0.5f);
    }

    /* --------------------------------- values --------------------------------- */

    public static Object v(String n) {
        Object o = vars.get(n);
        return o == null ? "" : o;
    }

    public static void set(String n, Object o) {
        vars.put(n, o);
    }

    public static boolean has(String n) {
        return vars.containsKey(n);
    }

    public static String s(Object o) {
        if (o == null) {
            return "";
        }
        if (o instanceof Double) {
            double d = (Double) o;
            if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                return String.valueOf((long) d);
            }
        }
        return String.valueOf(o);
    }

    public static double d(Object o) {
        if (o instanceof Number) {
            return ((Number) o).doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(o).trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    public static int i(Object o) {
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        try {
            return (int) Double.parseDouble(String.valueOf(o).trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    public static boolean b(Object o) {
        if (o instanceof Boolean) {
            return (Boolean) o;
        }
        if (o instanceof Number) {
            return ((Number) o).doubleValue() != 0;
        }
        String t = String.valueOf(o).trim();
        return "true".equalsIgnoreCase(t) || "1".equals(t) || "yes".equalsIgnoreCase(t);
    }

    public static Object num(Object o) {
        return d(o);
    }

    /* --------------------------------- math ---------------------------------- */

    public static Object op(String o, Object a, Object c) {
        if ("+".equals(o) && isText(a) || "+".equals(o) && isText(c)) {
            return s(a) + s(c);
        }
        double x = d(a);
        double y = d(c);
        if ("+".equals(o) || "加".equals(o)) {
            return x + y;
        }
        if ("-".equals(o) || "-".equals(o) || "减".equals(o)) {
            return x - y;
        }
        if ("*".equals(o) || "×".equals(o) || "乘".equals(o)) {
            return x * y;
        }
        if ("/".equals(o) || "÷".equals(o) || "除".equals(o)) {
            return y == 0 ? 0 : x / y;
        }
        if ("%".equals(o) || "取余".equals(o)) {
            return y == 0 ? 0 : x % y;
        }
        return x + y;
    }

    private static boolean isText(Object o) {
        return o instanceof String;
    }

    public static Object neg(Object a) {
        return -d(a);
    }

    public static Object mfn(String fn, Object a) {
        double x = d(a);
        if ("abs".equals(fn) || "绝对值".equals(fn)) {
            return Math.abs(x);
        }
        if ("round".equals(fn) || "四舍五入".equals(fn)) {
            return Math.round(x);
        }
        if ("floor".equals(fn) || "向下取整".equals(fn)) {
            return Math.floor(x);
        }
        if ("ceil".equals(fn) || "向上取整".equals(fn)) {
            return Math.ceil(x);
        }
        if ("sqrt".equals(fn) || "平方根".equals(fn)) {
            return Math.sqrt(x);
        }
        if ("sin".equals(fn)) {
            return Math.sin(x);
        }
        if ("cos".equals(fn)) {
            return Math.cos(x);
        }
        if ("tan".equals(fn)) {
            return Math.tan(x);
        }
        return x;
    }

    public static Object pow(Object a, Object c) {
        return Math.pow(d(a), d(c));
    }

    public static Object min(Object a, Object c) {
        return Math.min(d(a), d(c));
    }

    public static Object max(Object a, Object c) {
        return Math.max(d(a), d(c));
    }

    public static Object rand(Object a, Object c) {
        double lo = d(a);
        double hi = d(c);
        if (hi < lo) {
            double t = lo;
            lo = hi;
            hi = t;
        }
        return Math.floor(Math.random() * (hi - lo + 1) + lo);
    }

    /* -------------------------------- strings -------------------------------- */

    public static Object len(Object a) {
        if (a instanceof List) {
            return (double) ((List<?>) a).size();
        }
        return (double) s(a).length();
    }

    public static Object sub(Object a, Object b, Object c) {
        String t = s(a);
        int from = Math.max(0, Math.min(t.length(), i(b)));
        int to = Math.max(from, Math.min(t.length(), i(c)));
        return t.substring(from, to);
    }

    public static Object contains(Object a, Object b) {
        if (a instanceof List) {
            return ((List<?>) a).contains(b);
        }
        return s(a).contains(s(b));
    }

    public static Object replace(Object a, Object b, Object c) {
        return s(a).replace(s(b), s(c));
    }

    public static Object upper(Object a) {
        return s(a).toUpperCase(Locale.ROOT);
    }

    public static Object lower(Object a) {
        return s(a).toLowerCase(Locale.ROOT);
    }

    public static Object trim(Object a) {
        return s(a).trim();
    }

    public static Object split(Object a, Object b) {
        List<Object> out = new ArrayList<Object>();
        String sep = s(b);
        String t = s(a);
        if (sep.isEmpty()) {
            for (int k = 0; k < t.length(); k++) {
                out.add(String.valueOf(t.charAt(k)));
            }
        } else {
            for (String p : t.split(java.util.regex.Pattern.quote(sep))) {
                out.add(p);
            }
        }
        return out;
    }

    /* --------------------------------- logic ---------------------------------- */

    public static Object cmp(String o, Object a, Object c) {
        int k;
        if (a instanceof Number || c instanceof Number) {
            double x = d(a);
            double y = d(c);
            k = Double.compare(x, y);
        } else {
            k = s(a).compareTo(s(c));
        }
        if ("==".equals(o) || "等于".equals(o)) {
            return k == 0;
        }
        if ("!=".equals(o) || "不等于".equals(o)) {
            return k != 0;
        }
        if ("<".equals(o) || "小于".equals(o)) {
            return k < 0;
        }
        if (">".equals(o) || "大于".equals(o)) {
            return k > 0;
        }
        if ("<=".equals(o) || "小于等于".equals(o)) {
            return k <= 0;
        }
        if (">=".equals(o) || "大于等于".equals(o)) {
            return k >= 0;
        }
        return k == 0;
    }

    public static Object lop(String o, Object a, Object c) {
        if ("or".equals(o) || "或者".equals(o) || "||".equals(o)) {
            return b(a) || b(c);
        }
        return b(a) && b(c);
    }

    public static Object not(Object a) {
        return !b(a);
    }

    /* ---------------------------------- lists --------------------------------- */

    public static Object list() {
        return new ArrayList<Object>();
    }

    /** used by the 遍历列表 block: anything that is not a list is wrapped as a one element list */
    public static List<Object> lst(Object o) {
        return asList(o);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object o) {
        if (o instanceof List) {
            return (List<Object>) o;
        }
        List<Object> l = new ArrayList<Object>();
        l.add(o);
        return l;
    }

    public static Object ladd(Object l, Object value) {
        asList(l).add(value);
        return l;
    }

    public static Object lget(Object l, Object idx) {
        List<Object> a = asList(l);
        int k = i(idx);
        return k >= 0 && k < a.size() ? a.get(k) : "";
    }

    public static Object lset(Object l, Object idx, Object value) {
        List<Object> a = asList(l);
        int k = i(idx);
        if (k >= 0 && k < a.size()) {
            a.set(k, value);
        }
        return value;
    }

    public static Object lremove(Object l, Object idx) {
        List<Object> a = asList(l);
        int k = i(idx);
        if (k >= 0 && k < a.size()) {
            a.remove(k);
        }
        return l;
    }

    public static Object lsize(Object l) {
        return (double) asList(l).size();
    }

    public static Object lhas(Object l, Object value) {
        return asList(l).contains(value);
    }

    public static Object ljoin(Object l, Object sep) {
        List<Object> a = asList(l);
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < a.size(); k++) {
            if (k > 0) {
                sb.append(s(sep));
            }
            sb.append(s(a.get(k)));
        }
        return sb.toString();
    }

    /* --------------------------------- colors --------------------------------- */

    public static Object rgb(Object r, Object g, Object b) {
        return Color.rgb(clamp(i(r)), clamp(i(g)), clamp(i(b))) | 0xFF000000;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    public static Object hex(Object a) {
        try {
            String t = s(a).trim();
            if (t.startsWith("#")) {
                t = t.substring(1);
            }
            if (t.length() == 6) {
                t = "FF" + t;
            }
            return (int) Long.parseLong(t, 16);
        } catch (Throwable e) {
            return 0xFFFF7F3F;
        }
    }

    public static Object randColor() {
        return 0xFF000000 | (int) (Math.random() * 0xFFFFFF);
    }

    /* ---------------------------------- time ---------------------------------- */

    public static Object now() {
        return (double) System.currentTimeMillis();
    }

    public static Object timeFmt(String pat) {
        return new SimpleDateFormat(pat, Locale.getDefault()).format(new Date());
    }

    /* ---------------------------------- UI ------------------------------------ */

    private static void add(View v, String name) {
        if (name != null && name.length() > 0) {
            views.put(name, v);
        }
        if (root != null) {
            root.addView(v);
        }
    }

    private static LinearLayout.LayoutParams lp() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static void uiText(String name, String text) {
        TextView t = new TextView(act);
        t.setText(text);
        t.setTextSize(16);
        t.setPadding(0, dp(6), 0, dp(6));
        add(t, name);
    }

    public static void uiButton(String name, String text) {
        Button btn = new Button(act);
        btn.setText(text);
        btn.setAllCaps(false);
        add(btn, name);
    }

    public static void uiInput(String name, String hint) {
        EditText e = new EditText(act);
        e.setHint(hint);
        e.setSingleLine(true);
        add(e, name);
    }

    public static void uiCheck(String name, String text) {
        CheckBox c = new CheckBox(act);
        c.setText(text);
        add(c, name);
    }

    public static void uiProgress(String name) {
        ProgressBar p = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        p.setMax(100);
        p.setProgress(0);
        add(p, name);
    }

    public static void uiImage(String name, String res) {
        ImageView iv = new ImageView(act);
        int id = act.getResources().getIdentifier(res, "mipmap", act.getPackageName());
        if (id == 0) {
            id = act.getResources().getIdentifier(res, "drawable", act.getPackageName());
        }
        if (id == 0) {
            id = act.getResources().getIdentifier(res, "mipmap", "android");
        }
        if (id != 0) {
            iv.setImageResource(id);
        }
        iv.setAdjustViewBounds(true);
        add(iv, name);
    }

    public static void uiSpace(Object h) {
        View v = new View(act);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0, i(h)));
        v.setLayoutParams(p);
        if (root != null) {
            root.addView(v);
        }
    }

    public static void canvas(String name, Object h) {
        GfxView g = new GfxView(act);
        g.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(dp(40), i(h))));
        add(g, name);
    }

    private static View view(String name) {
        View v = views.get(name);
        if (v == null) {
            Log.w("PfRt", "no view named " + name);
        }
        return v;
    }

    public static Object uiGetText(String name) {
        View v = view(name);
        if (v instanceof TextView) {
            return ((TextView) v).getText().toString();
        }
        return "";
    }

    public static void uiSetText(String name, Object text) {
        View v = view(name);
        if (v instanceof TextView) {
            ((TextView) v).setText(s(text));
        }
    }

    public static Object uiChecked(String name) {
        View v = view(name);
        return v instanceof CheckBox && ((CheckBox) v).isChecked();
    }

    public static void uiSetChecked(String name, boolean checked) {
        View v = view(name);
        if (v instanceof CheckBox) {
            ((CheckBox) v).setChecked(checked);
        }
    }

    public static void uiVisible(String name, boolean visible) {
        View v = view(name);
        if (v != null) {
            v.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    public static void uiEnabled(String name, boolean enabled) {
        View v = view(name);
        if (v != null) {
            v.setEnabled(enabled);
        }
    }

    public static void uiColor(String name, int color) {
        View v = view(name);
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(color);
        }
    }

    public static void uiBg(String name, int color) {
        View v = view(name);
        if (v != null) {
            v.setBackgroundColor(color);
        }
    }

    public static void uiProgressSet(String name, int value) {
        View v = view(name);
        if (v instanceof ProgressBar) {
            ((ProgressBar) v).setProgress(Math.max(0, Math.min(100, value)));
        }
    }

    public static void uiClear() {
        if (root != null) {
            root.removeAllViews();
        }
        views.clear();
    }

    public static void toast(String text) {
        Toast.makeText(act, text, Toast.LENGTH_SHORT).show();
    }

    public static void dialog(String title, String text) {
        new AlertDialog.Builder(act).setTitle(title).setMessage(text)
                .setPositiveButton("好", null).show();
    }

    public static void setTitle(String t) {
        if (act != null) {
            act.setTitle(t);
        }
    }

    /* --------------------------------- events --------------------------------- */

    public static void onClick(String name, final Runnable r) {
        View v = view(name);
        if (v != null) {
            v.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View x) {
                    r.run();
                }
            });
        }
    }

    public static void onLongClick(String name, final Runnable r) {
        View v = view(name);
        if (v != null) {
            v.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View x) {
                    r.run();
                    return true;
                }
            });
        }
    }

    public static void onChange(String name, final Runnable r) {
        View v = view(name);
        if (v instanceof EditText) {
            ((EditText) v).addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void afterTextChanged(Editable e) {
                    set("text", e.toString());
                    r.run();
                }
            });
        }
    }

    public static void every(final Object ms, final Runnable r) {
        final long period = Math.max(30, i(ms));
        H.postDelayed(new Runnable() {
            @Override
            public void run() {
                r.run();
                H.postDelayed(this, period);
            }
        }, period);
    }

    public static void once(final Object ms, final Runnable r) {
        H.postDelayed(r, Math.max(0, i(ms)));
    }

    public static void onBack(Runnable r) {
        back = r;
    }

    public static void onAccel(final Runnable r) {
        try {
            final android.hardware.SensorManager sm = (android.hardware.SensorManager)
                    act.getSystemService(Context.SENSOR_SERVICE);
            final android.hardware.Sensor sensor = sm.getDefaultSensor(
                    android.hardware.Sensor.TYPE_ACCELEROMETER);
            if (sensor == null) {
                return;
            }
            final long[] last = {0};
            sm.registerListener(new android.hardware.SensorEventListener() {
                @Override
                public void onSensorChanged(android.hardware.SensorEvent e) {
                    long now = System.currentTimeMillis();
                    if (now - last[0] < 150) {
                        return;
                    }
                    last[0] = now;
                    final float x = e.values[0];
                    final float y = e.values[1];
                    final float z = e.values[2];
                    H.post(new Runnable() {
                        @Override
                        public void run() {
                            set("ax", (double) x);
                            set("ay", (double) y);
                            set("az", (double) z);
                            r.run();
                        }
                    });
                }

                @Override
                public void onAccuracyChanged(android.hardware.Sensor s, int a) {
                }
            }, sensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
        } catch (Throwable t) {
            Log.w("PfRt", "accel: " + t);
        }
    }

    /* --------------------------------- network -------------------------------- */

    public static void httpGet(final String url, final Runnable cb) {
        request(url, null, cb);
    }

    public static void httpPost(final String url, final String body, final Runnable cb) {
        request(url, body == null ? "" : body, cb);
    }

    private static void request(final String url, final String body, final Runnable cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String result = "";
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(15000);
                    if (body != null) {
                        c.setRequestMethod("POST");
                        c.setDoOutput(true);
                        c.getOutputStream().write(body.getBytes("UTF-8"));
                    }
                    int code = c.getResponseCode();
                    InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    if (in != null) {
                        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                        }
                        in.close();
                        result = bos.toString("UTF-8");
                    }
                    c.disconnect();
                } catch (Throwable t) {
                    result = "错误: " + t;
                }
                final String out = result;
                H.post(new Runnable() {
                    @Override
                    public void run() {
                        set("result", out);
                        if (cb != null) {
                            cb.run();
                        }
                    }
                });
            }
        }).start();
    }

    /* --------------------------------- device --------------------------------- */

    public static void vibrate(Object ms) {
        try {
            Vibrator v = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) {
                v.vibrate(Math.max(10, i(ms)));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void clipSet(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("pf", text));
            }
        } catch (Throwable ignored) {
        }
    }

    public static Object clipGet() {
        try {
            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(act);
                return t == null ? "" : t.toString();
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static Object battery() {
        try {
            Intent i = act.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i != null) {
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) {
                    return (double) (level * 100 / scale);
                }
            }
        } catch (Throwable ignored) {
        }
        return 0d;
    }

    public static Object model() {
        return android.os.Build.MODEL;
    }

    public static Object sw() {
        return (double) act.getResources().getDisplayMetrics().widthPixels;
    }

    public static Object sh() {
        return (double) act.getResources().getDisplayMetrics().heightPixels;
    }

    public static void log(String text) {
        Log.i("PfRt", text);
    }

    public static void finish() {
        if (act != null) {
            act.finish();
        }
    }

    /* ---------------------------------- media --------------------------------- */

    public static void beep() {
        try {
            android.media.Ringtone r = android.media.RingtoneManager.getRingtone(act,
                    android.media.RingtoneManager.getDefaultUri(
                            android.media.RingtoneManager.TYPE_NOTIFICATION));
            if (r != null) {
                r.play();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void say(String text) {
        try {
            if (tts == null) {
                tts = new TextToSpeech(act, new TextToSpeech.OnInitListener() {
                    @Override
                    public void onInit(int status) {
                    }
                });
            }
            tts.speak(text, TextToSpeech.QUEUE_ADD, null);
        } catch (Throwable ignored) {
        }
    }

    /* -------------------------------- animation ------------------------------- */

    private static void anim(String name) {
        View v = view(name);
        if (v != null) {
            v.animate().cancel();
        }
    }

    public static void fade(String name, Object to, Object ms) {
        View v = view(name);
        if (v != null) {
            v.animate().alpha((float) d(to)).setDuration(Math.max(0, i(ms))).start();
        }
    }

    public static void move(String name, Object dx, Object dy, Object ms) {
        View v = view(name);
        if (v != null) {
            v.animate().translationX((float) d(dx)).translationY((float) d(dy))
                    .setDuration(Math.max(0, i(ms))).start();
        }
    }

    public static void scale(String name, Object to, Object ms) {
        View v = view(name);
        if (v != null) {
            float s = (float) d(to);
            v.animate().scaleX(s).scaleY(s).setDuration(Math.max(0, i(ms))).start();
        }
    }

    public static void rotate(String name, Object deg, Object ms) {
        View v = view(name);
        if (v != null) {
            v.animate().rotation((float) d(deg)).setDuration(Math.max(0, i(ms))).start();
        }
    }

    /* --------------------------------- storage -------------------------------- */

    public static void put(String key, Object value) {
        SharedPreferences sp = act.getSharedPreferences("pf_store", Context.MODE_PRIVATE);
        sp.edit().putString(key, s(value)).apply();
    }

    public static Object get(String key, Object def) {
        SharedPreferences sp = act.getSharedPreferences("pf_store", Context.MODE_PRIVATE);
        String v = sp.getString(key, null);
        return v == null ? def : v;
    }

    public static void fileWrite(String name, String text) {
        try {
            FileOutputStream f = act.openFileOutput(name, Context.MODE_PRIVATE);
            f.write(text.getBytes("UTF-8"));
            f.close();
        } catch (Throwable t) {
            Log.w("PfRt", "fileWrite: " + t);
        }
    }

    public static void fileAppend(String name, String text) {
        try {
            FileOutputStream f = act.openFileOutput(name, Context.MODE_APPEND);
            f.write(text.getBytes("UTF-8"));
            f.close();
        } catch (Throwable t) {
            Log.w("PfRt", "fileAppend: " + t);
        }
    }

    public static Object fileRead(String name) {
        try {
            InputStream in = act.openFileInput(name);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            in.close();
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public static Object fileExists(String name) {
        return new java.io.File(act.getFilesDir(), name).exists();
    }

    public static void fileDelete(String name) {
        new java.io.File(act.getFilesDir(), name).delete();
    }

    /* --------------------------------- graphics ------------------------------- */

    private static GfxView gfx(String name) {
        View v = view(name);
        return v instanceof GfxView ? (GfxView) v : null;
    }

    public static void gfxClear(String name) {
        GfxView g = gfx(name);
        if (g != null) {
            g.shapes.clear();
            g.invalidate();
        }
    }

    public static void gfxCircle(String name, Object x, Object y, Object r, Object color) {
        GfxView g = gfx(name);
        if (g != null) {
            g.shapes.add(new float[]{0, (float) d(x), (float) d(y), (float) d(r), i(color)});
            g.invalidate();
        }
    }

    public static void gfxRect(String name, Object x, Object y, Object w, Object h, Object color) {
        GfxView g = gfx(name);
        if (g != null) {
            g.shapes.add(new float[]{1, (float) d(x), (float) d(y), (float) d(w), (float) d(h), i(color)});
            g.invalidate();
        }
    }

    public static void gfxLine(String name, Object x1, Object y1, Object x2, Object y2, Object width,
                               Object color) {
        GfxView g = gfx(name);
        if (g != null) {
            g.shapes.add(new float[]{2, (float) d(x1), (float) d(y1), (float) d(x2), (float) d(y2),
                    (float) Math.max(1, d(width)), i(color)});
            g.invalidate();
        }
    }

    public static void gfxText(String name, Object x, Object y, Object text, Object size,
                               Object color) {
        GfxView g = gfx(name);
        if (g != null) {
            g.texts.add(new Object[]{(float) d(x), (float) d(y), s(text), (float) d(size), i(color)});
            g.invalidate();
        }
    }

    /** simple immediate-mode canvas used by the 画布 blocks */
    public static class GfxView extends View {
        public final List<float[]> shapes = new ArrayList<float[]>();
        public final List<Object[]> texts = new ArrayList<Object[]>();
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);

        public GfxView(Context c) {
            super(c);
            setBackgroundColor(0xFF101820);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            p.setStyle(Paint.Style.FILL);
            for (float[] s : shapes) {
                p.setColor((int) s[s.length - 1]);
                if (s[0] == 0) {
                    canvas.drawCircle(s[1], s[2], s[3], p);
                } else if (s[0] == 1) {
                    canvas.drawRect(s[1], s[2], s[1] + s[3], s[2] + s[4], p);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(s[5]);
                    canvas.drawLine(s[1], s[2], s[3], s[4], p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
            for (Object[] t : texts) {
                tp.setColor((Integer) t[4]);
                tp.setTextSize((Float) t[3]);
                tp.setTypeface(Typeface.DEFAULT);
                canvas.drawText((String) t[2], (Float) t[0], (Float) t[1], tp);
            }
        }
    }

    private PfRt() {
    }
}
