package top.niunaijun.blackbox.utils.compat;

/** Preserve the actual AIDL argument width when removing a single flag. */
public final class BindFlagCompat {
    private BindFlagCompat() {}
    public static Object clearExternalService(Object flags, int externalServiceFlag) {
        if (flags instanceof Long) {
            return Long.valueOf((Long) flags & ~Integer.toUnsignedLong(externalServiceFlag));
        }
        if (flags instanceof Integer) {
            return Integer.valueOf((Integer) flags & ~externalServiceFlag);
        }
        throw new IllegalArgumentException("Unsupported bind flags argument");
    }
}
