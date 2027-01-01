package javax.lang.model;

/**
 * Minimal Android compatible SourceVersion for ECJ 3.33.
 *
 * <p>The JDK 17 version of this enum calls {@code Runtime.version()} while initialising, which does
 * not exist on Android before API 35 (the phone fails with NoSuchMethodError while ECJ's
 * {@code FileSystem} loads).  This replacement provides the constants and static helpers ECJ can
 * call and references only APIs that are part of android.jar.  It is compiled against android.jar
 * by tools/harness/make_javax_shim.ps1 so a JDK-only API cannot creep back in unnoticed.
 */
public enum SourceVersion {
    RELEASE_0, RELEASE_1, RELEASE_2, RELEASE_3, RELEASE_4, RELEASE_5, RELEASE_6,
    RELEASE_7, RELEASE_8, RELEASE_9, RELEASE_10, RELEASE_11, RELEASE_12,
    RELEASE_13, RELEASE_14, RELEASE_15, RELEASE_16, RELEASE_17;

    private static final String[] KEYWORDS = {
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
        "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
        "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
        "interface", "long", "native", "new", "package", "private", "protected", "public",
        "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
        "throw", "throws", "transient", "try", "void", "volatile", "while", "true", "false",
        "null", "_"
    };

    public static boolean isIdentifier(CharSequence name) {
        String s = String.valueOf(name);
        if (s.length() == 0) {
            return false;
        }
        if (!Character.isJavaIdentifierStart(s.charAt(0))) {
            return false;
        }
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isJavaIdentifierPart(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static boolean isName(CharSequence name) {
        return isIdentifier(name) || isKeyword(name);
    }

    public static boolean isKeyword(CharSequence s) {
        String t = String.valueOf(s);
        for (int i = 0; i < KEYWORDS.length; i++) {
            if (KEYWORDS[i].equals(t)) {
                return true;
            }
        }
        return false;
    }

    public static SourceVersion latest() {
        return RELEASE_17;
    }

    public static SourceVersion latestSupported() {
        return RELEASE_17;
    }
}
