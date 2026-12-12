package net.kdt.pojavlaunch;

/**
 * Captures the game's stdout/stderr into a log file (implemented in libpojavexec).
 * begin() requires that the log file already exists.
 */
public final class Logger {
    private Logger() {
    }

    /** libpojavexec looks this interface up by name. */
    public interface eventLogListener {
        void onEventLogged(String text);
    }

    public static native void begin(String logFilePath);

    public static native void appendToLog(String text);

    public static native void setLogListener(eventLogListener listener);
}
