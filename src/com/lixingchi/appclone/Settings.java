package com.lixingchi.appclone;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferences for shortcut labels and automation. */
final class Settings {
    private static final String NAME = "shortcuts";
    private static final String PREFIX = "prefix";
    private static final String FORMAT = "format";
    private static final String AUTO_PIN = "auto_pin";
    private static final String PROFILES_BY_APP = "profiles_by_app";
    private static final String CONFIRM_TOGGLES = "confirm_toggles";
    private static final String DEFAULT_PROFILE_NAME = "default_profile_name";
    private static final String PICKER_DEFAULT_FILTER = "picker_default_filter";
    private static final String PICKER_LAST_FILTER = "picker_last_filter";
    private static final String PRELOAD_PICKER_APPS = "preload_picker_apps";
    private static final String SETUP_DONE = "setup_done";
    private static final String SHORTCUT_TIP_SHOWN = "shortcut_tip_shown";
    private static final String HOME_MODE = "home_app_list_mode";
    private static final String PRIVILEGE_MODE = "privilege_mode";
    private static final String CLONE_PRIVATE_DNS = "clone_private_dns";
    private static final String PROFILE_ACCOUNT_PREFIX = "profile_account:";
    static final String HOME_MODE_UNIFIED = "unified";
    static final String HOME_MODE_TABS = "tabs";
    static final String HOME_MODE_CLASSIC = "classic";

    static final String PICKER_FILTER_USER = "user";
    static final String PICKER_FILTER_ALL = "all";
    static final String PICKER_FILTER_REMEMBER = "remember";

    static boolean systemApps(Context context) { return get(context).getBoolean("system_apps", false); }
    static void systemApps(Context context, boolean show) { get(context).edit().putBoolean("system_apps", show).apply(); }

    static String pickerDefaultFilter(Context context) {
        return get(context).getString(PICKER_DEFAULT_FILTER, PICKER_FILTER_USER);
    }
    static void pickerDefaultFilter(Context context, String value) {
        get(context).edit().putString(PICKER_DEFAULT_FILTER, value).apply();
    }

    static int pickerLastFilter(Context context) {
        return get(context).getInt(PICKER_LAST_FILTER, 0);
    }
    static void pickerLastFilter(Context context, int value) {
        get(context).edit().putInt(PICKER_LAST_FILTER, value).apply();
    }

    static boolean preloadPickerApps(Context context) {
        return get(context).getBoolean(PRELOAD_PICKER_APPS, false);
    }
    static void preloadPickerApps(Context context, boolean value) {
        get(context).edit().putBoolean(PRELOAD_PICKER_APPS, value).apply();
    }

    static boolean setupDone(Context context) {
        return get(context).getBoolean(SETUP_DONE, false);
    }
    static void setupDone(Context context, boolean value) {
        get(context).edit().putBoolean(SETUP_DONE, value).apply();
    }

    static boolean shortcutTipShown(Context context) {
        return get(context).getBoolean(SHORTCUT_TIP_SHOWN, false);
    }
    static void shortcutTipShown(Context context, boolean value) {
        get(context).edit().putBoolean(SHORTCUT_TIP_SHOWN, value).apply();
    }

    static boolean profilesByApp(Context context) { return get(context).getBoolean(PROFILES_BY_APP, false); }
    static void profilesByApp(Context context, boolean value) { get(context).edit().putBoolean(PROFILES_BY_APP, value).apply(); }

    static boolean confirmToggles(Context context) { return get(context).getBoolean(CONFIRM_TOGGLES, false); }
    static void confirmToggles(Context context, boolean value) { get(context).edit().putBoolean(CONFIRM_TOGGLES, value).apply(); }

    static String defaultProfileName(Context context) {
        String saved = get(context).getString(DEFAULT_PROFILE_NAME, null);
        return saved == null || saved.isEmpty() ? context.getString(R.string.default_profile_name) : saved;
    }

    static void defaultProfileName(Context context, String value) {
        get(context).edit().putString(DEFAULT_PROFILE_NAME, value).apply();
    }

    private static SharedPreferences get(Context context) {
        return context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static boolean prefix(Context context) {
        return get(context).getBoolean(PREFIX, false);
    }

    static void prefix(Context context, boolean value) {
        get(context).edit().putBoolean(PREFIX, value).apply();
    }

    static String format(Context context) {
        return get(context).getString(FORMAT, Labels.DEFAULT_FORMAT);
    }

    static void format(Context context, String value) {
        get(context).edit().putString(FORMAT, value).apply();
    }

    static boolean autoPin(Context context) {
        return get(context).getBoolean(AUTO_PIN, false);
    }

    static void autoPin(Context context, boolean value) {
        get(context).edit().putBoolean(AUTO_PIN, value).apply();
    }

    static String homeMode(Context context) {
        return get(context).getString(HOME_MODE, HOME_MODE_UNIFIED);
    }

    static void homeMode(Context context, String value) {
        get(context).edit().putString(HOME_MODE, value).apply();
    }

    static String privilegeMode(Context context) {
        return get(context).getString(PRIVILEGE_MODE, Shell.MODE_AUTO);
    }

    static void privilegeMode(Context context, String value) {
        get(context).edit().putString(PRIVILEGE_MODE, value).apply();
        Shell.setMode(value);
    }

    static boolean clonePrivateDns(Context context) {
        return get(context).getBoolean(CLONE_PRIVATE_DNS, false);
    }

    static void clonePrivateDns(Context context, boolean value) {
        get(context).edit().putBoolean(CLONE_PRIVATE_DNS, value).apply();
        CloneNetwork.setAutoPrivateDns(value);
    }

    static String profileAccount(Context context, long serial) {
        if (serial <= 0) return "";
        return get(context).getString(PROFILE_ACCOUNT_PREFIX + serial, "");
    }

    static void profileAccount(Context context, long serial, String value) {
        if (serial <= 0) return;
        String clean = value == null ? "" : value.trim();
        SharedPreferences.Editor editor = get(context).edit();
        if (clean.isEmpty()) editor.remove(PROFILE_ACCOUNT_PREFIX + serial);
        else editor.putString(PROFILE_ACCOUNT_PREFIX + serial, clean);
        editor.apply();
    }

    static java.util.Map<String, String> allProfileAccounts(Context context) {
        java.util.Map<String, String> result = new java.util.TreeMap<>();
        for (java.util.Map.Entry<String, ?> entry : get(context).getAll().entrySet()) {
            if (entry.getKey().startsWith(PROFILE_ACCOUNT_PREFIX) && entry.getValue() instanceof String) {
                String serial = entry.getKey().substring(PROFILE_ACCOUNT_PREFIX.length());
                String label = ((String) entry.getValue()).trim();
                if (!serial.isEmpty() && !label.isEmpty()) result.put(serial, label);
            }
        }
        return result;
    }

    private Settings() {}
}
