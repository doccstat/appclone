package com.lixingchi.appclone;

import android.os.Process;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Shizuku UserService that executes shell commands inside Shizuku's privileged process
 * (uid 2000 for Wireless Debugging / ADB mode, or uid 0 for root-mode Shizuku).
 */
public final class ShizukuShellService extends IShellService.Stub {
    public ShizukuShellService() {}

    @Override public void destroy() {
        System.exit(0);
    }

    @Override public int getUid() {
        return Process.myUid();
    }

    @Override public String[] run(String command, long timeoutMillis) {
        java.lang.Process process = null;
        FutureTask<String> output = null;
        try {
            process = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
            final java.lang.Process child = process;
            output = new FutureTask<>(() -> {
                StringBuilder out = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(child.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) out.append(line).append('\n');
                }
                return out.toString();
            });
            Thread reader = new Thread(output, "shizuku-shell-out");
            reader.setDaemon(true);
            reader.start();
            long waitMs = Math.max(1000L, timeoutMillis);
            if (!process.waitFor(waitMs, TimeUnit.MILLISECONDS)) {
                return new String[]{"-1", "Shizuku command timed out. Refresh the profile state before retrying."};
            }
            return new String[]{String.valueOf(process.exitValue()), output.get(1, TimeUnit.SECONDS)};
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new String[]{"-1", "Shizuku command interrupted. Refresh the profile state before retrying."};
        } catch (Exception e) {
            return new String[]{"-1", e.toString()};
        } finally {
            if (process != null) process.destroyForcibly();
            if (output != null) output.cancel(true);
        }
    }
}
