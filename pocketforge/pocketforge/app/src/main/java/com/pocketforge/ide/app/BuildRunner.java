package com.pocketforge.ide.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.ProjectConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs builds / console runs off the UI thread and reports back on it. */
public final class BuildRunner {

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface BuildCallback {
        void onLog(String line);

        void onDone(File apk, String summary, Throwable error);
    }

    public interface ConsoleCallback {
        void onOutput(String text);

        void onDone(Throwable error);
    }

    public static void build(final Context ctx, final ProjectStore.Project project,
                             final BuildCallback cb) {
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    File apk = buildNow(ctx, project, new Progress(cb));
                    final String summary = apk.getName() + "  " + Io.humanSize(apk.length());
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onDone(apk, summary, null);
                        }
                    });
                } catch (final Throwable t) {
                    final String msg = t.getMessage() == null ? t.toString() : t.getMessage();
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onLog("✘ " + msg);
                            cb.onDone(null, msg, t);
                        }
                    });
                }
            }
        });
    }

    /** Builds and returns the produced APK (blocking - call from a worker thread). */
    public static File buildNow(Context ctx, ProjectStore.Project project, com.pocketforge.engine.Log log)
            throws Exception {
        ProjectStore store = new ProjectStore(ctx);
        ProjectConfig cfg = project.cfg;
        File apk = new File(store.outputDir(),
                ProjectConfig.sanitize(cfg.appName) + "-" + cfg.versionName + ".apk");
        AppBuilder.Request r = new AppBuilder.Request();
        r.projectDir = project.dir;
        r.buildDir = new File(project.dir, "build");
        r.apkFile = apk;
        r.androidJar = Toolchain.androidJar(ctx);
        r.lambdaStubsJar = Toolchain.lambdaStubs(ctx);
        r.keyDir = store.keyDir();
        r.log = log;
        // keep classes/classes.dex around: the console runner and the preview reuse them
        r.keepIntermediate = true;
        AppBuilder.build(r);
        return apk;
    }

    /**
     * Console projects: build, then load the produced dex and run {@code main} in-process
     * so the IDE can show the very same output the installed APK would print.
     */
    public static void runConsole(final Context ctx, final ProjectStore.Project project,
                                  final ConsoleCallback cb) {
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                PrintStream oldOut = System.out;
                PrintStream oldErr = System.err;
                final StringBuilder buffer = new StringBuilder();
                try {
                    final com.pocketforge.engine.Log log = new com.pocketforge.engine.Log() {
                        private void emit(String line) {
                            synchronized (buffer) {
                                buffer.append(line).append('\n');
                            }
                            final String text = snapshot(buffer);
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    cb.onOutput(text);
                                }
                            });
                        }

                        @Override
                        public void log(String line) {
                            emit(line);
                        }
                    };

                    File apk = buildNow(ctx, project, log);
                    log.log("");
                    log.log("── 运行输出 ──");

                    File dex = new File(project.dir, "build/classes.dex");
                    if (!dex.isFile()) {
                        throw new IllegalStateException("没有找到 classes.dex");
                    }
                    File opt = new File(ctx.getCacheDir(), "dexopt");
                    opt.mkdirs();
                    dalvik.system.DexClassLoader loader = new dalvik.system.DexClassLoader(
                            dex.getAbsolutePath(), opt.getAbsolutePath(), null,
                            ctx.getClassLoader());

                    PrintStream capture = new PrintStream(new OutputStreamToBuffer(buffer) {
                        @Override
                        void onWrite(String s) {
                            final String text = snapshot(buffer);
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    cb.onOutput(text);
                                }
                            });
                        }
                    }, true, "UTF-8");
                    System.setOut(capture);
                    System.setErr(capture);

                    String mainClass = project.cfg.mainClass;
                    if (mainClass == null || mainClass.trim().isEmpty()) {
                        mainClass = project.cfg.packageName + ".Main";
                    }
                    Throwable error = null;
                    try {
                        Class<?> c = loader.loadClass(mainClass);
                        c.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
                    } catch (Throwable t) {
                        error = t.getCause() != null ? t.getCause() : t;
                        t.printStackTrace(capture);
                    }
                    capture.flush();
                    final Throwable finalError = error;
                    final String text = snapshot(buffer);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onOutput(text);
                            cb.onDone(finalError);
                        }
                    });
                } catch (final Throwable t) {
                    System.setOut(oldOut);
                    System.setErr(oldErr);
                    final String text = snapshot(buffer);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.onOutput(text);
                            cb.onDone(t);
                        }
                    });
                } finally {
                    System.setOut(oldOut);
                    System.setErr(oldErr);
                }
            }
        });
    }

    private static String snapshot(StringBuilder sb) {
        synchronized (sb) {
            return sb.toString();
        }
    }

    private abstract static class OutputStreamToBuffer extends java.io.OutputStream {
        private final StringBuilder buffer;
        private final StringBuilder pending = new StringBuilder();

        OutputStreamToBuffer(StringBuilder buffer) {
            this.buffer = buffer;
        }

        abstract void onWrite(String s);

        @Override
        public void write(int b) {
            pending.append((char) b);
            synchronized (buffer) {
                buffer.append((char) b);
            }
            if (b == '\n') {
                onWrite(pending.toString());
                pending.setLength(0);
            }
        }

        @Override
        public void write(byte[] b, int off, int len) {
            String s = new String(b, off, len);
            pending.append(s);
            synchronized (buffer) {
                buffer.append(s);
            }
            onWrite(pending.toString());
            pending.setLength(0);
        }
    }

    private static final class Progress implements com.pocketforge.engine.Log {
        private final BuildCallback cb;

        Progress(BuildCallback cb) {
            this.cb = cb;
        }

        @Override
        public void log(final String line) {
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    cb.onLog(line);
                }
            });
        }
    }

    private BuildRunner() {
    }
}
