package com.lixingchi.appclone;

import android.content.Intent;
import android.view.View;
import androidx.appcompat.widget.PopupMenu;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;

/** The same explicitly profile-scoped actions in both navigation directions. */
final class AppControls {
    static void bind(InventoryActivity activity, Inventory.Entry entry, Inventory.Profile profile,
                     View open, MaterialSwitch toggle, View more) {
        boolean disabled = profile.disabled.contains(entry.app.pkg);
        open.setContentDescription(activity.getString(R.string.open_in_profile, Ui.bidi(activity, entry.app.label), Inventory.location(activity, profile)));
        open.setEnabled(!disabled);
        open.setAlpha(open.isEnabled() ? 1f : 0.38f);
        open.setOnClickListener(v -> activity.startActivity(new Intent(activity, LaunchActivity.class)
                .putExtra(LaunchActivity.EXTRA_USER, profile.clone.id)
                .putExtra(LaunchActivity.EXTRA_SERIAL, profile.serial)
                .putExtra(LaunchActivity.EXTRA_PKG, entry.app.pkg)
                .putExtra(LaunchActivity.EXTRA_ACTIVITY, entry.app.activity)
                .putExtra(LaunchActivity.EXTRA_LABEL, entry.app.label)));
        if (toggle != null) {
            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(!disabled);
            toggle.setContentDescription(activity.getString(R.string.toggle_app_enabled,
                    Ui.bidi(activity, entry.app.label), Inventory.location(activity, profile)));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                if (entry.system || Settings.confirmToggles(activity)) {
                    button.setChecked(!checked);
                    confirm(activity, entry, profile, checked ? Apps.Action.ENABLE : Apps.Action.DISABLE);
                } else {
                    quickToggleApp(activity, entry, profile, checked);
                }
            });
        }
        more.setContentDescription(activity.getString(R.string.app_actions_in_profile, Ui.bidi(activity, entry.app.label), Inventory.location(activity, profile)));
        more.setTooltipText(activity.getString(R.string.app_actions));
        more.setOnClickListener(v -> menu(activity, entry, profile, more).show());
    }

    static void quickToggleApp(InventoryActivity activity, Inventory.Entry entry, Inventory.Profile profile, boolean enable) {
        Apps.Action action = enable ? Apps.Action.ENABLE : Apps.Action.DISABLE;
        String progressTitle = activity.getString(R.string.action_progress,
                activity.getString(enable ? R.string.enable_app : R.string.disable_app));
        activity.work(progressTitle,
                () -> Apps.change(profile.clone.id, profile.serial, entry.app.pkg, action),
                () -> {
                    String msg = activity.getString(enable ? R.string.enabled_in_profile : R.string.disabled_in_profile,
                            Ui.bidi(activity, entry.app.label), Ui.bidi(activity, profile.clone.name));
                    Snackbar.make(activity.body, msg, Snackbar.LENGTH_LONG)
                            .setAction(R.string.undo, v -> {
                                Apps.Action undo = enable ? Apps.Action.DISABLE : Apps.Action.ENABLE;
                                String undoTitle = activity.getString(R.string.action_progress,
                                        activity.getString(enable ? R.string.disable_app : R.string.enable_app));
                                activity.work(undoTitle, () -> Apps.change(profile.clone.id, profile.serial, entry.app.pkg, undo), null);
                            }).show();
                });
    }

    static void bindProfileToggle(InventoryActivity activity, Inventory.Profile profile, MaterialSwitch toggle) {
        toggle.setOnCheckedChangeListener(null);
        toggle.setChecked(profile.clone.running);
        toggle.setContentDescription(activity.getString(R.string.toggle_profile_running, Inventory.location(activity, profile)));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (!checked && Settings.confirmToggles(activity)) {
                button.setChecked(true);
                power(activity, profile);
            } else {
                quickToggleProfile(activity, profile, checked);
            }
        });
    }

    static void quickToggleProfile(InventoryActivity activity, Inventory.Profile profile, boolean start) {
        activity.work(activity.getString(start ? R.string.starting_profile : R.string.stopping_profile), () -> {
            synchronized (Clones.class) {
                Shell.Result checked = Clones.verify(profile.clone.id, profile.serial, Shell::root);
                return checked.ok() ? Clones.setRunning(profile.clone.id, start) : checked;
            }
        }, () -> {
            String msg = activity.getString(start ? R.string.started_profile_toast : R.string.stopped_profile_toast,
                    Inventory.location(activity, profile));
            Snackbar.make(activity.body, msg, Snackbar.LENGTH_LONG)
                    .setAction(R.string.undo, v -> quickToggleProfile(activity, profile, !start)).show();
        });
    }

    static PopupMenu menu(InventoryActivity activity, Inventory.Entry entry, Inventory.Profile profile, View anchor) {
        PopupMenu menu = new PopupMenu(activity, anchor);
        boolean disabled = profile.disabled.contains(entry.app.pkg);
        menu.getMenu().add(0, 1, 0, disabled ? R.string.enable_app : R.string.disable_app_freeze);
        menu.getMenu().add(0, 2, 1, R.string.manifest_default_state);
        menu.getMenu().add(0, 3, 2, R.string.force_stop_app);
        menu.getMenu().add(0, 4, 3, R.string.pin_shortcut);
        menu.getMenu().add(0, 6, 4, R.string.background_activity);
        menu.getMenu().add(0, 10, 5, R.string.app_info);
        menu.getMenu().add(0, 7, 6, R.string.rename_profile);
        menu.getMenu().add(0, 8, 7, R.string.view_profile);
        menu.getMenu().add(0, 5, 8, R.string.remove_from_profile_menu);
        menu.getMenu().add(0, 9, 9, R.string.delete_profile_menu);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 7) { ProfileControls.rename(activity, profile); return true; }
            if (item.getItemId() == 8) { ProfileControls.open(activity, profile); return true; }
            if (item.getItemId() == 9) { ProfileControls.remove(activity, profile, null); return true; }
            if (item.getItemId() == 10) { openAppInfo(activity, entry, profile); return true; }
            if (item.getItemId() == 6) { BackgroundControls.open(activity, entry, profile); return true; }
            if (item.getItemId() == 4) {
                Shortcuts.pin(activity, new CloneApps.Target(profile.clone.id, profile.clone.name, entry.app, profile.serial));
                return true;
            }
            Apps.Action action;
            switch (item.getItemId()) {
                case 1: action = disabled ? Apps.Action.ENABLE : Apps.Action.DISABLE; break;
                case 2: action = Apps.Action.DEFAULT; break;
                case 3: action = Apps.Action.FORCE_STOP; break;
                case 5: action = Apps.Action.REMOVE; break;
                default: return false;
            }
            confirm(activity, entry, profile, action);
            return true;
        });
        return menu;
    }

    static void openAppInfo(InventoryActivity activity, Inventory.Entry entry, Inventory.Profile profile) {
        android.content.pm.LauncherApps launcher = activity.getSystemService(android.content.pm.LauncherApps.class);
        android.os.UserHandle user = CloneApps.userHandle(profile.clone.id);
        if (launcher != null && user != null) {
            try {
                java.util.List<android.content.pm.LauncherActivityInfo> list = launcher.getActivityList(entry.app.pkg, user);
                android.content.ComponentName component = !list.isEmpty() ? list.get(0).getComponentName()
                        : (!entry.app.activity.isEmpty() ? new android.content.ComponentName(entry.app.pkg, entry.app.activity) : null);
                if (component != null) {
                    launcher.startAppDetailsActivity(component, user, null, null);
                    return;
                }
            } catch (RuntimeException ignored) { }
        }
        activity.work(activity.getString(R.string.opening_app_info), () -> {
            synchronized (Clones.class) {
                Shell.Result checked = Clones.verify(profile.clone.id, profile.serial, Shell::root);
                if (!checked.ok()) return checked;
                return Shell.root("am start --user " + profile.clone.id
                        + " -a android.settings.APPLICATION_DETAILS_SETTINGS -d "
                        + Clones.quote("package:" + entry.app.pkg));
            }
        }, null, false);
    }

    static void confirm(InventoryActivity activity, Inventory.Entry entry, Inventory.Profile profile, Apps.Action action) {
        int titleRes;
        int detailRes;
        switch (action) {
            case DISABLE:
                titleRes = R.string.disable_app;
                detailRes = R.string.disable_app_help;
                break;
            case ENABLE:
                titleRes = R.string.enable_app;
                detailRes = R.string.enable_app_help;
                break;
            case DEFAULT:
                titleRes = R.string.manifest_default;
                detailRes = R.string.manifest_default_help;
                break;
            case FORCE_STOP:
                titleRes = R.string.force_stop_app;
                detailRes = R.string.force_stop_help;
                break;
            default:
                titleRes = R.string.remove_clone_app;
                detailRes = R.string.remove_clone_app_help;
        }
        String title = activity.getString(titleRes);
        String detail = activity.getString(detailRes);
        new MaterialAlertDialogBuilder(activity).setTitle(activity.getString(R.string.confirm_action, title))
                .setMessage(activity.getString(R.string.app_action_message, Ui.bidi(activity, entry.app.label), Inventory.location(activity, profile),
                        entry.system ? activity.getString(R.string.system_app_warning, detail) : detail))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(title, (dialog, which) -> activity.work(activity.getString(R.string.action_progress, title),
                        () -> Apps.change(profile.clone.id, profile.serial, entry.app.pkg, action), null)).show();
    }

    static void power(InventoryActivity activity, Inventory.Profile profile) {
        boolean running = profile.clone.running;
        Runnable change = () -> activity.work(activity.getString(running ? R.string.stopping_profile : R.string.starting_profile), () -> {
            synchronized (Clones.class) {
                Shell.Result checked = Clones.verify(profile.clone.id, profile.serial, Shell::root);
                return checked.ok() ? Clones.setRunning(profile.clone.id, !running) : checked;
            }
        }, null);
        if (!running) { change.run(); return; }
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.stop_profile_question)
                .setMessage(activity.getString(R.string.stop_profile_message, Inventory.location(activity, profile)))
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.stop, (dialog, which) -> change.run()).show();
    }

    static void batchApps(InventoryActivity activity, java.util.List<InventoryList.Item> selected,
                          Apps.Action action, Runnable onDone) {
        if (selected.isEmpty()) return;
        Runnable run = () -> activity.work(
                activity.getString(R.string.action_progress, activity.getString(
                        action == Apps.Action.DISABLE ? R.string.disable_app
                                : action == Apps.Action.ENABLE ? R.string.enable_app : R.string.remove_clone_app)),
                () -> {
                    int done = 0;
                    for (InventoryList.Item item : selected) {
                        if (item.entry == null || item.profile == null) continue;
                        Shell.Result res = Apps.change(item.profile.clone.id, item.profile.serial, item.entry.app.pkg, action);
                        if (!res.ok()) return res;
                        done++;
                    }
                    return new Shell.Result(0, Integer.toString(done));
                }, () -> {
                    if (onDone != null) onDone.run();
                    Snackbar.make(activity.body, activity.getString(R.string.batch_done, selected.size(), selected.size()),
                            Snackbar.LENGTH_SHORT).show();
                });
        boolean hasSystem = false;
        for (InventoryList.Item item : selected) if (item.entry != null && item.entry.system) { hasSystem = true; break; }
        if (action == Apps.Action.REMOVE) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.batch_remove)
                    .setMessage(activity.getString(R.string.batch_remove_confirm, selected.size()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.batch_remove, (d, w) -> run.run()).show();
        } else if (hasSystem || Settings.confirmToggles(activity)) {
            int titleRes = action == Apps.Action.DISABLE ? R.string.batch_disable : R.string.batch_enable;
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(activity.getString(R.string.confirm_action, activity.getString(titleRes)))
                    .setMessage(activity.getString(R.string.selected_count, selected.size()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(titleRes, (d, w) -> run.run()).show();
        } else {
            run.run();
        }
    }

    static void batchProfiles(InventoryActivity activity, java.util.List<InventoryList.Item> selected,
                              boolean start, Runnable onDone) {
        java.util.LinkedHashMap<Integer, Inventory.Profile> unique = new java.util.LinkedHashMap<>();
        for (InventoryList.Item item : selected) {
            if (item.profile != null) unique.put(item.profile.clone.id, item.profile);
        }
        if (unique.isEmpty()) return;
        Runnable run = () -> activity.work(
                activity.getString(start ? R.string.starting_profile : R.string.stopping_profile),
                () -> {
                    for (Inventory.Profile profile : unique.values()) {
                        synchronized (Clones.class) {
                            Shell.Result checked = Clones.verify(profile.clone.id, profile.serial, Shell::root);
                            if (!checked.ok()) return checked;
                            Shell.Result changed = Clones.setRunning(profile.clone.id, start);
                            if (!changed.ok()) return changed;
                        }
                    }
                    return new Shell.Result(0, "");
                }, () -> {
                    if (onDone != null) onDone.run();
                    Snackbar.make(activity.body, activity.getString(R.string.batch_done, unique.size(), unique.size()),
                            Snackbar.LENGTH_SHORT).show();
                });
        if (!start && Settings.confirmToggles(activity)) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.batch_stop_profiles)
                    .setMessage(activity.getString(R.string.selected_count, unique.size()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.stop, (d, w) -> run.run()).show();
        } else {
            run.run();
        }
    }

    static void batchDeleteProfiles(InventoryActivity activity, java.util.List<InventoryList.Item> selected,
                                    Runnable onDone) {
        java.util.LinkedHashMap<Integer, Inventory.Profile> unique = new java.util.LinkedHashMap<>();
        for (InventoryList.Item item : selected) {
            if (item.profile != null) unique.put(item.profile.clone.id, item.profile);
        }
        if (unique.isEmpty()) return;
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.batch_delete_profiles)
                .setMessage(activity.getString(R.string.batch_delete_profiles_confirm, unique.size()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> activity.work(
                        activity.getString(R.string.deleting_profiles),
                        () -> {
                            for (Inventory.Profile profile : unique.values()) {
                                Shell.Result result = Clones.remove(profile.clone.id, profile.serial);
                                if (!result.ok()) {
                                    return new Shell.Result(-1, activity.getString(
                                            R.string.delete_batch_failed, Inventory.location(activity, profile), result.out));
                                }
                            }
                            return new Shell.Result(0, "");
                        }, () -> {
                            if (onDone != null) onDone.run();
                            Snackbar.make(activity.body, activity.getString(R.string.batch_done, unique.size(), unique.size()),
                                    Snackbar.LENGTH_SHORT).show();
                        })).show();
    }
}
