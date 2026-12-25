package com.lixingchi.appclone;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Process;
import android.util.Log;

/**
 * Finite JobScheduler task that re-applies {@link CloneNetwork} proxy bypass rules after boot or
 * network changes (when root proxies like AdGuard flush and rebuild {@code ADGUARD_OUTPUT}).
 */
public final class NetworkBypassJob extends JobService {
    static final int JOB_ID = 2;

    static void schedule(Context context, long delayMs) {
        if (context == null || Process.myUid() / 100000 != 0) return;
        try {
            JobScheduler scheduler = context.getSystemService(JobScheduler.class);
            if (scheduler == null) return;
            long latency = Math.max(0L, delayMs);
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, NetworkBypassJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .setMinimumLatency(latency)
                    .setOverrideDeadline(latency + 15_000L)
                    .build();
            scheduler.schedule(job);
        } catch (RuntimeException error) {
            Log.w("AppClone", "Could not schedule clone network bypass job", error);
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (Process.myUid() / 100000 != 0) return false;
        new Thread(() -> {
            try {
                Clones.list();
            } catch (RuntimeException error) {
                Log.w("AppClone", "Clone network bypass job failed", error);
            } finally {
                new Handler(getMainLooper()).post(() -> jobFinished(params, false));
            }
        }, "clone-net-bypass").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return true;
    }
}
