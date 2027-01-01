package com.pocketforge.ide.app;

import android.app.Activity;
import android.app.ProgressDialog;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Dep;
import com.pocketforge.engine.Io;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Drives one user visible build:
 *
 * <pre>
 * preflight check ── missing/damaged toolchain asset ──▶ [取消构建] [自动安装] ──▶ verify ──▶ build
 * build ── compile error naming a known library ──▶ [取消构建] [自动安装] ──▶ download + verify ──▶ build again
 * </pre>
 *
 * Anything that is not an auto-installable dependency is reported the normal way.
 */
public final class BuildFlow {

    public interface Listener {
        void onLog(String line);

        /** apk == null &amp;&amp; error == null means the build was cancelled by the user. */
        void onDone(File apk, String summary, Throwable error);

        default void onCancelled(String reason) {
            onDone(null, reason, null);
        }
    }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_INSTALL_ROUNDS = 6;

    public static void start(final Activity act, final ProjectStore.Project project,
                             final Listener listener) {
        start(act, project, listener, LibInstaller.HTTP, 0);
    }

    private static void start(final Activity act, final ProjectStore.Project project,
                              final Listener listener, final LibInstaller.Fetcher fetcher,
                              final int round) {
        listener.onLog("── 构建前检查 ──");
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                final List<Preflight.Issue> issues = Preflight.check(act);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (issues.isEmpty()) {
                            build(act, project, listener, fetcher, round);
                            return;
                        }
                        StringBuilder sb = new StringBuilder();
                        final List<Preflight.Issue> fixable = new ArrayList<Preflight.Issue>();
                        final List<Preflight.Issue> blocking = new ArrayList<Preflight.Issue>();
                        for (Preflight.Issue i : issues) {
                            sb.append("· ").append(i.line()).append("\n");
                            if (i.fixable) {
                                fixable.add(i);
                            } else {
                                blocking.add(i);
                            }
                        }
                        if (!blocking.isEmpty()) {
                            StringBuilder detail = new StringBuilder();
                            for (Preflight.Issue i : blocking) {
                                detail.append("· ").append(i.title).append("：").append(i.detail).append("\n");
                            }
                            new MaterialAlertDialogBuilder(act)
                                    .setTitle("无法开始构建")
                                    .setMessage(sb + "\n" + detail)
                                    .setPositiveButton("好", new android.content.DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(android.content.DialogInterface d, int w) {
                                            listener.onDone(null, "内置组件缺失",
                                                    new AppBuilder.BuildException("内置组件缺失"));
                                        }
                                    })
                                    .setCancelable(false)
                                    .show();
                            return;
                        }
                        new MaterialAlertDialogBuilder(act)
                                .setTitle("检测到缺少或损坏的组件")
                                .setMessage("构建需要下面这些组件，现在没有或已损坏：\n\n" + sb
                                        + "\n点「自动安装」会从应用内置资源重新解压并校验；校验通过后自动继续构建。")
                                .setPositiveButton("自动安装", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        installPreflight(act, project, listener, fetcher, round, fixable);
                                    }
                                })
                                .setNegativeButton("取消构建", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int w) {
                                        listener.onLog("已取消构建");
                                        listener.onCancelled("缺少组件，已取消构建");
                                    }
                                })
                                .setCancelable(false)
                                .show();
                    }
                });
            }
        });
    }

    private static void installPreflight(final Activity act, final ProjectStore.Project project,
                                         final Listener listener, final LibInstaller.Fetcher fetcher,
                                         final int round, final List<Preflight.Issue> issues) {
        final ProgressDialog pd = ProgressDialog.show(act, "正在自动安装缺少的组件", "正在解压并校验…",
                true, false);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                for (final Preflight.Issue i : issues) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            listener.onLog("安装 " + i.title + " …");
                        }
                    });
                    Preflight.fix(act, i, new com.pocketforge.engine.Log() {
                        @Override
                        public void log(final String line) {
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    listener.onLog(line);
                                }
                            });
                        }
                    });
                }
                final List<Preflight.Issue> left = Preflight.check(act);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        pd.dismiss();
                        boolean ok = left.isEmpty();
                        if (ok) {
                            listener.onLog("✔ 组件已安装并通过校验，继续构建");
                            build(act, project, listener, fetcher, round);
                        } else {
                            StringBuilder sb = new StringBuilder();
                            for (Preflight.Issue i : left) {
                                sb.append("· ").append(i.line()).append("\n");
                            }
                            retryDialog(act, "自动安装后校验未通过", sb.toString(), new Runnable() {
                                @Override
                                public void run() {
                                    installPreflight(act, project, listener, fetcher, round, issues);
                                }
                            }, new Runnable() {
                                @Override
                                public void run() {
                                    listener.onCancelled("安装组件失败，已取消构建");
                                }
                            });
                        }
                    }
                });
            }
        });
    }

    private static void build(final Activity act, final ProjectStore.Project project,
                              final Listener listener, final LibInstaller.Fetcher fetcher,
                              final int round) {
        listener.onLog("── 构建 ──");
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    File apk = BuildRunner.buildNow(act, project, new com.pocketforge.engine.Log() {
                        @Override
                        public void log(final String line) {
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    listener.onLog(line);
                                }
                            });
                        }
                    });
                    final String summary = apk.getName() + "  " + Io.humanSize(apk.length());
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            listener.onDone(apk, summary, null);
                        }
                    });
                } catch (final Throwable t) {
                    final List<Dep> deps;
                    if (t instanceof AppBuilder.BuildException
                            && ((AppBuilder.BuildException) t).missing != null) {
                        deps = ((AppBuilder.BuildException) t).missing;
                    } else {
                        deps = Dep.detect(t);
                    }
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            String msg = t.getMessage() == null ? t.toString() : t.getMessage();
                            listener.onLog("✘ " + msg);
                            if (deps == null || deps.isEmpty()) {
                                listener.onDone(null, msg, t);
                                return;
                            }
                            onMissingDeps(act, project, listener, fetcher, round, deps, msg, t);
                        }
                    });
                }
            }
        });
    }

    private static void onMissingDeps(final Activity act, final ProjectStore.Project project,
                                      final Listener listener, final LibInstaller.Fetcher fetcher,
                                      final int round, final List<Dep> deps, final String msg,
                                      final Throwable error) {
        final List<Dep> installable = new ArrayList<Dep>();
        final List<Dep> internal = new ArrayList<Dep>();
        StringBuilder sb = new StringBuilder();
        for (Dep d : deps) {
            if (d.toolchain) {
                if (!internal.contains(d)) {
                    internal.add(d);
                }
            } else if (!installable.contains(d)) {
                installable.add(d);
                sb.append("· ").append(d.title).append("  ").append(d.spec()).append("\n");
            }
        }
        if (installable.isEmpty()) {
            StringBuilder m = new StringBuilder("构建需要内置组件，但应用内没有：\n\n");
            for (Dep d : internal) {
                m.append("· ").append(d.title).append("（").append(d.hint == null ? "" : d.hint)
                        .append("）\n");
            }
            new MaterialAlertDialogBuilder(act)
                    .setTitle("缺少内置组件")
                    .setMessage(m.toString())
                    .setPositiveButton("好", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            listener.onDone(null, msg, error);
                        }
                    })
                    .setCancelable(false)
                    .show();
            return;
        }
        StringBuilder m = new StringBuilder();
        m.append("工程用到了下面的库，但 libs/ 里还没有：\n\n").append(sb);
        if (!internal.isEmpty()) {
            m.append("\n另外还缺少内置组件：");
            for (Dep d : internal) {
                m.append(d.title).append("；");
            }
            m.append("\n");
        }
        m.append("\n点「自动安装」会下载/解压到工程的 libs/ 目录，并校验（jar 完整、需要的类都在）；")
                .append("校验通过后自动继续构建。离线时请先连网再点自动安装。");
        new MaterialAlertDialogBuilder(act)
                .setTitle("构建缺少库")
                .setMessage(m.toString())
                .setPositiveButton("自动安装", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        installLibs(act, project, listener, fetcher, round, installable);
                    }
                })
                .setNegativeButton("取消构建", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        listener.onLog("已取消构建");
                        listener.onCancelled("缺少库，已取消构建");
                    }
                })
                .setCancelable(false)
                .show();
    }

    private static void installLibs(final Activity act, final ProjectStore.Project project,
                                    final Listener listener, final LibInstaller.Fetcher fetcher,
                                    final int round, final List<Dep> deps) {
        if (round >= MAX_INSTALL_ROUNDS) {
            listener.onDone(null, "自动安装次数过多，已停止", new AppBuilder.BuildException("自动安装次数过多"));
            return;
        }
        final ProgressDialog pd = ProgressDialog.show(act, "正在自动安装库", "下载并校验中…", true, false);
        final List<Dep> flat = LibInstaller.withRequires(deps);
        POOL.execute(new Runnable() {
            @Override
            public void run() {
                final StringBuilder errors = new StringBuilder();
                boolean ok = true;
                for (final Dep d : flat) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            listener.onLog("安装 " + d.title + " (" + d.spec() + ") …");
                        }
                    });
                    LibInstaller.Result r = LibInstaller.install(act, project.dir, d, fetcher,
                            new LibInstaller.Log() {
                                @Override
                                public void log(final String line) {
                                    MAIN.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            listener.onLog(line);
                                        }
                                    });
                                }
                            });
                    if (!r.ok) {
                        ok = false;
                        errors.append("· ").append(d.title).append("：").append(r.message).append("\n");
                        break;
                    }
                }
                if (ok) {
                    for (Dep d : flat) {
                        if (!LibInstaller.verify(LibInstaller.libFile(project.dir, d), d)) {
                            ok = false;
                            errors.append("· ").append(d.title).append("：安装后校验失败\n");
                            break;
                        }
                    }
                }
                final boolean success = ok;
                final String errText = errors.toString();
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        pd.dismiss();
                        if (success) {
                            listener.onLog("✔ 库已安装并通过校验，继续构建");
                            build(act, project, listener, fetcher, round + 1);
                        } else {
                            retryDialog(act, "自动安装失败", errText + "\n可以检查网络后重试，或把 jar 手动放进工程 libs/ 目录。",
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            installLibs(act, project, listener, fetcher, round, deps);
                                        }
                                    }, new Runnable() {
                                        @Override
                                        public void run() {
                                            listener.onCancelled("安装库失败，已取消构建");
                                        }
                                    });
                        }
                    }
                });
            }
        });
    }

    private static void retryDialog(Activity act, String title, String message, final Runnable retry,
                                    final Runnable cancel) {
        new MaterialAlertDialogBuilder(act)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("重试", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        retry.run();
                    }
                })
                .setNegativeButton("取消构建", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        cancel.run();
                    }
                })
                .setCancelable(false)
                .show();
    }

    private BuildFlow() {
    }
}
