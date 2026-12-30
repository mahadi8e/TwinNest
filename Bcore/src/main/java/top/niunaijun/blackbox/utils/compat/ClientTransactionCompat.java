package top.niunaijun.blackbox.utils.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Android's newer transactions carry activity tokens on individual items. */
public final class ClientTransactionCompat {
    private ClientTransactionCompat() {}

    public static List<?> items(Object transaction) {
        Object items = read(transaction, "getTransactionItems", "mTransactionItems");
        if (items instanceof List && !((List<?>) items).isEmpty()) return (List<?>) items;
        Object callbacks = read(transaction, "getCallbacks", "mActivityCallbacks");
        return callbacks instanceof List ? (List<?>) callbacks : null;
    }

    public static Object token(Object transaction, Object item) {
        Object token = read(item, "getActivityToken", "mActivityToken");
        return token != null ? token : read(transaction, "getActivityToken", "mActivityToken");
    }

    public static Object read(Object object, String getter, String field) {
        if (object == null) return null;
        if (getter != null) {
            try {
                Method method = object.getClass().getMethod(getter);
                method.setAccessible(true);
                Object value = method.invoke(object);
                if (value != null) return value;
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field member = type.getDeclaredField(field);
                member.setAccessible(true);
                return member.get(object);
            } catch (NoSuchFieldException ignored) {
                // ActivityTransactionItem owns the token on recent Android.
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }
        return null;
    }
}
