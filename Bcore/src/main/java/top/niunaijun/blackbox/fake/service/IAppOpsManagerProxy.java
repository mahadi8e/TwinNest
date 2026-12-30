package top.niunaijun.blackbox.fake.service;

import android.app.AppOpsManager;
import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.app.BRAppOpsManager;
import black.android.os.BRServiceManager;
import black.com.android.internal.app.BRIAppOpsServiceStub;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;


public class IAppOpsManagerProxy extends BinderInvocationStub {
    public IAppOpsManagerProxy() {
        super(BRServiceManager.get().getService(Context.APP_OPS_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder call = BRServiceManager.get().getService(Context.APP_OPS_SERVICE);
        return BRIAppOpsServiceStub.get().asInterface(call);
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        if (BRAppOpsManager.get(null)._check_mService() != null) {
            AppOpsManager appOpsManager = (AppOpsManager) BlackBoxCore.getContext().getSystemService(Context.APP_OPS_SERVICE);
            try {
                BRAppOpsManager.get(appOpsManager)._set_mService(getProxyInvocation());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        replaceSystemService(Context.APP_OPS_SERVICE);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // Map only an actual guest UID/package pair for self operations.
        // Keep Android's return type, denial, auditing and attribution intact.
        switch (method.getName()) {
            case "checkPackage":
                SharedPermissionIdentity.mapAppOpsIdentity(args, 1);
                break;
            case "checkOperation":
            case "checkOperationForDevice":
            case "noteOperation":
            case "checkOpNoThrow":
            case "noteOp":
            case "noteOpNoThrow":
                SharedPermissionIdentity.mapAppOpsIdentity(args, 2);
                break;
            case "checkAudioOperation":
                SharedPermissionIdentity.mapAppOpsIdentity(args, 3);
                break;
            case "startOperation":
            case "finishOperation":
            case "startOp":
            case "startOpNoThrow":
            case "finishOp":
                SharedPermissionIdentity.mapAppOpsIdentity(args, 3);
                break;
            default:
                break;
        }
        return super.invoke(proxy, method, args);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
