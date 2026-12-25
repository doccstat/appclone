package com.lixingchi.appclone;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.tabs.TabLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static com.lixingchi.appclone.ScreenTestSupport.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-w360dp-h640dp")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.LEGACY)
@org.robolectric.annotation.SQLiteMode(org.robolectric.annotation.SQLiteMode.Mode.LEGACY)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
public final class PickerAndBatchTest {

    private Inventory sampleInventory() {
        Inventory.Profile p1 = new Inventory.Profile(
                new Clones.Clone(11, "Personal", "flags=PROFILE (parentId=0) (running)"),
                41, new HashSet<>(Arrays.asList("com.chat", "com.mail")), Collections.singleton("com.mail"));
        Inventory.Profile p2 = new Inventory.Profile(
                new Clones.Clone(12, "EmptyBox", "flags=PROFILE (parentId=0)"),
                42, Collections.emptySet(), Collections.emptySet());
        Inventory.Entry chat = new Inventory.Entry(new Apps.App("Chat", "com.chat", ".Main"), false);
        chat.profiles.add(p1);
        Inventory.Entry mail = new Inventory.Entry(new Apps.App("Mail", "com.mail", ".Main"), false);
        mail.profiles.add(p1);
        return new Inventory(Arrays.asList(p1, p2), Arrays.asList(chat, mail));
    }

