package com.pocketforge.ide.app;

import android.content.Context;

import com.pocketforge.engine.Io;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/** Provides the compile-time Android platform jar (bundled in assets, unpacked on first use). */
public final class Toolchain {

    private static final String ASSET = "toolchain/android.jar";
    private static final String STUBS_ASSET = "toolchain/lambda-stubs.jar";
    private static final long MIN_SIZE = 1024 * 1024;

    public static synchronized File androidJar(Context ctx) throws IOException {
        return unpack(ctx, ASSET, "android.jar", MIN_SIZE, "内置的 android.jar 解压失败");
    }

    /**
     * The lambda runtime class (java.lang.invoke.LambdaMetafactory) is not in android.jar, so a
     * small stub jar is appended to the boot classpath while compiling.  Without it any source
     * using a lambda fails with "LambdaMetafactory cannot be resolved".
     */
    public static synchronized File lambdaStubs(Context ctx) throws IOException {
        try {
            return unpack(ctx, STUBS_ASSET, "lambda-stubs.jar", 1024, "内置的 lambda-stubs.jar 解压失败");
        } catch (IOException e) {
            return null;
        }
    }

    private static File unpack(Context ctx, String asset, String name, long minSize, String error)
            throws IOException {
        File dir = new File(ctx.getApplicationContext().getFilesDir(), "toolchain");
        dir.mkdirs();
        File jar = new File(dir, name);
        if (jar.isFile() && jar.length() > minSize) {
            return jar;
        }
        InputStream in = ctx.getApplicationContext().getAssets().open(asset);
        try {
            Io.write(jar, Io.drain(in));
        } finally {
            in.close();
        }
        if (jar.length() <= minSize) {
            throw new IOException(error);
        }
        return jar;
    }

    private Toolchain() {
    }
}
