package io.github.pangy94.hypervolume;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Persists the last uncaught exception so a UI that fails to start still leaves a trace. */
public final class CrashLog {

    private static final String TAG = "HyperVolume";
    private static final String FILE = "crash.log";
    private static final int MAX_BYTES = 32 * 1024;

    private static volatile boolean installed;

    private CrashLog() {
    }

    public static synchronized void install(Context context) {
        if (installed) {
            return;
        }
        installed = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            record(app, error);
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }

    public static void record(Context context, Throwable error) {
        try {
            StringWriter buffer = new StringWriter();
            PrintWriter writer = new PrintWriter(buffer);
            writer.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    .format(new Date()));
            error.printStackTrace(writer);
            writer.println();
            writer.flush();

            File file = new File(context.getFilesDir(), FILE);
            String previous = last(context);
            String content = buffer.toString();
            if (previous != null && !previous.isEmpty()) {
                content = content + "\n--- previous ---\n" + previous;
            }
            byte[] bytes = content.getBytes("UTF-8");
            if (bytes.length > MAX_BYTES) {
                byte[] trimmed = new byte[MAX_BYTES];
                System.arraycopy(bytes, 0, trimmed, 0, MAX_BYTES);
                bytes = trimmed;
            }
            try (FileOutputStream out = new FileOutputStream(file, false)) {
                out.write(bytes);
            }
        } catch (Throwable t) {
            Log.e(TAG, "cannot persist crash log", t);
        }
    }

    /** Last persisted crash (may be empty). */
    public static String last(Context context) {
        try {
            File file = new File(context.getFilesDir(), FILE);
            if (!file.exists() || file.length() == 0) {
                return "";
            }
            byte[] data = new byte[(int) Math.min(file.length(), MAX_BYTES)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
                int read = in.read(data);
                if (read <= 0) {
                    return "";
                }
                return new String(data, 0, read, "UTF-8");
            }
        } catch (Throwable t) {
            return "";
        }
    }
}
