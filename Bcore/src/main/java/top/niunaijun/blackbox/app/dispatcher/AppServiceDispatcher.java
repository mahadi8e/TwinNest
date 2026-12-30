package top.niunaijun.blackbox.app.dispatcher;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.entity.ServiceRecord;
import top.niunaijun.blackbox.entity.UnbindRecord;
import top.niunaijun.blackbox.proxy.record.ProxyServiceRecord;

import static android.app.Service.START_NOT_STICKY;

public class AppServiceDispatcher {
    public static final String TAG = "AppServiceDispatcher";

    private static final AppServiceDispatcher sServiceDispatcher = new AppServiceDispatcher();

    private Map<Intent.FilterComparison, ServiceRecord> mService = new ConcurrentHashMap<>();

    public static AppServiceDispatcher get() {
        return sServiceDispatcher;
    }

    private final Handler mHandler = BlackBoxCore.get().getHandler();

    public IBinder onBind(Intent proxyIntent) {
        ProxyServiceRecord serviceRecord = ProxyServiceRecord.create(proxyIntent);
        Intent intent = serviceRecord.mServiceIntent;
        ServiceInfo serviceInfo = serviceRecord.mServiceInfo;

        if (intent == null || serviceInfo == null) {
            android.util.Log.e("TS_BOOT", "AppServiceDispatcher.onBind NULL record intent=" + intent + " serviceInfo=" + serviceInfo);
            return null;
        }


        Service service = getOrCreateService(serviceRecord);
        if (service == null) {
            android.util.Log.e("TS_BOOT", "AppServiceDispatcher.onBind getOrCreateService NULL service=" + serviceInfo.name);
            return null;
        }

        intent.setExtrasClassLoader(service.getClassLoader());

        ServiceRecord record = findRecord(intent);
        record.incrementAndGetBindCount(intent);
        if (record.hasBinder(intent)) {
            if (record.isRebind()) {
                service.onRebind(intent);
                record.setRebind(false);
            }
            return record.getBinder(intent);
        }

        try {
            IBinder iBinder = service.onBind(intent);
            if (iBinder == null) android.util.Log.w("TS_BOOT", "Service returned null binder: " + serviceInfo.name);
            if (iBinder != null) {
                record.addBinder(intent, iBinder);
            }
            return iBinder;
        } catch (Throwable e) {
            android.util.Log.e("TS_BOOT", "AppServiceDispatcher.onBind onBind THREW service=" + serviceInfo.name, e);
        }
        return null;
    }

