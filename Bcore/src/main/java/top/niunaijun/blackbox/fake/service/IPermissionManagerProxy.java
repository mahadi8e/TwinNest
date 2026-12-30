package top.niunaijun.blackbox.fake.service;

import java.lang.reflect.Method;

import black.android.app.BRActivityThread;
import black.android.app.BRContextImpl;
import black.android.os.BRServiceManager;
import black.android.permission.BRIPermissionManagerStub;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.service.base.ValueMethodProxy;
import top.niunaijun.blackbox.utils.Reflector;
import top.niunaijun.blackbox.utils.PermissionTrace;
import top.niunaijun.blackbox.utils.compat.BuildCompat;


public class IPermissionManagerProxy extends BinderInvocationStub {
    public static final String TAG = "IPermissionManagerProxy";

    private static final String P = "permissionmgr";

    public IPermissionManagerProxy() {
        super(BRServiceManager.get().getService(P));
    }

    @Override
    protected Object getWho() {
        return BRIPermissionManagerStub.get().asInterface(BRServiceManager.get().getService(P));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("permissionmgr");
        BRActivityThread.getWithException()._set_sPermissionManager(proxyInvocation);
        
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
        addMethodHook(new ValueMethodProxy("addPermissionAsync", true));
        addMethodHook(new ValueMethodProxy("addPermission", true));
        addMethodHook(new ValueMethodProxy("performDexOpt", true));
        addMethodHook(new ValueMethodProxy("performDexOptIfNeeded", false));
        addMethodHook(new ValueMethodProxy("performDexOptSecondary", true));
        addMethodHook(new ValueMethodProxy("addOnPermissionsChangeListener", 0));
        addMethodHook(new ValueMethodProxy("removeOnPermissionsChangeListener", 0));
        addMethodHook(new ValueMethodProxy("checkDeviceIdentifierAccess", false));
        addMethodHook(new SharedPermissionQuery("checkPermission"));
        addMethodHook(new SharedPermissionQuery("checkUidPermission"));
        addMethodHook(new SharedPermissionQuery("shouldShowRequestPermissionRationale"));
        addMethodHook(new SharedPermissionQuery("getPermissionFlags"));
        if (BuildCompat.isOreo()) {
            addMethodHook(new ValueMethodProxy("notifyDexLoad", 0));
            addMethodHook(new ValueMethodProxy("notifyPackageUse", 0));
            addMethodHook(new ValueMethodProxy("setInstantAppCookie", false));
            addMethodHook(new ValueMethodProxy("isInstantApp", false));
        }
    }

    // Different Android releases place the package before or after the
    // permission name. Only the current guest package is substituted.
    private static class SharedPermissionQuery extends MethodHook {
        private final String name;
        SharedPermissionQuery(String name) { this.name = name; }
        @Override
        public String getMethodName() { return name; }
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if ("checkUidPermission".equals(name)) {
                SharedPermissionIdentity.mapPermissionUid(args);
            } else {
                SharedPermissionIdentity.mapGuestPackage(args, 0);
                SharedPermissionIdentity.mapGuestPackage(args, 1);
            }
            Object result = method.invoke(who, args);
            PermissionTrace.query(name, args, result);
            return result;
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

}
