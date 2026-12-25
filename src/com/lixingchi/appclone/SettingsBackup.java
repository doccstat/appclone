package com.lixingchi.appclone;

import android.content.Context;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Portable JSON export/import for App Clone settings, account labels, and profile blueprints. */
final class SettingsBackup {
    static final String FILE_NAME = "appclone-backup.json";
    private static final int VERSION = 2;

    static final class ProfileBlueprint {
        final String name;
        final String account;
        final List<String> packages;

        ProfileBlueprint(String name, String account, List<String> packages) {
            this.name = name;
            this.account = account == null ? "" : account.trim();
            this.packages = packages == null ? Collections.emptyList() : packages;
        }
    }

    static final class BackupPlan {
        final JSONObject settings;
        final Map<String, String> profileAccounts;
        final List<ProfileBlueprint> profiles;

        BackupPlan(JSONObject settings, Map<String, String> profileAccounts, List<ProfileBlueprint> profiles) {
            this.settings = settings;
            this.profileAccounts = profileAccounts;
            this.profiles = profiles;
        }

        int totalApps() {
            int sum = 0;
            for (ProfileBlueprint bp : profiles) sum += bp.packages.size();
            return sum;
        }
    }

    static final class RestoreResult {
        int profilesCreated;
        int profilesReused;
        int appsInstalled;
        int appsSkippedMissing;
        int errors;
    }

    static String exportJson(Context context) {
        return exportJson(context, null);
    }

