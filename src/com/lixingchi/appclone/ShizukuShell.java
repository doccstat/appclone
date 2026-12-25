package com.lixingchi.appclone;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.util.Log;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/**
 * Manages Shizuku availability, permission checks, and a cached {@link IShellService} UserService
 * binding so App Clone can run privileged {@code pm}/{@code am}/{@code cmd} commands without root.
 */
final class ShizukuShell {
    static final int PERMISSION_REQUEST_CODE = 4102;
    private static final long BIND_TIMEOUT_SECONDS = 6;

    private static volatile Context appContext;
    private static volatile IShellService cachedService;
    private static volatile ServiceConnection activeConnection;
    private static final Object BIND_LOCK = new Object();

    static void init(Context context) {
        if (context == null) return;
        appContext = context.getApplicationContext();
        try {
            Shizuku.addBinderDeadListener(() -> {
                synchronized (BIND_LOCK) {
                    cachedService = null;
                    activeConnection = null;
                }
                Shell.resetProbe();
            });
            Shizuku.addBinderReceivedListenerSticky(Shell::resetProbe);
        } catch (Throwable ignored) {
            // Safe no-op in host JVM / Robolectric unit tests.
        }
    }

    static boolean isAvailable() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean hasPermission() {
        try {
            return Shizuku.pingBinder()
                    && !Shizuku.isPreV11()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean needsPermission() {
        try {
            return Shizuku.pingBinder()
                    && !Shizuku.isPreV11()
                    && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static int serverUid() {
        try {
            return Shizuku.pingBinder() ? Shizuku.getUid() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static boolean requestPermission() {
        try {
            if (!needsPermission()) return false;
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE);
            return true;
        } catch (Throwable error) {
            Log.w("AppClone", "Could not request Shizuku permission", error);
            return false;
        }
    }

    static void addPermissionListener(Shizuku.OnRequestPermissionResultListener listener) {
        try {
            Shizuku.addRequestPermissionResultListener(listener);
        } catch (Throwable ignored) {}
    }

    static void removePermissionListener(Shizuku.OnRequestPermissionResultListener listener) {
        try {
            Shizuku.removeRequestPermissionResultListener(listener);
        } catch (Throwable ignored) {}
    }

    static Shell.Result run(String command, long timeout, TimeUnit unit) {
        if (!isAvailable()) {
            return new Shell.Result(-1,
                    "Shizuku is not running. Start Shizuku (Wireless Debugging or ADB) and tap Retry.");
        }
        if (!hasPermission()) {
            return new Shell.Result(-1,
                    "Shizuku is running but needs permission. Tap Grant Shizuku, then tap Retry.");
        }
        IShellService service = obtainService();
        if (service == null) {
            return new Shell.Result(-1,
                    "Could not connect to Shizuku shell service. Make sure Shizuku is running and tap Retry.");
        }
        try {
            String[] response = service.run(command, unit.toMillis(timeout));
            if (response == null || response.length < 2) {
                return new Shell.Result(-1, "Empty response from Shizuku shell service.");
            }
            int code;
            try {
                code = Integer.parseInt(response[0]);
            } catch (NumberFormatException ignored) {
                code = -1;
            }
            return new Shell.Result(code, response[1] == null ? "" : response[1]);
        } catch (Throwable error) {
            synchronized (BIND_LOCK) {
                cachedService = null;
                activeConnection = null;
            }
            return new Shell.Result(-1, "Shizuku command failed: " + error);
        }
    }

    private static IShellService obtainService() {
        synchronized (BIND_LOCK) {
            if (cachedService != null && cachedService.asBinder().pingBinder()) {
                return cachedService;
            }
            cachedService = null;
            Context ctx = appContext;
            if (ctx == null) return null;
            CountDownLatch latch = new CountDownLatch(1);
            final IShellService[] holder = new IShellService[1];
            ServiceConnection conn = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                    IShellService svc = IShellService.Stub.asInterface(binder);
                    holder[0] = svc;
                    cachedService = svc;
                    latch.countDown();
                }

                @Override public void onServiceDisconnected(ComponentName name) {
                    synchronized (BIND_LOCK) {
                        if (activeConnection == this) {
                            cachedService = null;
                            activeConnection = null;
                        }
                    }
                }
            };
            activeConnection = conn;
            try {
                Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                        new ComponentName(ctx.getPackageName(), ShizukuShellService.class.getName()))
                        .daemon(false)
                        .processNameSuffix("shizuku_shell")
                        .debuggable(false)
                        .version(1);
                Shizuku.bindUserService(args, conn);
                latch.await(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Throwable error) {
                Log.w("AppClone", "Could not bind Shizuku shell service", error);
                return null;
            }
            return holder[0];
        }
    }

    private ShizukuShell() {}
}
