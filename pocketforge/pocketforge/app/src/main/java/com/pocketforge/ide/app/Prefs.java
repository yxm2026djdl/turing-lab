package com.pocketforge.ide.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Editor/IDE preferences. */
public final class Prefs {

    private final SharedPreferences sp;

    private Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("pf", Context.MODE_PRIVATE);
    }

    public static Prefs get(Context c) {
        return new Prefs(c);
    }

    public int fontSize() {
        return sp.getInt("fontSize", 14);
    }

    public void setFontSize(int size) {
        sp.edit().putInt("fontSize", size).apply();
    }

    public boolean lineNumbers() {
        return sp.getBoolean("lineNumbers", true);
    }

    public void setLineNumbers(boolean v) {
        sp.edit().putBoolean("lineNumbers", v).apply();
    }

    public boolean autoSave() {
        return sp.getBoolean("autoSave", true);
    }

    public void setAutoSave(boolean v) {
        sp.edit().putBoolean("autoSave", v).apply();
    }

    public boolean showLogOnBuild() {
        return sp.getBoolean("showLog", true);
    }

    public String lastProject() {
        return sp.getString("lastProject", "");
    }

    public void setLastProject(String path) {
        sp.edit().putString("lastProject", path).apply();
    }

    public String lastFile(String project) {
        return sp.getString("file:" + project, "");
    }

    public void setLastFile(String project, String rel) {
        sp.edit().putString("file:" + project, rel).apply();
    }
}