    static String exportJson(Context context, Inventory inventory) {
        try {
            JSONObject settings = new JSONObject();
            settings.put("home_app_list_mode", Settings.homeMode(context));
            settings.put("profiles_by_app", Settings.profilesByApp(context));
            settings.put("default_profile_name", Settings.defaultProfileName(context));
            settings.put("picker_default_filter", Settings.pickerDefaultFilter(context));
            settings.put("preload_picker_apps", Settings.preloadPickerApps(context));
            settings.put("system_apps", Settings.systemApps(context));
            settings.put("prefix", Settings.prefix(context));
            settings.put("format", Settings.format(context));
            settings.put("auto_pin", Settings.autoPin(context));
            settings.put("confirm_toggles", Settings.confirmToggles(context));
            settings.put("clone_private_dns", Settings.clonePrivateDns(context));
            settings.put("after_reboot", BootPolicy.get(context).mode());

            JSONObject accounts = new JSONObject();
            for (Map.Entry<String, String> entry : Settings.allProfileAccounts(context).entrySet()) {
                accounts.put(entry.getKey(), entry.getValue());
            }

            JSONArray profiles = new JSONArray();
            if (inventory != null) {
                Set<String> systemPkgs = new HashSet<>();
                for (Inventory.Entry entry : inventory.apps) {
                    if (entry.system) systemPkgs.add(entry.app.pkg);
                }
                for (Inventory.Profile profile : inventory.profiles) {
                    JSONObject item = new JSONObject();
                    item.put("name", profile.clone.name);
                    String acct = Settings.profileAccount(context, profile.serial);
                    if (!acct.isEmpty()) item.put("account", acct);
                    List<String> userPkgs = new ArrayList<>();
                    for (String pkg : profile.packages) {
                        if (!systemPkgs.contains(pkg) && Apps.validPackage(pkg)) userPkgs.add(pkg);
                    }
                    Collections.sort(userPkgs);
                    JSONArray pkgArray = new JSONArray();
                    for (String pkg : userPkgs) pkgArray.put(pkg);
                    item.put("packages", pkgArray);
                    profiles.put(item);
                }
            }

            JSONObject root = new JSONObject();
            root.put("app", "AppClone");
            root.put("version", VERSION);
            root.put("settings", settings);
            root.put("profile_accounts", accounts);
            root.put("profiles", profiles);
            return root.toString(2);
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    static BackupPlan parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty backup file");
        }
        try {
            JSONObject root = new JSONObject(raw);
            JSONObject settings = root.optJSONObject("settings");
            JSONObject accountsObj = root.optJSONObject("profile_accounts");
            JSONArray profilesArr = root.optJSONArray("profiles");
            if (settings == null && accountsObj == null && profilesArr == null) {
                throw new IllegalArgumentException("Not an App Clone backup file");
            }
            Map<String, String> accounts = new LinkedHashMap<>();
            if (accountsObj != null) {
                Iterator<String> keys = accountsObj.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    try {
                        long serial = Long.parseLong(key);
                        if (serial > 0) accounts.put(key, accountsObj.optString(key, "").trim());
                    } catch (NumberFormatException ignored) { }
                }
            }
            List<ProfileBlueprint> profiles = new ArrayList<>();
            if (profilesArr != null) {
                for (int i = 0; i < profilesArr.length(); i++) {
                    JSONObject item = profilesArr.optJSONObject(i);
                    if (item == null) continue;
                    String name = item.optString("name", "");
                    try { ProfileRename.validate(name); }
                    catch (IllegalArgumentException ignored) { continue; }
                    String account = item.optString("account", "").trim();
                    List<String> pkgs = new ArrayList<>();
                    JSONArray pkgArr = item.optJSONArray("packages");
                    if (pkgArr != null) {
                        Set<String> seen = new HashSet<>();
                        for (int j = 0; j < pkgArr.length(); j++) {
                            String pkg = pkgArr.optString(j, "").trim();
                            if (Apps.validPackage(pkg) && seen.add(pkg)) pkgs.add(pkg);
                        }
                    }
                    profiles.add(new ProfileBlueprint(name, account, pkgs));
                }
            }
            return new BackupPlan(settings, accounts, profiles);
        } catch (JSONException error) {
            throw new IllegalArgumentException("Invalid JSON: " + error.getMessage(), error);
        }
    }

    static int applySettings(Context context, BackupPlan plan) {
        int applied = 0;
        JSONObject settings = plan.settings;
        if (settings != null) {
            if (settings.has("home_app_list_mode")) {
                String mode = settings.optString("home_app_list_mode", "");
                if (Settings.HOME_MODE_UNIFIED.equals(mode)
                        || Settings.HOME_MODE_TABS.equals(mode)
                        || Settings.HOME_MODE_CLASSIC.equals(mode)) {
                    Settings.homeMode(context, mode);
                    applied++;
                }
            }
            if (settings.has("profiles_by_app")) {
                Settings.profilesByApp(context, settings.optBoolean("profiles_by_app", false));
                applied++;
            }
            if (settings.has("default_profile_name")) {
                String name = settings.optString("default_profile_name", "");
                try {
                    ProfileRename.validate(name);
                    Settings.defaultProfileName(context, name);
                    applied++;
                } catch (IllegalArgumentException ignored) { }
            }
            if (settings.has("picker_default_filter")) {
                String filter = settings.optString("picker_default_filter", "");
                if (Settings.PICKER_FILTER_USER.equals(filter)
                        || Settings.PICKER_FILTER_ALL.equals(filter)
                        || Settings.PICKER_FILTER_REMEMBER.equals(filter)) {
                    Settings.pickerDefaultFilter(context, filter);
                    applied++;
                }
            }
            if (settings.has("preload_picker_apps")) {
                boolean preload = settings.optBoolean("preload_picker_apps", false);
                Settings.preloadPickerApps(context, preload);
                if (preload) AddClone.preloadAsync(context);
                else AddClone.clearPreload();
                applied++;
            }
            if (settings.has("system_apps")) {
                Settings.systemApps(context, settings.optBoolean("system_apps", false));
                applied++;
            }
            if (settings.has("prefix")) {
                Settings.prefix(context, settings.optBoolean("prefix", false));
                applied++;
            }
            if (settings.has("format")) {
                Settings.format(context, settings.optString("format", Labels.DEFAULT_FORMAT));
                applied++;
            }
            if (settings.has("auto_pin")) {
                Settings.autoPin(context, settings.optBoolean("auto_pin", false));
                applied++;
            }
            if (settings.has("confirm_toggles")) {
                Settings.confirmToggles(context, settings.optBoolean("confirm_toggles", false));
                applied++;
            }
            if (settings.has("clone_private_dns")) {
                boolean enabled = settings.optBoolean("clone_private_dns", false);
                Settings.clonePrivateDns(context, enabled);
                CloneNetwork.applyPrivateDnsAsync(enabled);
                applied++;
            }
            if (settings.has("after_reboot")) {
                String bootMode = settings.optString("after_reboot", "");
                if (Arrays.asList(BootPolicy.VALUES).contains(bootMode)) {
                    try {
                        BootPolicy.get(context).save(bootMode);
                        applied++;
                    } catch (RuntimeException ignored) { }
                }
            }
        }
        if (plan.profiles.isEmpty()) {
            for (Map.Entry<String, String> entry : plan.profileAccounts.entrySet()) {
                try {
                    long serial = Long.parseLong(entry.getKey());
                    if (serial > 0) {
                        Settings.profileAccount(context, serial, entry.getValue());
                        applied++;
                    }
                } catch (NumberFormatException ignored) { }
            }
        }
        if (applied == 0 && plan.profiles.isEmpty()) {
            throw new IllegalArgumentException("No valid App Clone settings or profiles found");
        }
        return applied;
    }

    /** Convenience method for settings-only import (used in tests and simple restores). */
    static int importJson(Context context, String raw) {
        return applySettings(context, parse(raw));
    }

    /** Recreates missing profiles from blueprints, syncs account labels, and installs available apps. */
    static RestoreResult restoreProfiles(Context context, List<ProfileBlueprint> blueprints, Consumer<String> onProgress) {
        RestoreResult result = new RestoreResult();
        if (blueprints == null || blueprints.isEmpty()) return result;

        Map<String, java.util.ArrayDeque<Clones.Clone>> existingByName = new HashMap<>();
        for (Clones.Clone clone : Clones.list()) {
            existingByName.computeIfAbsent(clone.name, k -> new java.util.ArrayDeque<>()).addLast(clone);
        }

        PackageManager pm = context.getPackageManager();
        for (int i = 0; i < blueprints.size(); i++) {
            ProfileBlueprint bp = blueprints.get(i);
            if (onProgress != null) {
                onProgress.accept(context.getString(R.string.importing_profile_progress, i + 1, blueprints.size(), bp.name));
            }
            int userId;
            java.util.ArrayDeque<Clones.Clone> queue = existingByName.get(bp.name);
            Clones.Clone existing = queue == null ? null : queue.pollFirst();
            if (existing != null) {
                userId = existing.id;
                result.profilesReused++;
            } else {
                userId = Clones.create(bp.name);
                if (userId < 0) {
                    result.errors++;
                    continue;
                }
                result.profilesCreated++;
            }
            long serial;
            try {
                serial = Inventory.serial(context, userId);
            } catch (RuntimeException error) {
                result.errors++;
                continue;
            }
            if (!bp.account.isEmpty()) {
                Settings.profileAccount(context, serial, bp.account);
            }
            Set<String> alreadyInstalled;
            try {
                alreadyInstalled = Apps.packages(userId, "", Shell::root);
            } catch (RuntimeException error) {
                alreadyInstalled = Collections.emptySet();
            }
            for (String pkg : bp.packages) {
                if (alreadyInstalled.contains(pkg)) continue;
                try {
                    pm.getPackageInfo(pkg, 0);
                } catch (PackageManager.NameNotFoundException notInstalledOnOwner) {
                    result.appsSkippedMissing++;
                    continue;
                }
                Shell.Result install = Apps.change(userId, serial, pkg, Apps.Action.INSTALL);
                if (install.ok()) result.appsInstalled++;
                else result.errors++;
            }
        }
        CloneApplication.inventory(context).invalidate();
        return result;
    }

    private SettingsBackup() { }
}
