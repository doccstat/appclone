package com.lixingchi.appclone;

import android.util.Log;

import java.util.Collection;
import java.util.Collections;
import java.util.TreeSet;

/**
 * Ensures clone profiles have working network and DNS access:
 * <ul>
 *   <li>Always inserts clone UID-range {@code RETURN} rules into root iptables proxy chains (such
 *       as AdGuard's {@code ADGUARD_OUTPUT}) so clone traffic bypasses User-0-only local proxies
 *       without affecting User 0 or device-wide DNS.</li>
 *   <li>Optionally (when opted in via Settings), switches default/opportunistic Android Private
 *       DNS to DNS-over-TLS ({@code dns.adguard-dns.com} when AdGuard is active, otherwise
 *       {@code one.one.one.one}) to work around Android 17 {@code netd} cleartext DNS
 *       {@code EPERM} errors. Custom {@code hostname} and explicit {@code off} settings are left
 *       untouched, and disabling the option restores {@code opportunistic} if App Clone set it.</li>
 * </ul>
 */
final class CloneNetwork {
    private static final int PER_USER_RANGE = 100_000;
    static final String ADGUARD_DOT_HOST = "dns.adguard-dns.com";
    static final String DEFAULT_DOT_HOST = "one.one.one.one";
    static final String MANAGED_DNS_KEY = "appclone_managed_private_dns";
    private static final Object DNS_LOCK = new Object();
    private static volatile boolean autoPrivateDns;

    static void setAutoPrivateDns(boolean enabled) {
        autoPrivateDns = enabled;
    }

    static boolean autoPrivateDns() {
        return autoPrivateDns;
    }

    static String uidRange(int userId) {
        long start = (long) userId * PER_USER_RANGE;
        long end = start + PER_USER_RANGE - 1;
        return start + "-" + end;
    }

    static String privateDnsCommand(boolean enable) {
        if (enable) {
            return "mode=$(settings get global private_dns_mode 2>/dev/null); "
                    + "if [ -z \"$mode\" ] || [ \"$mode\" = \"null\" ] || [ \"$mode\" = \"opportunistic\" ]; then "
                    + "spec=" + DEFAULT_DOT_HOST + "; "
                    + "iptables -t nat -L ADGUARD_OUTPUT >/dev/null 2>&1 && spec=" + ADGUARD_DOT_HOST + "; "
                    + "settings put global private_dns_specifier \"$spec\" 2>/dev/null "
                    + "&& settings put global private_dns_mode hostname 2>/dev/null "
                    + "&& settings put global " + MANAGED_DNS_KEY + " \"$spec\" 2>/dev/null; "
                    + "fi; true";
        }
        return "managed=$(settings get global " + MANAGED_DNS_KEY + " 2>/dev/null); "
                + "if [ -n \"$managed\" ] && [ \"$managed\" != \"null\" ]; then "
                + "mode=$(settings get global private_dns_mode 2>/dev/null); "
                + "spec=$(settings get global private_dns_specifier 2>/dev/null); "
                + "if [ \"$mode\" = \"hostname\" ] && [ \"$spec\" = \"$managed\" ]; then "
                + "settings put global private_dns_mode opportunistic 2>/dev/null "
                + "&& settings delete global " + MANAGED_DNS_KEY + " 2>/dev/null; "
                + "else settings delete global " + MANAGED_DNS_KEY + " 2>/dev/null; fi; "
                + "fi; true";
    }

    static String bypassCommand(Collection<Integer> userIds) {
        return bypassCommand(userIds, autoPrivateDns);
    }

    static String bypassCommand(Collection<Integer> userIds, boolean includePrivateDns) {
        if (userIds == null || userIds.isEmpty()) return "";
        TreeSet<Integer> valid = new TreeSet<>();
        for (Integer id : userIds) {
            if (id != null && id > 0) valid.add(id);
        }
        if (valid.isEmpty()) return "";
        StringBuilder ranges = new StringBuilder();
        for (int id : valid) {
            if (ranges.length() > 0) ranges.append(' ');
            ranges.append(uidRange(id));
        }
        String iptables = "for cmd in iptables ip6tables; do "
                + "for tbl in nat filter mangle; do "
                + "$cmd -t $tbl -L ADGUARD_OUTPUT >/dev/null 2>&1 || continue; "
                + "for r in " + ranges + "; do "
                + "$cmd -t $tbl -C ADGUARD_OUTPUT -m owner --uid-owner $r -j RETURN 2>/dev/null "
                + "|| $cmd -t $tbl -I ADGUARD_OUTPUT 1 -m owner --uid-owner $r -j RETURN 2>/dev/null; "
                + "done; done; done";
        return iptables + "; " + privateDnsCommand(includePrivateDns);
    }

    static void applyPrivateDnsAsync(boolean enable) {
        autoPrivateDns = enable;
        new Thread(() -> {
            synchronized (DNS_LOCK) {
                try {
                    Shell.root(privateDnsCommand(autoPrivateDns));
                } catch (RuntimeException error) {
                    Log.w("AppClone", "Could not update Private DNS setting", error);
                }
            }
        }, "clone-private-dns").start();
    }

    static void ensureBypass(int userId) {
        if (userId <= 0) return;
        ensureBypass(Collections.singletonList(userId));
    }

    static void ensureBypass(Collection<Integer> userIds) {
        synchronized (DNS_LOCK) {
            String command = bypassCommand(userIds, autoPrivateDns);
            if (command.isEmpty()) return;
            try {
                Shell.root(command);
            } catch (RuntimeException error) {
                Log.w("AppClone", "Could not apply clone proxy bypass", error);
            }
        }
    }

    private CloneNetwork() {}
}