    public int onStartCommand(Intent proxyIntent, int flags, int startId) {
        ProxyServiceRecord stubRecord = ProxyServiceRecord.create(proxyIntent);
        if (stubRecord.mServiceIntent == null || stubRecord.mServiceInfo == null) {
            return START_NOT_STICKY;
        }


        Service service = getOrCreateService(stubRecord);
        if (service == null)
            return START_NOT_STICKY;
        stubRecord.mServiceIntent.setExtrasClassLoader(service.getClassLoader());
        ServiceRecord record = findRecord(stubRecord.mServiceIntent);
        record.setStartId(stubRecord.mStartId);
        try {
            int i = service.onStartCommand(stubRecord.mServiceIntent, flags, stubRecord.mStartId);
            BlackBoxCore.getBActivityManager().onStartCommand(proxyIntent, stubRecord.mUserId);
            return i;
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return START_NOT_STICKY;
    }

    public void onDestroy() {
        if (mService.size() > 0) {
            for (Map.Entry<Intent.FilterComparison, ServiceRecord> entry : mService.entrySet()) {
                ServiceRecord record = entry.getValue();
                if (!mService.remove(entry.getKey(), record)) continue;
                try {
                    record.getService().onDestroy();
                } catch (Throwable e) {
                    android.util.Log.e("TS_BOOT", "Service destroy failed", e);
                }
            }
        }

    }

    public void onConfigurationChanged(Configuration newConfig) {
        if (mService.size() > 0) {
            for (ServiceRecord record : mService.values()) {
                try {
                    record.getService().onConfigurationChanged(newConfig);
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }

    }

    public void onLowMemory() {
        if (mService.size() > 0) {
            for (ServiceRecord record : mService.values()) {
                try {
                    record.getService().onLowMemory();
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }

    }

    public void onTrimMemory(int level) {
        if (mService.size() > 0) {
            for (ServiceRecord record : mService.values()) {
                try {
                    record.getService().onTrimMemory(level);
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }
        
    }

    public boolean onUnbind(Intent proxyIntent) {
        ProxyServiceRecord stubRecord = ProxyServiceRecord.create(proxyIntent);
        if (stubRecord.mServiceIntent == null || stubRecord.mServiceInfo == null) {
            return false;
        }
        Intent intent = stubRecord.mServiceIntent;

        try {
            UnbindRecord unbindRecord = BlackBoxCore.getBActivityManager().onServiceUnbind(proxyIntent, BlackBoxCore.getUserId());
            if (unbindRecord == null)
                return false;

            ServiceRecord record = findRecord(intent);
            if (record == null || record.getService() == null) return false;
            Service service = record.getService();
            intent.setExtrasClassLoader(service.getClassLoader());

            record.decreaseConnectionCount(intent);
            boolean lastConnection = unbindRecord.getBindCount() <= 0;
            if (!lastConnection) return false;

            boolean rebind = false;
            try {
                rebind = service.onUnbind(intent);
            } catch (Throwable e) {
                android.util.Log.e("TS_BOOT", "Service onUnbind failed", e);
            }
            if (unbindRecord.getStartId() == 0) {
                if (mService.remove(new Intent.FilterComparison(intent), record)) {
                    try {
                        service.onDestroy();
                    } finally {
                        BlackBoxCore.getBActivityManager().onServiceDestroy(proxyIntent, stubRecord.mUserId);
                    }
                }
                return false;
            }
            record.setRebind(rebind);
            if (!rebind) record.clearBinder(intent);
            return false; // a new proxy binding is dispatched by onBind
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return false;
    }

    public IBinder peekService(Intent intent) {
        ServiceRecord record = findRecord(intent);
        if (record == null) {
            return null;
        }
        return record.getBinder(intent);
    }

    public void stopService(Intent intent) {
        if (intent == null) return;
        // Binder stop requests can arrive off-thread. Look up, remove and
        // destroy the same record on the guest main thread, in that order.
        Intent target = new Intent(intent);
        Runnable stop = () -> {
            ServiceRecord record = findRecord(target);
            if (record == null || record.getService() == null || record.getStartId() <= 0) return;
            if (!mService.remove(new Intent.FilterComparison(target), record)) return;
            try {
                record.getService().onDestroy();
            } catch (Throwable e) {
                android.util.Log.e("TS_BOOT", "Service stop failed", e);
            } finally {
                BlackBoxCore.getBActivityManager().onServiceDestroy(target, BlackBoxCore.getUserId());
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) stop.run();
        else mHandler.post(stop);
    }

    private ServiceRecord findRecord(Intent intent) {
        return mService.get(new Intent.FilterComparison(intent));
    }

    private Service getOrCreateService(ProxyServiceRecord proxyServiceRecord) {
        Intent intent = proxyServiceRecord.mServiceIntent;
        ServiceInfo serviceInfo = proxyServiceRecord.mServiceInfo;
        IBinder token = proxyServiceRecord.mToken;

        ServiceRecord record = findRecord(intent);
        if (record != null && record.getService() != null) {
            return record.getService();
        }
        Service service = BlackBoxCore.currentActivityThread().createService(serviceInfo, token);
        if (service == null)
            return null;
        record = new ServiceRecord();
        record.setService(service);
        mService.put(new Intent.FilterComparison(intent), record);
        return service;
    }
}
