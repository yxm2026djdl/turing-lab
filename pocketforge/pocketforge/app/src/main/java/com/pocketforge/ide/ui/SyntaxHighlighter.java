package com.pocketforge.ide.ui;

import android.text.Editable;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Lightweight span-based syntax highlighting for Java and XML. */
public final class SyntaxHighlighter {

    public enum Lang {JAVA, XML, TEXT}

    private static final int COMMENT = 0xFF6B7A8D;
    private static final int STRING = 0xFF9CD07A;
    private static final int KEYWORD = 0xFF4DA3FF;
    private static final int NUMBER = 0xFFF2A65A;
    private static final int ANNOTATION = 0xFFE3B341;
    private static final int TAG = 0xFF63B3ED;
    private static final int ATTR = 0xFFB4C7DA;
    private static final int CURSOR_LINE = 0x14131B26;

    private static final Set<String> KEYWORDS = new HashSet<String>(Arrays.asList(
            "abstract", "assert", "break", "case", "catch", "class", "const", "continue",
            "default", "do", "else", "enum", "extends", "final", "finally", "for", "goto",
            "if", "implements", "import", "instanceof", "interface", "native", "new",
            "package", "private", "protected", "public", "return", "static", "strictfp",
            "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try",
            "volatile", "while", "true", "false", "null", "void", "boolean", "byte", "char",
            "short", "int", "long", "float", "double"));

    private static final int MAX = 400000;

    public static void highlight(Editable e, Lang lang) {
        if (e == null || lang == Lang.TEXT || e.length() > MAX) {
            return;
        }
        clear(e);
        if (lang == Lang.JAVA) {
            java(e);
        } else {
            xml(e);
        }
    }

    private static void clear(Editable e) {
        ForegroundColorSpan[] fs = e.getSpans(0, e.length(), ForegroundColorSpan.class);
        for (ForegroundColorSpan s : fs) {
            e.removeSpan(s);
        }
        StyleSpan[] ss = e.getSpans(0, e.length(), StyleSpan.class);
        for (StyleSpan s : ss) {
            e.removeSpan(s);
        }
        BackgroundColorSpan[] bs = e.getSpans(0, e.length(), BackgroundColorSpan.class);
        for (BackgroundColorSpan s : bs) {
            e.removeSpan(s);
        }
    }

    private static void span(Editable e, int start, int end, int color, int style) {
        if (start >= end || start < 0 || end > e.length()) {
            return;
        }
        e.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (style != 0) {
            e.setSpan(new StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private static void java(Editable e) {
        String s = e.toString();
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                int end = s.indexOf('\n', i);
                if (end < 0) {
                    end = n;
                }
                span(e, i, end, COMMENT, android.graphics.Typeface.ITALIC);
                i = end;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int end = s.indexOf("*/", i + 2);
                end = end < 0 ? n : end + 2;
                span(e, i, end, COMMENT, android.graphics.Typeface.ITALIC);
                i = end;
            } else if (c == '"' || c == '\'') {
                int j = i + 1;
                while (j < n) {
                    char d = s.charAt(j);
                    if (d == '\\') {
                        j += 2;
                        continue;
                    }
                    if (d == c || d == '\n') {
                        j++;
                        break;
                    }
                    j++;
                }
                span(e, i, Math.min(j, n), STRING, 0);
                i = j;
            } else if (c == '@' && i + 1 < n && Character.isJavaIdentifierStart(s.charAt(i + 1))) {
                int j = i + 1;
                while (j < n && Character.isJavaIdentifierPart(s.charAt(j))) {
                    j++;
                }
                span(e, i, j, ANNOTATION, 0);
                i = j;
            } else if (Character.isDigit(c) && (i == 0 || !Character.isJavaIdentifierPart(s.charAt(i - 1)))) {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.')) {
                    j++;
                }
                span(e, i, j, NUMBER, 0);
                i = j;
            } else if (Character.isJavaIdentifierStart(c)) {
                int j = i;
                while (j < n && Character.isJavaIdentifierPart(s.charAt(j))) {
                    j++;
                }
                String word = s.substring(i, j);
                if (KEYWORDS.contains(word)) {
                    span(e, i, j, KEYWORD, android.graphics.Typeface.BOLD);
                }
                i = j;
            } else {
                i++;
            }
        }
    }

    private static void xml(Editable e) {
        String s = e.toString();
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '<' && i + 3 < n && s.startsWith("<!--", i)) {
                int end = s.indexOf("-->", i);
                end = end < 0 ? n : end + 3;
                span(e, i, end, COMMENT, android.graphics.Typeface.ITALIC);
                i = end;
            } else if (c == '<') {
                int end = s.indexOf('>', i);
                end = end < 0 ? n : end + 1;
                int j = i + 1;
                if (j < end && s.charAt(j) == '/') {
                    j++;
                }
                int nameStart = j;
                while (j < end && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == ':')) {
                    j++;
                }
                span(e, nameStart, Math.min(j, end), TAG, android.graphics.Typeface.BOLD);
                // attributes inside the tag
                while (j < end - 1) {
                    if (Character.isLetter(s.charAt(j))) {
                        int aStart = j;
                        while (j < end && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == ':'
                                || s.charAt(j) == '_')) {
                            j++;
                        }
                        span(e, aStart, j, ATTR, 0);
                    } else if (s.charAt(j) == '"') {
                        int q = s.indexOf('"', j + 1);
                        q = q < 0 || q >= end ? end - 1 : q;
                        span(e, j, q + 1, STRING, 0);
                        j = q + 1;
                    } else {
                        j++;
                    }
                }
                i = end;
            } else {
                i++;
            }
        }
    }

    private SyntaxHighlighter() {
    }
}
