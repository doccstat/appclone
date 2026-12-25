package com.lixingchi.appclone;

import android.util.Log;

import java.util.Collection;
import java.util.Collections;
import java.util.TreeSet;

/**
 * Ensures clone profiles have working network and DNS access:
 * <ul>
 *   <li>Inserts clone UID-range {@code RETURN} rules into root iptables proxy chains (such as
 *       AdGuard's {@code ADGUARD_OUTPUT}) so clone traffic bypasses User-0-only local proxies.</li>
 *   <li>When Android Private DNS is still at its default ({@code null} or {@code opportunistic}),
 *       enables DNS-over-TLS ({@code dns.adguard-dns.com} when AdGuard is active, otherwise
 *       {@code one.one.one.one}) so {@code netd} resolves clone queries over its shared TLS
 *       connection instead of per-UID cleartext {@code send_dg} sockets that can fail with
 *       {@code EPERM} on Android 17+. Leaves custom {@code hostname} and explicit {@code off}
 *       settings untouched.</li>
 * </ul>
 */
final class CloneNetwork {
    private static final int PER_USER_RANGE = 100_000;
    static final String ADGUARD_DOT_HOST = "dns.adguard-dns.com";
    static final String DEFAULT_DOT_HOST = "one.one.one.one";

    static String uidRange(int userId) {
        long start = (long) userId * PER_USER_RANGE;
        long end = start + PER_USER_RANGE - 1;
        return start + "-" + end;
    }

    static String bypassCommand(Collection<Integer> userIds) {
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
        return "for cmd in iptables ip6tables; do "
                + "for tbl in nat filter mangle; do "
                + "$cmd -t $tbl -L ADGUARD_OUTPUT >/dev/null 2>&1 || continue; "
                + "for r in " + ranges + "; do "
                + "$cmd -t $tbl -C ADGUARD_OUTPUT -m owner --uid-owner $r -j RETURN 2>/dev/null "
                + "|| $cmd -t $tbl -I ADGUARD_OUTPUT 1 -m owner --uid-owner $r -j RETURN 2>/dev/null; "
                + "done; done; done; "
                + "mode=$(settings get global private_dns_mode 2>/dev/null); "
                + "if [ -z \"$mode\" ] || [ \"$mode\" = \"null\" ] || [ \"$mode\" = \"opportunistic\" ]; then "
                + "spec=" + DEFAULT_DOT_HOST + "; "
                + "iptables -t nat -L ADGUARD_OUTPUT >/dev/null 2>&1 && spec=" + ADGUARD_DOT_HOST + "; "
                + "settings put global private_dns_specifier \"$spec\" 2>/dev/null; "
                + "settings put global private_dns_mode hostname 2>/dev/null; "
                + "fi; true";
    }

    static void ensureBypass(int userId) {
        if (userId <= 0) return;
        ensureBypass(Collections.singletonList(userId));
    }

    static void ensureBypass(Collection<Integer> userIds) {
        String command = bypassCommand(userIds);
        if (command.isEmpty()) return;
        try {
            Shell.root(command);
        } catch (RuntimeException error) {
            Log.w("AppClone", "Could not apply clone proxy bypass", error);
        }
    }

    private CloneNetwork() {}
}
