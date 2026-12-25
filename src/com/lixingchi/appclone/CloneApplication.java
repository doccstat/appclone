package com.lixingchi.appclone;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.os.Process;
import com.google.android.material.color.DynamicColors;

public final class CloneApplication extends Application {
    InventoryCache inventory = new InventoryCache(() -> Inventory.load(this),
            task -> new Thread(task, "clone-inventory").start());
    private int startedActivities;
    private boolean wentBackground;
    private long lastNetworkHandle = -1;

    static InventoryCache inventory(Context context) {
        return ((CloneApplication) context.getApplicationContext()).inventory;
    }

    @Override public void onCreate() {
        super.onCreate();
        ProfileStart.apkPath = getApplicationInfo().sourceDir;
        ShizukuShell.init(this);
        Shell.setMode(Settings.privilegeMode(this));
        CloneNetwork.setAutoPrivateDns(Settings.clonePrivateDns(this));
        DynamicColors.applyToActivitiesIfAvailable(this);
        if (Settings.preloadPickerApps(this)) AddClone.preloadAsync(this);
        registerNetworkBypassWatcher();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity activity) {
                if (startedActivities == 0 && wentBackground) {
                    wentBackground = false;
                    inventory.invalidate();
                    AddClone.clearPreload();
                    if (Settings.preloadPickerApps(CloneApplication.this)) {
                        AddClone.preloadAsync(CloneApplication.this);
                    }
                }
                startedActivities++;
            }
            @Override public void onActivityStopped(Activity activity) {
                startedActivities = Math.max(0, startedActivities - 1);
                if (startedActivities == 0 && !activity.isChangingConfigurations()) {
                    wentBackground = true;
                }
            }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    private void registerNetworkBypassWatcher() {
        if (Process.myUid() / 100000 != 0) return;
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm == null) return;
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network network) {
                    long handle = network.getNetworkHandle();
                    if (handle == lastNetworkHandle) return;
                    lastNetworkHandle = handle;
                    NetworkBypassJob.schedule(CloneApplication.this, 4_000);
                }
            });
        } catch (RuntimeException ignored) {
            // Best-effort watcher; launcher and inventory hooks also apply the bypass.
        }
    }
}
