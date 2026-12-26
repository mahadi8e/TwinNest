package top.niunaijun.blackbox.fake.frameworks;

import android.os.IBinder;
import android.os.IInterface;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.ParameterizedType;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicReference;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.utils.Reflector;


public abstract class BlackManager<Service extends IInterface> {
    public static final String TAG = "BlackManager";
    public static final long RETRY_TIMEOUT_MS = 2000;

    // Reuse only a successful liveness probe during a short burst of lookups.
    // The real transaction, binder death notifications and isBinderAlive still
    // run independently. No account, credential or service response is cached.
    private static final long PROBE_INTERVAL_MS = 100;

    private final AtomicReference<Connection> connection = new AtomicReference<>();
    private volatile long retryAfter;

    protected abstract String getServiceName();

    // Each callback owns exactly one connection. A delayed notification from
    // an old process must never clear a newer registration for the same name.
    private final class Connection implements IBinder.DeathRecipient {
        final Service service;
        final IBinder binder;
        volatile boolean dead;
        private volatile long probeAfter;

        Connection(Service service) {
            this.service = service;
            this.binder = service.asBinder();
        }

        @Override
        public void binderDied() {
            dead = true;
            if (connection.compareAndSet(this, null)) {
                Log.w(TAG, "Service died: " + getServiceName());
            }
        }

        boolean alive(boolean explicitCheck) {
            try {
                if (dead || !binder.isBinderAlive()) return false;
                long now = SystemClock.elapsedRealtime();
                if (!explicitCheck && now < probeAfter) return true;
                if (!binder.pingBinder() || dead) return false;
                probeAfter = now + PROBE_INTERVAL_MS;
                return true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Binder health check failed for " + getServiceName());
                return false;
            }
        }

        void detach() {
            if (dead) return;
            try {
                binder.unlinkToDeath(this, 0);
            } catch (NoSuchElementException ignored) {
                // Already unlinked by the platform.
            }
        }
    }

    private Service cachedService(boolean explicitCheck) {
        Connection current = connection.get();
        if (current == null) return null;
        if (current.alive(explicitCheck) && current == connection.get()) return current.service;
        if (connection.compareAndSet(current, null)) current.detach();
        return null;
    }

    public Service getService() {
        Service current = cachedService(false);
        if (current != null) return current;

        // Only a failed lookup needs backoff. A recently cleared or dead
        // connection is never a usable answer, even during a fast restart.
        if (SystemClock.elapsedRealtime() < retryAfter) return null;
        try {
            IBinder binder = BlackBoxCore.get().getService(getServiceName());
            if (binder != null && binder.isBinderAlive()) {
                String stub = getTClass().getName() + "$Stub";
                Service service = Reflector.on(stub).method("asInterface", IBinder.class)
                        .call(binder);
                if (service != null) {
                    Connection next = new Connection(service);
                    next.binder.linkToDeath(next, 0);
                    // Never hold a Java lock across binder calls. Concurrent
                    // lookups may race, but only one listener stays registered.
                    if (!connection.compareAndSet(null, next)) {
                        next.detach();
                    }
                    current = cachedService(false);
                    if (current != null) {
                        retryAfter = 0;
                        return current;
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to connect to " + getServiceName(), e);
        }
        retryAfter = SystemClock.elapsedRealtime() + RETRY_TIMEOUT_MS;
        return cachedService(false);
    }

    public void clearServiceCache() {
        Connection old = connection.getAndSet(null);
        if (old != null) {
            retryAfter = 0;
            old.detach();
        }
    }

    public boolean isServiceHealthy() {
        return cachedService(true) != null;
    }

    @SuppressWarnings("unchecked")
    private Class<Service> getTClass() {
        return (Class<Service>) ((ParameterizedType) getClass().getGenericSuperclass()).getActualTypeArguments()[0];
    }
}
