package top.niunaijun.blackbox.utils;

import java.io.File;

/** External diagnostic uploads are disabled in TwinNest. */
public final class LogSender {
    private LogSender() {}

    public static String send(String chatId, File logFile, String caption) {
        return "External log uploads are disabled";
    }
}
