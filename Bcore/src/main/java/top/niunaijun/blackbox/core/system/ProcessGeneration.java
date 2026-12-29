package top.niunaijun.blackbox.core.system;

import java.util.Map;

/** Identity-based registry removal prevents delayed callbacks deleting replacements. */
public final class ProcessGeneration {
    private ProcessGeneration() {}
    public static <K, V> boolean removeIfCurrent(Map<K, V> map, K key, V expected) {
        if (map == null || expected == null || map.get(key) != expected) return false;
        map.remove(key);
        return true;
    }
}
