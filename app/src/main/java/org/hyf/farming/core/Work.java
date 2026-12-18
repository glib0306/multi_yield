package org.hyf.farming.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.hyf.farming.ui.Ui;

/**
 * NFR-03: runs long operations (imports, backups, image analysis) off the main thread with a progress dialog,
 * so navigation never blocks. Cancellation is offered only where the task says it is safe.
 */
public final class Work {
    private Work() {}

    public interface Task<T> { T run(Progress p) throws Exception; }
    public interface Done<T> { void done(T result); }
    public interface Failed { void failed(Exception e); }

    /** Lets a task report progress and see whether the user cancelled. */
    public static final class Progress {
        private volatile boolean cancelled;
        private final Handler ui = new Handler(Looper.getMainLooper());
        private TextView label;
        private ProgressBar bar;

        public boolean cancelled() { return cancelled; }

        /** Throws if the user cancelled; call between safe steps. */
        public void check() throws Cancelled {
            if (cancelled) throw new Cancelled();
        }

        public void message(String m) {
            ui.post(() -> { if (label != null) label.setText(m); });
        }

        /** Determinate progress in percent; a negative value means indeterminate. */
        public void percent(int pct) {
            ui.post(() -> {
                if (bar == null) return;
                bar.setIndeterminate(pct < 0);
                if (pct >= 0) bar.setProgress(Math.min(100, pct));
            });
        }
    }

    public static final class Cancelled extends Exception {
        public Cancelled() { super("Cancelled by the user. Nothing was changed."); }
    }

    public static <T> void run(Activity a, String title, boolean cancellable, Task<T> task, Done<T> done, Failed failed) {
        Progress p = new Progress();
        LinearLayout box = Ui.form(a);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        bar.setMax(100);
        TextView label = Ui.muted(a, "Working…");
        box.addView(label);
        box.addView(bar);
        p.label = label;
        p.bar = bar;
        AlertDialog.Builder b = Ui.dialog(a, title).setView(box).setCancelable(false);
        if (cancellable) b.setNegativeButton("Cancel", (d, w) -> p.cancelled = true);
        AlertDialog dlg = b.show();
        Handler ui = new Handler(Looper.getMainLooper());
        Thread t = new Thread(() -> {
            T result = null;
            Exception err = null;
            try {
                result = task.run(p);
            } catch (Exception e) {
                err = e;
            } catch (OutOfMemoryError oom) { // very large file: report instead of crashing the app
                err = new Exception("Not enough memory to process this file. Use a smaller file or free up memory and try again.");
            }
            final T r = result;
            final Exception e = err;
            ui.post(() -> {
                try {
                    dlg.dismiss();
                } catch (Exception ignored) {
                }
                if (a.isFinishing() || a.isDestroyed()) return;
                if (e != null) {
                    if (failed != null) failed.failed(e);
                    else Ui.info(a, title, String.valueOf(e.getMessage()));
                } else if (done != null) done.done(r);
            });
        }, "hyf-work");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }
}
