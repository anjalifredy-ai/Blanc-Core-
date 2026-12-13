package net.kdt.pojavlaunch;

import android.content.Context;
import android.util.Log;

import java.io.FileWriter;

/**
 * libpojavexec calls showExitMessage (by name and signature) when the game process ends or the
 * JVM aborts. Here it only records why, in logcat and in the game log file.
 */
public final class ExitActivity {
    private ExitActivity() {
    }

    public static volatile String logPath;

    public static void showExitMessage(Context context, int code, boolean isSignal) {
        String msg = "Game process ended: " + (isSignal ? "signal " : "exit code ") + code + "\n";
        Log.e("BlancExit", msg);
        String path = logPath;
        if (path != null) {
            try (FileWriter w = new FileWriter(path, true)) {
                w.write(msg);
            } catch (Exception ignored) {
            }
        }
    }
}
