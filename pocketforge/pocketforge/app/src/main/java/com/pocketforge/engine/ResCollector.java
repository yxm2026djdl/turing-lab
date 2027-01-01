package com.pocketforge.engine;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Collects everything under {@code res/} into a {@link ResTable}: images ({@code res/drawable*},
 * {@code res/mipmap*}, {@code res/raw*}) and simple values ({@code res/values/*.xml}).
 */
public final class ResCollector {

    /** resource folders whose content would have to be compiled by aapt2 - not supported. */
    private static final java.util.Set<String> SKIP_TYPES = new java.util.HashSet<String>(
            java.util.Arrays.asList("layout", "xml", "menu", "anim", "animator", "navigation",
                    "transition", "color", "font", "interpolator", "drawable-xml"));

    /** a file that must be copied into the APK as-is. */
    public static final class ResFile {
        public final String zipPath;
        public final File file;

        ResFile(String zipPath, File file) {
            this.zipPath = zipPath;
            this.file = file;
        }
    }

    public final ResTable table;
    public final List<ResFile> files = new ArrayList<ResFile>();
    public final List<String> warnings = new ArrayList<String>();    /** string name -> value, used to inline {@code @string/x} into generated code */
    public final Map<String, String> strings = new LinkedHashMap<String, String>();
    /** dimen name -> raw value like "16dp" */
    public final Map<String, String> dimens = new LinkedHashMap<String, String>();
    /** color name -> argb */
    public final Map<String, Integer> colors = new LinkedHashMap<String, Integer>();

    private ResCollector(String packageName) {
        this.table = new ResTable(packageName);
    }

    public static ResCollector scan(File projectDir, ProjectConfig cfg, Log log) {
        ResCollector c = new ResCollector(cfg.packageName);
        File resDir = new File(projectDir, "res");
        if (resDir.isDirectory()) {
            File[] dirs = resDir.listFiles();
            if (dirs != null) {
                java.util.Arrays.sort(dirs);
                for (File dir : dirs) {
                    if (!dir.isDirectory()) {
                        continue;
                    }
                    String type = dir.getName();
                    int dash = type.indexOf('-');
                    if (dash > 0) {
                        type = type.substring(0, dash);
                    }
                    if ("values".equals(type)) {
                        c.scanValues(dir);
                    } else if (!SKIP_TYPES.contains(type)) {
                        c.scanFiles(dir, type);
                    }
                }
            }
        }
        byte[] arsc = c.table.build(); // assigns resource ids
        if (arsc.length > 0 && log != null && !c.table.isEmpty()) {
            log.log("资源: " + c.table.ids().size() + " 项, arsc " + Io.humanSize(arsc.length)
                    + (c.files.isEmpty() ? "" : ", 文件 " + c.files.size() + " 个"));
        }
        for (String w : c.warnings) {
            if (log != null) {
                log.log("提示: " + w);
            }
        }
        return c;
    }

    private void scanFiles(File dir, String type) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        java.util.Arrays.sort(kids);
        for (File f : kids) {
            if (!f.isFile()) {
                continue;
            }
            String fileName = f.getName();
            int dot = fileName.lastIndexOf('.');
            String name = dot > 0 ? fileName.substring(0, dot) : fileName;
            String zipPath = "res/" + dir.getName() + "/" + fileName;
            files.add(new ResFile(zipPath, f));
            table.addFile(type, name, zipPath);
        }
    }

    private void scanValues(File dir) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        java.util.Arrays.sort(kids);
        for (File f : kids) {
            if (!f.isFile() || !f.getName().endsWith(".xml")) {
                continue;
            }
            try {
                Document doc = parse(f);
                NodeList all = doc.getDocumentElement().getChildNodes();
                for (int i = 0; i < all.getLength(); i++) {
                    Node n = all.item(i);
                    if (n.getNodeType() != Node.ELEMENT_NODE) {
                        continue;
                    }
                    Element e = (Element) n;
                    String tag = e.getTagName();
                    String name = e.getAttribute("name");
                    if (name == null || name.length() == 0) {
                        continue;
                    }
                    String value = e.getTextContent();
                    if ("string".equals(tag)) {
                        strings.put(name, value);
                        table.addString("string", name, value);
                    } else if ("color".equals(tag)) {
                        int color = parseColor(value);
                        colors.put(name, color);
                        table.addColor("color", name, color);
                    } else if ("dimen".equals(tag)) {
                        dimens.put(name, value.trim());
                        float v = num(value, 0f);
                        int unit = value.trim().toLowerCase(Locale.US).endsWith("sp")
                                ? ResTable.UNIT_SP : ResTable.UNIT_DIP;
                        table.addDimen("dimen", name, v, unit);
                    } else if ("integer".equals(tag)) {
                        try {
                            table.addInt("integer", name, Integer.parseInt(value.trim()));
                        } catch (NumberFormatException ignored) {
                        }
                    } else if ("bool".equals(tag)) {
                        table.addBool("bool", name, "true".equalsIgnoreCase(value.trim()));
                    }
                }
            } catch (Exception e) {
                warnings.add("无法解析 " + f.getName() + ": " + e.getMessage());
            }
        }
    }

    private static Document parse(File f) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        DocumentBuilder db = dbf.newDocumentBuilder();
        return db.parse(f);
    }

    /* ------------------------------- lookups ------------------------------- */

    /** @return resource id or 0 */
    public int id(String type, String name) {
        return table.idOf(type, name);
    }

    /** best icon resource id (mipmap/ic_launcher, drawable/ic_launcher, ...), 0 if none. */
    public int iconId() {
        String[] names = {"ic_launcher", "app_icon", "ic_app", "logo"};
        String[] types = {"mipmap", "drawable"};
        for (String name : names) {
            for (String type : types) {
                int id = table.idOf(type, name);
                if (id != 0) {
                    return id;
                }
            }
        }
        // any mipmap / drawable at all? use the first one
        for (Map.Entry<String, Integer> e : table.ids().entrySet()) {
            if (e.getKey().startsWith("mipmap/")) {
                return e.getValue();
            }
        }
        return 0;
    }

    public String string(String name) {
        return strings.get(name);
    }

    static int parseColor(String v) {
        String s = v == null ? "" : v.trim();
        if (s.startsWith("#")) {
            String hex = s.substring(1);
            if (hex.length() == 3) {
                hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1)
                        + hex.charAt(2) + hex.charAt(2);
            }
            if (hex.length() == 6) {
                hex = "FF" + hex;
            }
            try {
                return (int) Long.parseLong(hex, 16);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    static float num(String v, float def) {
        if (v == null) {
            return def;
        }
        String s = v.trim().toLowerCase(Locale.US);
        for (String unit : new String[]{"dp", "dip", "sp", "px", "pt", "in", "mm"}) {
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
}
