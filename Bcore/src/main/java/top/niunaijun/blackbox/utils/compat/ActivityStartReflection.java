package top.niunaijun.blackbox.utils.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Invoke the existing instrumentation once, preserving Android's exception. */
public final class ActivityStartReflection {
    private ActivityStartReflection() {}

    public static Object invoke(Object target, Class<?>[] types, Object[] args) throws Throwable {
        if (target == null) throw new IllegalStateException("No base instrumentation");
        Method method = null;
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                method = type.getDeclaredMethod("execStartActivity", types);
                break;
            } catch (NoSuchMethodException ignored) {
                // Only search on lookup failure, never retry an invocation.
            }
        }
        if (method == null) throw new NoSuchMethodException("execStartActivity");
        method.setAccessible(true);
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException failure) {
            throw failure.getCause() != null ? failure.getCause() : failure;
        }
    }
}
