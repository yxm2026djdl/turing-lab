package com.pocketforge.engine;

import java.util.List;

/** Builds the binary {@code AndroidManifest.xml} for a generated APK. */
public final class Manifests {

    private Manifests() {
    }

    public static byte[] binaryManifest(ProjectConfig c) {
        return binaryManifest(c, 0, null);
    }

    /**
     * @param iconId           real resource id of the launcher icon (0 = none)
     * @param otherActivities  fully qualified names of additional activities to register
     */
    public static byte[] binaryManifest(ProjectConfig c, int iconId, List<String> otherActivities) {
        Axml.El manifest = new Axml.El("manifest")
                .plain("package", c.packageName)
                .num("versionCode", Axml.ATTR_VERSION_CODE, c.versionCode)
                .str("versionName", Axml.ATTR_VERSION_NAME, c.versionName);

        manifest.add(new Axml.El("uses-sdk")
                .num("minSdkVersion", Axml.ATTR_MIN_SDK_VERSION, c.minSdk)
                .num("targetSdkVersion", Axml.ATTR_TARGET_SDK_VERSION, c.targetSdk));

        for (String p : c.permissionList()) {
            manifest.add(new Axml.El("uses-permission").str("name", Axml.ATTR_NAME, p));
        }

        Axml.El app = new Axml.El("application")
                .str("label", Axml.ATTR_LABEL, c.appName)
                .bool("allowBackup", Axml.ATTR_ALLOW_BACKUP, true)
                .bool("supportsRtl", Axml.ATTR_SUPPORTS_RTL, true)
                .bool("debuggable", Axml.ATTR_DEBUGGABLE, c.debuggable)
                .bool("hardwareAccelerated", Axml.ATTR_HARDWARE_ACCELERATED, true)
                .ref("theme", Axml.ATTR_THEME, c.themeStyleId());
        if (iconId != 0) {
            app.ref("icon", Axml.ATTR_ICON, iconId);
        }

        Axml.El activity = new Axml.El("activity")
                .str("name", Axml.ATTR_NAME, c.launcherActivity())
                .bool("exported", Axml.ATTR_EXPORTED, true)
                .bool("enabled", Axml.ATTR_ENABLED, true)
                .str("label", Axml.ATTR_LABEL, c.appName);
        activity.add(new Axml.El("intent-filter")
                .add(new Axml.El("action").str("name", Axml.ATTR_NAME, "android.intent.action.MAIN"))
                .add(new Axml.El("category").str("name", Axml.ATTR_NAME, "android.intent.category.LAUNCHER")));
        app.add(activity);

        if (otherActivities != null) {
            String launcher = c.launcherActivity();
            for (String name : otherActivities) {
                if (name == null || name.equals(launcher)) {
                    continue;
                }
                app.add(new Axml.El("activity")
                        .str("name", Axml.ATTR_NAME, name)
                        .bool("exported", Axml.ATTR_EXPORTED, false)
                        .str("label", Axml.ATTR_LABEL, c.appName));
            }
        }

        manifest.add(app);
        return Axml.build(manifest);
    }
}
