package com.nomad.ioskeyboard;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Keeps the keyboard alive after an unexpected error and records it so it can be reported. */
final class CrashLog {
    private static boolean installed;

    static File file(Context c) { return new File(c.getFilesDir(), "crash.txt"); }

    static synchronized void log(Context c, Throwable t) {
        try {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            String entry = "=== " + new SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(new Date())
                    + " · v" + BuildInfo.VERSION + "\n" + sw + "\n";
            File f = file(c);
            String old = f.exists() ? new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : "";
            String all = entry + old;
            if (all.length() > 30000) all = all.substring(0, 30000);
            try (FileWriter w = new FileWriter(f, false)) { w.write(all); }
        } catch (Throwable ignored) { }
    }

    static String read(Context c) {
        try {
            File f = file(c);
            return f.exists() ? new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8) : "";
        } catch (Throwable e) { return ""; }
    }

    /** Logs uncaught errors and keeps the main thread running instead of killing the keyboard. */
    static synchronized void install(Context ctx, Runnable onError) {
        if (installed) return;
        installed = true;
        final Context c = ctx.getApplicationContext();
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            log(c, e);
            if (th == Looper.getMainLooper().getThread() && prev != null) prev.uncaughtException(th, e);
        });
        new Handler(Looper.getMainLooper()).post(() -> {
            while (true) {
                try {
                    Looper.loop();
                    return;
                } catch (Throwable e) {
                    log(c, e);
                    try { if (onError != null) onError.run(); } catch (Throwable ignored) { }
                }
            }
        });
    }
}