    @Test public void multiSelectPickerShowsIconsSystemBadgesFiltersAndRetainsSelection() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).create();
        MainActivity activity = controller.get();
        Settings.systemApps(activity, false);
        List<AddClone.PickItem> items = Arrays.asList(
                new AddClone.PickItem(new Apps.App("Chat", "com.chat", ""), false, new ColorDrawable(Color.GREEN)),
                new AddClone.PickItem(new Apps.App("Mail", "com.mail", ""), false, new ColorDrawable(Color.RED)),
                new AddClone.PickItem(new Apps.App("System UI", "com.android.systemui", ""), true, new ColorDrawable(Color.GRAY))
        );
        List<Apps.App> picked = new ArrayList<>();
        AddClone.picker(activity, items, null, Collections.emptySet(), picked::addAll);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();

        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        RecyclerView list = dialog.findViewById(R.id.picker_list);
        assertNotNull(list);
        list.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(activity, 320), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Ui.dp(activity, 320), View.MeasureSpec.EXACTLY));
        list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());

        // Default User filter shows 2 user apps; onPicked callback allows confirming 0 starter apps
        assertEquals(2, list.getAdapter().getItemCount());
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        assertTrue(positive.isEnabled());

        // Select first user app
        list.getChildAt(0).performClick();
        assertTrue(positive.isEnabled());

        // Switch to System filter chip (index 1)
        ChipGroup chips = find(dialog.getWindow().getDecorView(), ChipGroup.class);
        ((Chip) chips.getChildAt(1)).performClick();
        assertEquals(1, list.getAdapter().getItemCount());
        list.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(activity, 320), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Ui.dp(activity, 320), View.MeasureSpec.EXACTLY));
        list.layout(0, 0, list.getMeasuredWidth(), list.getMeasuredHeight());
        View sysRow = list.getChildAt(0);
        assertEquals(View.VISIBLE, sysRow.findViewById(R.id.row_badge).getVisibility());

        // Select system app too -> total 2 selected across filters
        sysRow.performClick();
        positive.performClick();
        assertEquals(2, picked.size());
        assertEquals("com.chat", picked.get(0).pkg);
        assertEquals("com.android.systemui", picked.get(1).pkg);
        controller.destroy();
    }

    @Test public void profilesLayoutSwitchesBetweenFlatAndByAppAndPersistsInSettings() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).create();
        MainActivity activity = controller.get();
        Settings.profilesByApp(activity, false);
        activity.inventory = sampleInventory();
        activity.render();

        TabLayout tabs = find(activity.getWindow().getDecorView(), TabLayout.class);
        tabs.getTabAt(1).select();

        // Flat layout: header + 2 profile rows = 3 items
        assertEquals(3, activity.body.getAdapter().getItemCount());

        // Switch to By app layout
        ChipGroup layoutBar = activity.body.header.findViewById(R.id.profiles_layout_bar);
        assertNotNull(layoutBar);
        ((Chip) layoutBar.getChildAt(1)).performClick();
        assertTrue(Settings.profilesByApp(activity));

        // By app layout: header + Chat header + Personal + Mail header + Personal + Empty header + EmptyBox = 7 items
        assertEquals(7, activity.body.getAdapter().getItemCount());

        // Collapse Chat group header (position 1) -> drops 1 child row = 6 items
        View chatHeader = row(activity.body, 1);
        ((android.view.ViewGroup) chatHeader).getChildAt(0).performClick();
        assertEquals(6, activity.body.getAdapter().getItemCount());
        controller.destroy();
    }

    @Test public void inlineTogglesAndMultiSelectActionModeWorkOnMainScreen() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).create();
        MainActivity activity = controller.get();
        activity.inventory = sampleInventory();
        activity.render();

        // Row 2 is Chat -> Personal (enabled), Row 4 is Mail -> Personal (disabled)
        MaterialSwitch chatSwitch = row(activity.body, 2).findViewById(R.id.row_toggle);
        assertNotNull(chatSwitch);
        assertTrue(chatSwitch.isChecked());

        MaterialSwitch mailSwitch = row(activity.body, 4).findViewById(R.id.row_toggle);
        assertNotNull(mailSwitch);
        assertFalse(mailSwitch.isChecked());

        // Long-press row 2 to enter multi-select mode
        View instanceRow = row(activity.body, 2);
        ((android.view.ViewGroup) instanceRow).getChildAt(0).performLongClick();
        assertTrue(activity.body.isSelecting());
        assertEquals(1, activity.body.selectedCount());

        activity.body.clearSelection();
        assertFalse(activity.body.isSelecting());
        controller.destroy();
    }

    @Test public void settingsPersistsNewPreferencesAndDefaultProfileName() {
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).create();
        SettingsActivity activity = controller.get();
        assertFalse(Settings.profilesByApp(activity));
        assertFalse(Settings.confirmToggles(activity));
        assertEquals("Clone Profile", Settings.defaultProfileName(activity));

        Settings.profilesByApp(activity, true);
        Settings.confirmToggles(activity, true);
        Settings.defaultProfileName(activity, "Work");

        assertTrue(Settings.profilesByApp(activity));
        assertTrue(Settings.confirmToggles(activity));
        assertEquals("Work", Settings.defaultProfileName(activity));
        controller.destroy();
    }

    @Test public void settingsBackupRoundTripsPreferencesAndProfileAccountLabels() {
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).create();
        SettingsActivity activity = controller.get();
        Settings.homeMode(activity, Settings.HOME_MODE_TABS);
        Settings.profilesByApp(activity, true);
        Settings.defaultProfileName(activity, "Work");
        Settings.pickerDefaultFilter(activity, Settings.PICKER_FILTER_REMEMBER);
        Settings.preloadPickerApps(activity, true);
        Settings.prefix(activity, true);
        Settings.format(activity, "{name} ({clone})");
        Settings.confirmToggles(activity, true);
        Settings.profileAccount(activity, 100L, "work@example.com");
        Settings.profileAccount(activity, 200L, "@alt_handle");

        String json = SettingsBackup.exportJson(activity);

        // Reset to different values before importing
        Settings.homeMode(activity, Settings.HOME_MODE_CLASSIC);
        Settings.profilesByApp(activity, false);
        Settings.defaultProfileName(activity, "Other");
        Settings.profileAccount(activity, 100L, "");
        Settings.profileAccount(activity, 200L, "");

        int count = SettingsBackup.importJson(activity, json);
        assertTrue(count >= 10);
        assertEquals(Settings.HOME_MODE_TABS, Settings.homeMode(activity));
        assertTrue(Settings.profilesByApp(activity));
        assertEquals("Work", Settings.defaultProfileName(activity));
        assertEquals(Settings.PICKER_FILTER_REMEMBER, Settings.pickerDefaultFilter(activity));
        assertTrue(Settings.preloadPickerApps(activity));
        assertTrue(Settings.prefix(activity));
        assertEquals("{name} ({clone})", Settings.format(activity));
        assertTrue(Settings.confirmToggles(activity));
        assertEquals("work@example.com", Settings.profileAccount(activity, 100L));
        assertEquals("@alt_handle", Settings.profileAccount(activity, 200L));

        boolean rejected = false;
        try { SettingsBackup.importJson(activity, "{not json}"); }
        catch (IllegalArgumentException expected) { rejected = true; }
        assertTrue(rejected);

        // Verify v2 profile blueprint export excludes system packages and preserves account labels
        Inventory inv = sampleInventory();
        Settings.profileAccount(activity, 41L, "personal@example.com");
        String fullJson = SettingsBackup.exportJson(activity, inv);
        SettingsBackup.BackupPlan plan = SettingsBackup.parse(fullJson);
        assertEquals(2, plan.profiles.size());
        assertEquals("Personal", plan.profiles.get(0).name);
        assertEquals("personal@example.com", plan.profiles.get(0).account);
        assertEquals(Arrays.asList("com.chat", "com.mail"), plan.profiles.get(0).packages);
        assertEquals("EmptyBox", plan.profiles.get(1).name);
        assertEquals(Collections.emptyList(), plan.profiles.get(1).packages);
        controller.destroy();
    }

    @Test public void perAppProfilePlansResolveIndependentlyAndAvoidCollisions() {
        List<Apps.App> apps = Arrays.asList(
                new Apps.App("Chat", "com.chat", ""),
                new Apps.App("Mail", "com.mail", ""));
        List<List<String>> resolved = AddClone.resolvePerAppNames(
                Arrays.asList("Work", "Work"),
                Arrays.asList(2, 1),
                Arrays.asList(true, true),
                Arrays.asList(true, false),
                apps,
                Collections.singletonList(new Clones.Clone(10, "Work-1", "")));
        assertEquals(Arrays.asList("Chat (Work-1)", "Chat (Work-2)"), resolved.get(0));
        assertEquals(Collections.singletonList("Work-2"), resolved.get(1));
    }

    @Test public void cloneNetworkBypassCommandCoversCloneUidRangesOnly() {
        CloneNetwork.setAutoPrivateDns(false);
        assertEquals("", CloneNetwork.bypassCommand(Collections.emptyList()));
        assertEquals("", CloneNetwork.bypassCommand(Arrays.asList(0, -1)));
        String cmd = CloneNetwork.bypassCommand(Arrays.asList(14, 12, 13, 12, 0));
        assertTrue(cmd.contains("iptables ip6tables"));
        assertTrue(cmd.contains("nat filter mangle"));
        assertTrue(cmd.contains("ADGUARD_OUTPUT"));
        assertTrue(cmd.contains("1200000-1299999 1300000-1399999 1400000-1499999"));
        assertFalse(cmd.contains("private_dns_mode hostname"));
        assertTrue(cmd.contains(CloneNetwork.MANAGED_DNS_KEY));
        assertFalse(cmd.contains("0-99999"));

        String dotCmd = CloneNetwork.bypassCommand(Arrays.asList(12), true);
        assertTrue(dotCmd.contains("private_dns_mode hostname"));
        assertTrue(dotCmd.contains(CloneNetwork.ADGUARD_DOT_HOST));
        assertTrue(dotCmd.contains(CloneNetwork.DEFAULT_DOT_HOST));
        assertTrue(dotCmd.contains("\"opportunistic\""));
        assertTrue(dotCmd.contains("settings put global " + CloneNetwork.MANAGED_DNS_KEY));

        String restoreCmd = CloneNetwork.privateDnsCommand(false);
        assertTrue(restoreCmd.contains("private_dns_mode opportunistic"));
        assertTrue(restoreCmd.contains("settings get global " + CloneNetwork.MANAGED_DNS_KEY));
        assertTrue(restoreCmd.contains("settings delete global " + CloneNetwork.MANAGED_DNS_KEY));
    }

    @Test public void shellDispatchSupportsAutoRootAndShizukuFallback() {
        Shell.Result suOk = new Shell.Result(0, "from-su");
        Shell.Result shizukuOk = new Shell.Result(0, "from-shizuku");

        // Auto mode with root available -> uses su
        Shell.Result r1 = Shell.dispatch("cmd user list", Shell.MODE_AUTO,
                () -> true, c -> suOk, c -> shizukuOk, () -> true, () -> true, () -> 2000);
        assertEquals("from-su", r1.out);
        assertEquals(Shell.BACKEND_ROOT, Shell.activeBackend());
        assertFalse(Shell.isShizukuAdbMode());

        // Auto mode without root, Shizuku granted (ADB uid 2000) -> falls back to Shizuku
        Shell.Result r2 = Shell.dispatch("cmd user list", Shell.MODE_AUTO,
                () -> false, c -> suOk, c -> shizukuOk, () -> true, () -> true, () -> 2000);
        assertEquals("from-shizuku", r2.out);
        assertEquals(Shell.BACKEND_SHIZUKU_ADB, Shell.activeBackend());
        assertTrue(Shell.isShizukuAdbMode());

        // Auto mode without root, Shizuku running but not yet granted -> prompts for permission
        Shell.Result r3 = Shell.dispatch("cmd user list", Shell.MODE_AUTO,
                () -> false, c -> suOk, c -> shizukuOk, () -> true, () -> false, () -> 2000);
        assertFalse(r3.ok());
        assertTrue(r3.out.contains("Grant Shizuku"));

        // Auto mode with neither root nor Shizuku -> clear guidance
        Shell.Result r4 = Shell.dispatch("cmd user list", Shell.MODE_AUTO,
                () -> false, c -> suOk, c -> shizukuOk, () -> false, () -> false, () -> -1);
        assertFalse(r4.ok());
        assertTrue(r4.out.contains("Root or Shizuku"));

        // Forced Shizuku mode (uid 0) -> uses Shizuku even if root probe would succeed
        Shell.Result r5 = Shell.dispatch("cmd user list", Shell.MODE_SHIZUKU,
                () -> true, c -> suOk, c -> shizukuOk, () -> true, () -> true, () -> 0);
        assertEquals("from-shizuku", r5.out);
        assertEquals(Shell.BACKEND_SHIZUKU_ROOT, Shell.activeBackend());
        assertFalse(Shell.isShizukuAdbMode());
    }

    @Test public void settingsBackupPreservesProfileNameSpacesAndProtectsExistingAccountLabels() throws Exception {
        android.app.Application app = org.robolectric.RuntimeEnvironment.getApplication();
        Settings.profileAccount(app, 77L, "Existing Account");
        String json = "{\"version\":2,\"settings\":{\"home_mode\":\"tabs\"},"
                + "\"profile_accounts\":{\"77\":\"Source Device Account\"},"
                + "\"profiles\":[{\"name\":\" Work \",\"account\":\"Work Acct\",\"packages\":[\"com.chat\"]}]}";
        SettingsBackup.BackupPlan plan = SettingsBackup.parse(json);
        assertEquals(1, plan.profiles.size());
        assertEquals(" Work ", plan.profiles.get(0).name);
        SettingsBackup.applySettings(app, plan);
        assertEquals("Existing Account", Settings.profileAccount(app, 77L));
    }
}
