package com.pocketforge.ide.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Renders {@code res/layout/*.xml} for the in-app preview without LayoutInflater
 * (plain XML has no resource table, so the framework inflater cannot resolve most
 * attributes).  The mapping mirrors the engine's XML→Java transpiler, so what you see
 * here is what the generated APK will show.
 */
public final class XmlPreview {

    private static final String NS = "http://schemas.android.com/apk/res/android";

    private final Context ctx;
    private final Map<String, String> strings = new HashMap<String, String>();
    private final Map<String, Integer> colors = new HashMap<String, Integer>();
    private final Map<String, String> dimens = new HashMap<String, String>();
    /** "drawable/name" and "mipmap/name" -> file */
    private final Map<String, File> images = new HashMap<String, File>();
    private final List<String> warnings = new ArrayList<String>();

    private XmlPreview(Context ctx) {
        this.ctx = ctx;
    }

    public static View inflate(Context ctx, File layoutXml, File projectDir, List<String> warningsOut)
            throws Exception {
        XmlPreview p = new XmlPreview(ctx);
        p.loadValues(projectDir);
        p.loadImages(projectDir);
        Document doc = parse(layoutXml);
        View v = p.build(doc.getDocumentElement());
        if (warningsOut != null) {
            warningsOut.addAll(p.warnings);
        }
        return v;
    }

    private static Document parse(File f) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        DocumentBuilder db = dbf.newDocumentBuilder();
        return db.parse(f);
    }

    private void loadValues(File projectDir) {
        File dir = new File(projectDir, "res/values");
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (!f.getName().endsWith(".xml")) {
                continue;
            }
            try {
                Document doc = parse(f);
                readValues(doc, "string");
                readValues(doc, "color");
                readValues(doc, "dimen");
            } catch (Exception ignored) {
            }
        }
    }

    private void readValues(Document doc, String tag) {
        NodeList nodes = doc.getElementsByTagName(tag);
        for (int i = 0; i < nodes.getLength(); i++) {
            Element e = (Element) nodes.item(i);
            String name = e.getAttribute("name");
            String value = e.getTextContent();
            if ("string".equals(tag)) {
                strings.put(name, value);
            } else if ("color".equals(tag)) {
                colors.put(name, colorLiteral(value));
            } else {
                dimens.put(name, value.trim());
            }
        }
    }

    private void loadImages(File projectDir) {
        File res = new File(projectDir, "res");
        File[] dirs = res.listFiles();
        if (dirs == null) {
            return;
        }
        for (File dir : dirs) {
            if (!dir.isDirectory()) {
                continue;
            }
            String dirName = dir.getName();
            int dash = dirName.indexOf('-');
            String type = dash > 0 ? dirName.substring(0, dash) : dirName;
            if (!"drawable".equals(type) && !"mipmap".equals(type)) {
                continue;
            }
            File[] files = dir.listFiles();
            if (files == null) {
                continue;
            }
            for (File f : files) {
                String n = f.getName();
                int dot = n.lastIndexOf('.');
                String base = dot > 0 ? n.substring(0, dot) : n;
                if (!images.containsKey(type + "/" + base)) {
                    images.put(type + "/" + base, f);
                }
            }
        }
    }

    private File imageFor(String ref) {
        String s = ref.trim();
        if (s.startsWith("@drawable/")) {
            return images.get("drawable/" + s.substring(10));
        }
        if (s.startsWith("@mipmap/")) {
            return images.get("mipmap/" + s.substring(8));
        }
        return null;
    }

    /* ---------------------------------- build ---------------------------------- */

    private View build(Element el) {
        String tag = tag(el);
        if ("include".equals(tag)) {
            return null;
        }
        if ("Space".equals(tag) || "space".equals(tag)) {
            tag = "Space";
        }
        View v = create(tag);
        if (v == null) {
            return null;
        }
        apply(v, tag, attrs(el));
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (Element kid : kids(el)) {
                View child = build(kid);
                if (child != null) {
                    vg.addView(child, params(vg, attrs(kid)));
                }
            }
        }
        return v;
    }

    private View create(String tag) {
        if (tag.contains(".")) {
            try {
                Class<?> c = Class.forName(tag);
                return (View) c.getConstructor(Context.class).newInstance(ctx);
            } catch (Exception e) {
                warnings.add("无法预览自定义控件 " + tag);
                return null;
            }
        }
        switch (tag) {
            case "View":
                return new View(ctx);
            case "ViewGroup":
                return new android.widget.FrameLayout(ctx);
            case "WebView":
                return new android.webkit.WebView(ctx);
            case "Space":
                return new android.widget.Space(ctx);
            default:
                break;
        }
        try {
            Class<?> c = Class.forName("android.widget." + tag);
            return (View) c.getConstructor(Context.class).newInstance(ctx);
        } catch (Exception e) {
            warnings.add("暂不支持预览控件 " + tag);
            return null;
        }
    }

    @SuppressWarnings("ResourceType")
    private void apply(View v, String tag, Map<String, String> a) {
        v.setBackgroundColor(Color.TRANSPARENT);
        int padL = 0, padT = 0, padR = 0, padB = 0;
        boolean padded = false;
        for (Map.Entry<String, String> e : a.entrySet()) {
            String k = e.getKey();
            String val = e.getValue();
            if (k.startsWith("layout_") || "id".equals(k)) {
                continue;
            }
            switch (k) {
                case "padding":
                    padL = padT = padR = padB = px(val);
                    padded = true;
                    break;
                case "paddingLeft":
                case "paddingStart":
                    padL = px(val);
                    padded = true;
                    break;
                case "paddingTop":
                    padT = px(val);
                    padded = true;
                    break;
                case "paddingRight":
                case "paddingEnd":
                    padR = px(val);
                    padded = true;
                    break;
                case "paddingBottom":
                    padB = px(val);
                    padded = true;
                    break;
                case "background": {
                    File img = imageFor(val);
                    if (img != null) {
                        applyBitmap(v, img, true);
                    } else {
                        v.setBackgroundColor(color(val));
                    }
                    break;
                }
                case "text":
                    if (v instanceof TextView) {
                        ((TextView) v).setText(str(val));
                    }
                    break;
                case "hint":
                    if (v instanceof TextView) {
                        ((TextView) v).setHint(str(val));
                    }
                    break;
                case "textSize":
                    if (v instanceof TextView) {
                        ((TextView) v).setTextSize(TypedValue.COMPLEX_UNIT_SP, num(val, 14f));
                    }
                    break;
                case "textColor":
                    if (v instanceof TextView) {
                        ((TextView) v).setTextColor(color(val));
                    }
                    break;
                case "textStyle": {
                    if (v instanceof TextView) {
                        String lv = val.toLowerCase(Locale.US);
                        int style = 0;
                        if (lv.contains("bold")) {
                            style |= Typeface.BOLD;
                        }
                        if (lv.contains("italic")) {
                            style |= Typeface.ITALIC;
                        }
                        ((TextView) v).setTypeface(null, style);
                    }
                    break;
                }
                case "textAllCaps":
                    if (v instanceof TextView) {
                        ((TextView) v).setAllCaps(!"false".equalsIgnoreCase(val.trim()));
                    }
                    break;
                case "singleLine":
                    if (v instanceof TextView) {
                        ((TextView) v).setSingleLine(!"false".equalsIgnoreCase(val.trim()));
                    }
                    break;
                case "maxLines":
                    if (v instanceof TextView) {
                        ((TextView) v).setMaxLines((int) num(val, 1f));
                    }
                    break;
                case "inputType":
                    if (v instanceof TextView) {
                        ((TextView) v).setInputType(inputType(val));
                    }
                    break;
                case "gravity":
                    if (v instanceof TextView) {
                        ((TextView) v).setGravity(gravity(val));
                    } else if (v instanceof LinearLayout) {
                        ((LinearLayout) v).setGravity(gravity(val));
                    }
                    break;
                case "orientation":
                    if (v instanceof LinearLayout) {
                        ((LinearLayout) v).setOrientation("horizontal".equalsIgnoreCase(val.trim())
                                ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                    }
                    break;
                case "checked":
                    if (v instanceof android.widget.Checkable) {
                        ((android.widget.Checkable) v).setChecked(!"false".equalsIgnoreCase(val.trim()));
                    }
                    break;
                case "progress":
                    if (v instanceof ProgressBar) {
                        ((ProgressBar) v).setProgress((int) num(val, 0f));
                    }
                    break;
                case "max":
                    if (v instanceof ProgressBar) {
                        ((ProgressBar) v).setMax((int) num(val, 100f));
                    } else if (v instanceof SeekBar) {
                        ((SeekBar) v).setMax((int) num(val, 100f));
                    }
                    break;
                case "indeterminate":
                    if (v instanceof ProgressBar) {
                        ((ProgressBar) v).setIndeterminate(!"false".equalsIgnoreCase(val.trim()));
                    }
                    break;
                case "alpha":
                    v.setAlpha(num(val, 1f));
                    break;
                case "elevation":
                    v.setElevation(px(val));
                    break;
                case "visibility":
                    v.setVisibility(visibility(val));
                    break;
                case "clickable":
                    v.setClickable(!"false".equalsIgnoreCase(val.trim()));
                    break;
                case "enabled":
                    v.setEnabled(!"false".equalsIgnoreCase(val.trim()));
                    break;
                case "src":
                    if (v instanceof ImageView) {
                        File img = imageFor(val);
                        if (img != null) {
                            applyBitmap(v, img, false);
                        }
                    }
                    break;
                case "scaleType":
                    if (v instanceof ImageView) {
                        ((ImageView) v).setScaleType(scaleType(val));
                    }
                    break;
                case "onClick":
                    v.setTag(val);
                    break;
                case "contentDescription":
                    v.setContentDescription(str(val));
                    break;
                default:
                    break;
            }
        }
        if (padded) {
            v.setPadding(padL, padT, padR, padB);
        }
    }

    private ViewGroup.LayoutParams params(ViewGroup parent, Map<String, String> a) {
        int w = dim(a.get("layout_width"));
        int h = dim(a.get("layout_height"));
        ViewGroup.LayoutParams lp;
        if (parent instanceof LinearLayout) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
            String weight = a.get("layout_weight");
            if (weight != null) {
                try {
                    p.weight = Float.parseFloat(weight.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            String lg = a.get("layout_gravity");
            if (lg != null) {
                p.gravity = gravity(lg);
            }
            margins(a, p);
            lp = p;
        } else if (parent instanceof RelativeLayout) {
            RelativeLayout.LayoutParams p = new RelativeLayout.LayoutParams(w, h);
            margins(a, p);
            lp = p;
        } else {
            ViewGroup.MarginLayoutParams p = new ViewGroup.MarginLayoutParams(w, h);
            margins(a, p);
            lp = p;
        }
        return lp;
    }

    private void margins(Map<String, String> a, ViewGroup.MarginLayoutParams p) {
        String all = a.get("layout_margin");
        int def = all == null ? 0 : px(all);
        int l = a.containsKey("layout_marginLeft") ? px(a.get("layout_marginLeft"))
                : a.containsKey("layout_marginStart") ? px(a.get("layout_marginStart")) : def;
        int t = a.containsKey("layout_marginTop") ? px(a.get("layout_marginTop")) : def;
        int r = a.containsKey("layout_marginRight") ? px(a.get("layout_marginRight"))
                : a.containsKey("layout_marginEnd") ? px(a.get("layout_marginEnd")) : def;
        int b = a.containsKey("layout_marginBottom") ? px(a.get("layout_marginBottom")) : def;
        p.setMargins(l, t, r, b);
    }

    /* --------------------------------- helpers -------------------------------- */

    private static String tag(Element el) {
        String t = el.getLocalName();
        if (t == null || t.length() == 0) {
            t = el.getNodeName();
        }
        int colon = t.indexOf(':');
        return colon >= 0 ? t.substring(colon + 1) : t;
    }

    private static Map<String, String> attrs(Element el) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        NamedNodeMap map = el.getAttributes();
        for (int i = 0; i < map.getLength(); i++) {
            Node a = map.item(i);
            String name = a.getNodeName();
            if (name.startsWith("xmlns")) {
                continue;
            }
            if (NS.equals(a.getNamespaceURI())) {
                out.put(a.getLocalName(), a.getNodeValue());
            } else if (!name.contains(":")) {
                out.put(name, a.getNodeValue());
            }
        }
        return out;
    }

    private static List<Element> kids(Element el) {
        List<Element> out = new ArrayList<Element>();
        NodeList nl = el.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            Node n = nl.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                out.add((Element) n);
            }
        }
        return out;
    }

    /** resolves {@code @dimen/name} to its raw value. */
    private String deref(String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim();
        if (s.startsWith("@dimen/")) {
            String val = dimens.get(s.substring(7));
            return val != null ? val : "0dp";
        }
        return v;
    }

    private void applyBitmap(View v, File image, boolean asBackground) {
        try {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(image.getAbsolutePath());
            if (bmp == null) {
                warnings.add("图片无法解码: " + image.getName());
                return;
            }
            android.graphics.drawable.BitmapDrawable d =
                    new android.graphics.drawable.BitmapDrawable(ctx.getResources(), bmp);
            if (asBackground) {
                v.setBackground(d);
            } else if (v instanceof ImageView) {
                ((ImageView) v).setImageBitmap(bmp);
            }
        } catch (Throwable t) {
            warnings.add("图片加载失败: " + image.getName());
        }
    }

    private int px(String v) {
        String s = deref(v).trim().toLowerCase(Locale.US);
        float mult = 1f;
        if (s.endsWith("dp") || s.endsWith("dip")) {
            s = s.substring(0, s.length() - (s.endsWith("dip") ? 3 : 2));
            mult = ctx.getResources().getDisplayMetrics().density;
        } else if (s.endsWith("sp")) {
            s = s.substring(0, s.length() - 2);
            mult = ctx.getResources().getDisplayMetrics().scaledDensity;
        } else if (s.endsWith("px")) {
            s = s.substring(0, s.length() - 2);
        }
        try {
            return (int) (Float.parseFloat(s.trim()) * mult + 0.5f);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static float numRaw(String v, float def) {
        String s = v.trim().toLowerCase(Locale.US);
        for (String unit : new String[]{"dp", "dip", "sp", "px"}) {
            if (s.endsWith(unit)) {
                s = s.substring(0, s.length() - unit.length()).trim();
                break;
            }
        }
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private float num(String v, float def) {
        return numRaw(deref(v), def);
    }

    private int dim(String v) {
        if (v == null) {
            return ViewGroup.LayoutParams.WRAP_CONTENT;
        }
        String s = v.trim().toLowerCase(Locale.US);
        if ("match_parent".equals(s) || "fill_parent".equals(s)) {
            return ViewGroup.LayoutParams.MATCH_PARENT;
        }
        return ViewGroup.LayoutParams.WRAP_CONTENT;
    }

    private String str(String v) {
        String s = v.trim();
        if (s.startsWith("@string/")) {
            String name = s.substring(8);
            String val = strings.get(name);
            return val != null ? val : name;
        }
        if (s.startsWith("@android:string/")) {
            return s.substring(15);
        }
        return s;
    }

    private static int colorLiteral(String v) {
        try {
            String s = v == null ? "" : v.trim();
            if (!s.startsWith("#")) {
                return Color.TRANSPARENT;
            }
            String hex = s.substring(1);
            if (hex.length() == 3) {
                hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1)
                        + hex.charAt(2) + hex.charAt(2);
            }
            if (hex.length() == 6) {
                hex = "FF" + hex;
            }
            return (int) Long.parseLong(hex, 16);
        } catch (Exception e) {
            return Color.TRANSPARENT;
        }
    }

    private int color(String v) {
        String s = v.trim();
        if (s.startsWith("@color/")) {
            Integer c = colors.get(s.substring(7));
            return c == null ? Color.TRANSPARENT : c;
        }
        if (s.startsWith("#")) {
            try {
                String hex = s.substring(1);
                if (hex.length() == 3) {
                    hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1)
                            + hex.charAt(2) + hex.charAt(2);
                }
                if (hex.length() == 6) {
                    hex = "FF" + hex;
                }
                return (int) Long.parseLong(hex, 16);
            } catch (NumberFormatException e) {
                return Color.TRANSPARENT;
            }
        }
        if (s.startsWith("@android:color/")) {
            String name = s.substring(15);
            if ("white".equals(name)) {
                return Color.WHITE;
            }
            if ("black".equals(name)) {
                return Color.BLACK;
            }
            return Color.TRANSPARENT;
        }
        switch (s.toLowerCase(Locale.US)) {
            case "white":
                return Color.WHITE;
            case "black":
                return Color.BLACK;
            case "red":
                return Color.RED;
            case "green":
                return Color.GREEN;
            case "blue":
                return Color.BLUE;
            case "gray":
            case "grey":
                return Color.GRAY;
            case "lightgray":
                return Color.LTGRAY;
            case "darkgray":
                return Color.DKGRAY;
            case "yellow":
                return Color.YELLOW;
            case "cyan":
                return Color.CYAN;
            case "magenta":
                return Color.MAGENTA;
            case "transparent":
                return Color.TRANSPARENT;
            default:
                return Color.TRANSPARENT;
        }
    }

    private static int gravity(String v) {
        int g = 0;
        for (String part : v.split("\\|")) {
            switch (part.trim()) {
                case "center":
                    g |= Gravity.CENTER;
                    break;
                case "center_vertical":
                    g |= Gravity.CENTER_VERTICAL;
                    break;
                case "center_horizontal":
                    g |= Gravity.CENTER_HORIZONTAL;
                    break;
                case "top":
                    g |= Gravity.TOP;
                    break;
                case "bottom":
                    g |= Gravity.BOTTOM;
                    break;
                case "left":
                    g |= Gravity.LEFT;
                    break;
                case "right":
                    g |= Gravity.RIGHT;
                    break;
                case "start":
                    g |= Gravity.START;
                    break;
                case "end":
                    g |= Gravity.END;
                    break;
                case "fill":
                    g |= Gravity.FILL;
                    break;
                case "fill_vertical":
                    g |= Gravity.FILL_VERTICAL;
                    break;
                case "fill_horizontal":
                    g |= Gravity.FILL_HORIZONTAL;
                    break;
                default:
                    break;
            }
        }
        return g == 0 ? Gravity.NO_GRAVITY : g;
    }

    private static int visibility(String v) {
        String s = v.trim().toLowerCase(Locale.US);
        if ("gone".equals(s)) {
            return View.GONE;
        }
        if ("invisible".equals(s)) {
            return View.INVISIBLE;
        }
        return View.VISIBLE;
    }

    private static int inputType(String v) {
        String s = v.trim().toLowerCase(Locale.US);
        int t = 0;
        if (s.contains("number")) {
            t |= InputType.TYPE_CLASS_NUMBER;
            if (s.contains("decimal")) {
                t |= InputType.TYPE_NUMBER_FLAG_DECIMAL;
            }
        } else if (s.contains("phone")) {
            t |= InputType.TYPE_CLASS_PHONE;
        } else if (s.contains("password")) {
            t |= InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        } else if (s.contains("email")) {
            t |= InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
        } else {
            t |= InputType.TYPE_CLASS_TEXT;
        }
        if (s.contains("multiline")) {
            t |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        }
        return t;
    }

    private static ImageView.ScaleType scaleType(String v) {
        switch (v.trim()) {
            case "centerCrop":
                return ImageView.ScaleType.CENTER_CROP;
            case "centerInside":
                return ImageView.ScaleType.CENTER_INSIDE;
            case "fitXY":
                return ImageView.ScaleType.FIT_XY;
            case "fitStart":
                return ImageView.ScaleType.FIT_START;
            case "fitEnd":
                return ImageView.ScaleType.FIT_END;
            case "matrix":
                return ImageView.ScaleType.MATRIX;
            default:
                return ImageView.ScaleType.FIT_CENTER;
        }
    }
}
