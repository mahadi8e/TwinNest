package top.niunaijun.blackbox.utils;

import java.io.File;
import java.util.Enumeration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import top.niunaijun.blackbox.BlackBoxCore;


public class AbiUtils {
    private boolean arm32, arm64, scanned;
    private final long modified, length;
    private static final Map<File, AbiUtils> sAbiUtilsMap = Collections.synchronizedMap(
            new LinkedHashMap<File, AbiUtils>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<File, AbiUtils> eldest) {
                    return size() > 512;
                }
            });

    public static boolean isSupport(File apkFile) {
        AbiUtils abiUtils = sAbiUtilsMap.get(apkFile);
        if (abiUtils == null || abiUtils.modified != apkFile.lastModified()
                || abiUtils.length != apkFile.length()) {
            abiUtils = new AbiUtils(apkFile);
            if (abiUtils.scanned) sAbiUtilsMap.put(apkFile, abiUtils);
        }
        if (abiUtils.isEmptyAib()) {
            return true;
        }

        if (BlackBoxCore.is64Bit()) {
            return abiUtils.is64Bit();
        } else {
            return abiUtils.is32Bit();
        }
    }

    public AbiUtils(File apkFile) {
        modified = apkFile.lastModified();
        length = apkFile.length();
        try (ZipFile zipFile = new ZipFile(apkFile)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry zipEntry = entries.nextElement();
                String name = zipEntry.getName();
                if (name.startsWith("lib/arm64-v8a/")) arm64 = true;
                else if (name.startsWith("lib/armeabi/") || name.startsWith("lib/armeabi-v7a/")) arm32 = true;
                if (arm32 && arm64) break;
            }
        } catch (Exception e) {
            // Do not remember incomplete results from transient read failures.
            return;
        }
        scanned = true;
    }

    public boolean is64Bit() {
        return arm64;
    }

    public boolean is32Bit() {
        return arm32;
    }

    public boolean isEmptyAib() {
        return !arm32 && !arm64;
    }
}
