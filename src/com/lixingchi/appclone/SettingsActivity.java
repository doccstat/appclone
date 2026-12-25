package com.lixingchi.appclone;

import android.app.job.JobScheduler;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.radiobutton.MaterialRadioButton;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import rikka.shizuku.Shizuku;

/** Organized, card-grouped Settings with 1-tap inline chips for frequent choices. */
public final class SettingsActivity extends AppCompatActivity {
    private static final int REQUEST_EXPORT_SETTINGS = 101;
    private static final int REQUEST_IMPORT_SETTINGS = 102;

    private MaterialSwitch prefix, autoPinSwitch, confirmTogglesSwitch, preloadAppsSwitch, clonePrivateDnsSwitch;
    private EditText format;
    private TextView preview, languageSummary, bootSummary, defaultProfileSummary, privilegeStatus;
    private LinearLayout formatFields, homePreviewBox, profilesPreviewBox;
    private ChipGroup tokenRow, homeModeGroup, profilesLayoutGroup, pickerFilterGroup, privilegeModeGroup;
    private Chip homeUnifiedChip, homeTabsChip, homeClassicChip;
    private Chip layoutFlatChip, layoutByAppChip;
    private Chip filterUserChip, filterAllChip, filterRememberChip;
    private Chip privilegeAutoChip, privilegeRootChip, privilegeShizukuChip, grantShizukuChip;
    private boolean syncing;
    private final Shizuku.OnRequestPermissionResultListener shizukuPermListener = (code, result) -> runOnUiThread(() -> {
        Shell.resetProbe();
        CloneApplication.inventory(this).invalidate();
        updatePrivilegeStatus();
    });

    private int inkColor, mutedColor, primaryColor, chipCheckedBg, chipCheckedInk, cardBgColor, outlineColor;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        resolveThemeColors();

        LinearLayout screen = Ui.column(this);
        Ui.applyInsets(screen, 0, 0, 0, 0);
        Ui.toolbar(this, screen, getString(R.string.settings), true);

        LinearLayout root = Ui.column(this);
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 24));

        // 1. Layout & display (1-tap inline chips)
        LinearLayout layoutCard = sectionCard(root, R.string.settings_section_layout, false);
        layoutCard.addView(subTitle(R.string.home_app_list_mode));
        homeModeGroup = chipGroup();
        homeUnifiedChip = choiceChip(R.string.home_mode_unified_short);
        homeTabsChip = choiceChip(R.string.home_mode_tabs_short);
        homeClassicChip = choiceChip(R.string.home_mode_classic_short);
        homeModeGroup.addView(homeUnifiedChip);
        homeModeGroup.addView(homeTabsChip);
        homeModeGroup.addView(homeClassicChip);
        layoutCard.addView(homeModeGroup, Ui.margins(this, 0, 6, 0, 8));
        homePreviewBox = LayoutPreview.container(this);
        layoutCard.addView(homePreviewBox, Ui.margins(this, 0, 0, 0, 12));

        layoutCard.addView(Ui.divider(this));
        layoutCard.addView(subTitle(R.string.profiles_layout), Ui.margins(this, 0, 12, 0, 0));
        profilesLayoutGroup = chipGroup();
        layoutFlatChip = choiceChip(R.string.profiles_layout_flat_short);
        layoutByAppChip = choiceChip(R.string.profiles_layout_by_app_short);
        profilesLayoutGroup.addView(layoutFlatChip);
        profilesLayoutGroup.addView(layoutByAppChip);
        layoutCard.addView(profilesLayoutGroup, Ui.margins(this, 0, 6, 0, 8));
        profilesPreviewBox = LayoutPreview.container(this);
        layoutCard.addView(profilesPreviewBox);

        // 2. App picker
        LinearLayout pickerCard = sectionCard(root, R.string.settings_section_picker, true);
        pickerCard.addView(subTitle(R.string.picker_default_filter));
        pickerFilterGroup = chipGroup();
        filterUserChip = choiceChip(R.string.filter_user_apps);
        filterAllChip = choiceChip(R.string.filter_all_apps);
        filterRememberChip = choiceChip(R.string.picker_filter_remember);
        pickerFilterGroup.addView(filterUserChip);
        pickerFilterGroup.addView(filterAllChip);
        pickerFilterGroup.addView(filterRememberChip);
        pickerCard.addView(pickerFilterGroup, Ui.margins(this, 0, 6, 0, 10));
        pickerCard.addView(Ui.divider(this));
        preloadAppsSwitch = toggle(pickerCard, R.string.preload_picker_apps, R.string.preload_picker_apps_help,
                Settings.preloadPickerApps(this));

        // 3. Profiles & safety
        LinearLayout profilesCard = sectionCard(root, R.string.settings_section_profiles, true);
        profilesCard.addView(subTitle(R.string.privilege_mode_title));
        privilegeModeGroup = chipGroup();
        privilegeAutoChip = choiceChip(R.string.privilege_mode_auto);
        privilegeRootChip = choiceChip(R.string.privilege_mode_root);
        privilegeShizukuChip = choiceChip(R.string.privilege_mode_shizuku);
        privilegeModeGroup.addView(privilegeAutoChip);
        privilegeModeGroup.addView(privilegeRootChip);
        privilegeModeGroup.addView(privilegeShizukuChip);
        profilesCard.addView(privilegeModeGroup, Ui.margins(this, 0, 6, 0, 4));
        privilegeStatus = new TextView(this);
        privilegeStatus.setTextSize(13);
        privilegeStatus.setTextColor(mutedColor);
        profilesCard.addView(privilegeStatus, Ui.margins(this, 0, 0, 0, 6));
        grantShizukuChip = new Chip(this);
        grantShizukuChip.setText(R.string.grant_shizuku);
        grantShizukuChip.setCheckable(false);
        grantShizukuChip.setEnsureMinTouchTargetSize(false);
        grantShizukuChip.setOnClickListener(v -> ShizukuShell.requestPermission());
        profilesCard.addView(grantShizukuChip, Ui.margins(this, 0, 0, 0, 8));
        profilesCard.addView(Ui.divider(this));
        defaultProfileSummary = Ui.setting(this, profilesCard, R.string.default_profile_name_setting,
                Settings.defaultProfileName(this), this::editDefaultProfileName);
        profilesCard.addView(Ui.divider(this));
        bootSummary = Ui.setting(this, profilesCard, R.string.after_reboot, bootLabel(), this::bootChoices);
        profilesCard.addView(Ui.divider(this));
        confirmTogglesSwitch = toggle(profilesCard, R.string.confirm_toggles, R.string.confirm_toggles_help,
                Settings.confirmToggles(this));
        profilesCard.addView(Ui.divider(this));
        clonePrivateDnsSwitch = toggle(profilesCard, R.string.clone_private_dns, R.string.clone_private_dns_help,
                Settings.clonePrivateDns(this));

        // 4. Shortcut labels
        LinearLayout shortcutsCard = sectionCard(root, R.string.shortcut_labels, true);
        prefix = toggle(shortcutsCard, R.string.prefix_app_names, R.string.prefix_help, Settings.prefix(this));
        formatFields = Ui.column(this);
        shortcutsCard.addView(formatFields);
        format = Ui.input(this, formatFields, getString(R.string.shortcut_format));
        format.setText(Settings.format(this));
        formatFields.addView(Ui.text(this, getString(R.string.format_tokens), 13, R.color.muted, false));
        tokenRow = new ChipGroup(this);
        tokenRow.setChipSpacingHorizontal(Ui.dp(this, 8));
        tokenRow.addView(tokenButton("{id}"));
        tokenRow.addView(tokenButton("{name}"));
        tokenRow.addView(tokenButton("{clone}"));
        formatFields.addView(tokenRow, Ui.margins(this, 0, 4, 0, 0));
        preview = Ui.text(this, "", 14, R.color.accent, true);
        formatFields.addView(preview, Ui.margins(this, 0, 8, 0, 8));
        shortcutsCard.addView(Ui.text(this, getString(R.string.shortcut_labels_help), 13, R.color.muted, false),
                Ui.margins(this, 0, 4, 0, 10));
        shortcutsCard.addView(Ui.divider(this));
        autoPinSwitch = toggle(shortcutsCard, R.string.auto_pin, R.string.auto_pin_help, Settings.autoPin(this));

        // 5. Backup & restore
        LinearLayout backupCard = sectionCard(root, R.string.backup_and_restore, true);
        Ui.setting(this, backupCard, R.string.export_settings, getString(R.string.export_settings_summary), this::exportSettings);
        backupCard.addView(Ui.divider(this));
        Ui.setting(this, backupCard, R.string.import_settings, getString(R.string.import_settings_summary), this::importSettings);

        // 6. General & about
        LinearLayout generalCard = sectionCard(root, R.string.settings_section_general, true);
        languageSummary = Ui.setting(this, generalCard, R.string.app_language, LanguagePicker.current(this),
                () -> LanguagePicker.show(this));
        generalCard.addView(Ui.divider(this));
        Ui.setting(this, generalCard, R.string.run_first_time_setup, getString(R.string.run_first_time_setup_summary),
                () -> FirstTimeSetup.show(this, R.string.save, this::syncAllControls));
        generalCard.addView(Ui.divider(this));
        generalCard.addView(Ui.text(this, getString(R.string.app_version, versionName()), 15, R.color.ink, false),
                Ui.margins(this, 0, 12, 0, 2));
        generalCard.addView(Ui.text(this, getString(R.string.appearance_help), 13, R.color.muted, false),
                Ui.margins(this, 0, 2, 0, 4));
        TextView source = Ui.text(this, getString(R.string.source_code), 14, R.color.accent, false);
        source.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
        source.setMinHeight(Ui.dp(this, 48));
        source.setBackground(Ui.selectable(this));
        source.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/doccstat/appclone"))));
        generalCard.addView(source);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(screen);

        wireListeners();
        syncAllControls();
    }

    private void resolveThemeColors() {
        inkColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Ui.color(this, R.color.ink));
        mutedColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Ui.color(this, R.color.muted));
        primaryColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Ui.color(this, R.color.accent));
        chipCheckedBg = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer, Ui.color(this, R.color.accent_tint));
        chipCheckedInk = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimaryContainer, inkColor);
        cardBgColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh, Ui.color(this, R.color.surface));
        outlineColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant, Ui.color(this, R.color.line));
    }

    private LinearLayout sectionCard(LinearLayout parent, int titleRes, boolean topSpace) {
        TextView header = new TextView(this);
        header.setText(titleRes);
        header.setTextSize(13);
        header.setTypeface(null, Typeface.BOLD);
        header.setTextColor(primaryColor);
        parent.addView(header, Ui.margins(this, 4, topSpace ? 16 : 4, 4, 6));

        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cardBgColor);
        bg.setCornerRadius(Ui.dp(this, 16));
        bg.setStroke(Ui.dp(this, 1), outlineColor);
        card.setBackground(bg);
        parent.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    private TextView subTitle(int res) {
        TextView tv = new TextView(this);
        tv.setText(res);
        tv.setTextSize(15);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(inkColor);
        return tv;
    }

    private ChipGroup chipGroup() {
        ChipGroup group = new ChipGroup(this);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        group.setChipSpacingHorizontal(Ui.dp(this, 8));
        group.setChipSpacingVertical(Ui.dp(this, 4));
        return group;
    }

    private Chip choiceChip(int labelRes) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(labelRes);
        chip.setCheckable(true);
        chip.setCheckedIconVisible(true);
        chip.setEnsureMinTouchTargetSize(false);
        int[][] states = new int[][] { new int[] { android.R.attr.state_checked }, new int[] {} };
        chip.setChipBackgroundColor(new ColorStateList(states, new int[] { chipCheckedBg, android.graphics.Color.TRANSPARENT }));
        chip.setTextColor(new ColorStateList(states, new int[] { chipCheckedInk, inkColor }));
        chip.setChipStrokeWidth(Ui.dp(this, 1));
        chip.setChipStrokeColor(new ColorStateList(states, new int[] { primaryColor, outlineColor }));
        return chip;
    }

    private void wireListeners() {
        homeModeGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (syncing || ids.isEmpty()) return;
            int id = ids.get(0);
            String mode = id == homeTabsChip.getId() ? Settings.HOME_MODE_TABS
                    : (id == homeClassicChip.getId() ? Settings.HOME_MODE_CLASSIC : Settings.HOME_MODE_UNIFIED);
            Settings.homeMode(this, mode);
            LayoutPreview.renderHomeMode(this, homePreviewBox, mode);
        });
        profilesLayoutGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (syncing || ids.isEmpty()) return;
            boolean byApp = ids.get(0) == layoutByAppChip.getId();
            Settings.profilesByApp(this, byApp);
            LayoutPreview.renderProfilesLayout(this, profilesPreviewBox, byApp);
        });
        pickerFilterGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (syncing || ids.isEmpty()) return;
            int id = ids.get(0);
            String filter = id == filterAllChip.getId() ? Settings.PICKER_FILTER_ALL
                    : (id == filterRememberChip.getId() ? Settings.PICKER_FILTER_REMEMBER : Settings.PICKER_FILTER_USER);
            Settings.pickerDefaultFilter(this, filter);
        });
        privilegeModeGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (syncing || ids.isEmpty()) return;
            int id = ids.get(0);
            String mode = id == privilegeRootChip.getId() ? Shell.MODE_ROOT
                    : (id == privilegeShizukuChip.getId() ? Shell.MODE_SHIZUKU : Shell.MODE_AUTO);
            Settings.privilegeMode(this, mode);
            CloneApplication.inventory(this).invalidate();
            if (Shell.MODE_SHIZUKU.equals(mode) && ShizukuShell.needsPermission()) {
                ShizukuShell.requestPermission();
            }
            updatePrivilegeStatus();
        });
        prefix.setOnCheckedChangeListener((button, checked) -> {
            if (syncing) return;
            Settings.prefix(this, checked);
            updateEnabled();
        });
        autoPinSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!syncing) Settings.autoPin(this, checked);
        });
        confirmTogglesSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!syncing) Settings.confirmToggles(this, checked);
        });
        clonePrivateDnsSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (syncing) return;
            Settings.clonePrivateDns(this, checked);
            CloneNetwork.applyPrivateDnsAsync(checked);
        });
        preloadAppsSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (syncing) return;
            Settings.preloadPickerApps(this, checked);
            if (checked) AddClone.preloadAsync(this);
            else AddClone.clearPreload();
        });
        format.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                if (syncing) return;
                Settings.format(SettingsActivity.this, s.toString());
                updatePreview();
            }
        });
    }

    private MaterialSwitch toggle(LinearLayout parent, int label, int help, boolean checked) {
        MaterialSwitch toggle = new MaterialSwitch(this);
        toggle.setText(label);
        toggle.setTextColor(inkColor);
        toggle.setMinHeight(Ui.dp(this, 48));
        toggle.setChecked(checked);
        parent.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        TextView helpText = new TextView(this);
        helpText.setText(help);
        helpText.setTextSize(13);
        helpText.setTextColor(mutedColor);
        parent.addView(helpText, Ui.margins(this, 0, 0, 0, 4));
        return toggle;
    }

    private void editDefaultProfileName() {
        LinearLayout form = Ui.column(this);
        form.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), Ui.dp(this, 8));
        form.addView(Ui.text(this, getString(R.string.default_profile_name_help), 14, R.color.muted, false));
        EditText input = Ui.input(this, form, getString(R.string.profile_name));
        input.setText(Settings.defaultProfileName(this));
        input.selectAll();
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.default_profile_name_setting)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String typed = input.getText().toString();
            try { ProfileRename.validate(typed); }
            catch (IllegalArgumentException error) { input.setError(getString(R.string.invalid_profile_name)); return; }
            Settings.defaultProfileName(this, typed);
            defaultProfileSummary.setText(Settings.defaultProfileName(this));
            dialog.dismiss();
        }));
        dialog.show();
    }

    private String bootLabel() {
        String mode = BootPolicy.get(this).mode();
        for (int i = 0; i < BootPolicy.VALUES.length; i++)
            if (BootPolicy.VALUES[i].equals(mode)) return getString(BootPolicy.LABELS[i]);
        throw new IllegalStateException("Unknown reboot policy: " + mode);
    }

    private void bootChoices() {
        BootPolicy boot = BootPolicy.get(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), Ui.dp(this, 16));
        RadioGroup choices = new RadioGroup(this);
        for (int i = 0; i < BootPolicy.VALUES.length; i++) {
            RadioButton choice = new MaterialRadioButton(this);
            choice.setId(i + 1);
            choice.setText(BootPolicy.LABELS[i]);
            choice.setMinHeight(Ui.dp(this, 48));
            choices.addView(choice);
            if (BootPolicy.VALUES[i].equals(boot.mode())) choices.check(choice.getId());
        }
        body.addView(choices);
        body.addView(Ui.text(this, getString(R.string.boot_help), 14, R.color.muted, false));
        TextView report = Ui.text(this, boot.status(this), 13, R.color.muted, false);
        body.addView(report, Ui.margins(this, 0, 16, 0, 0));
        choices.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId < 1 || checkedId > BootPolicy.VALUES.length) return;
            String mode = BootPolicy.VALUES[checkedId - 1];
            try {
                boot.save(mode);
                JobScheduler jobs = getSystemService(JobScheduler.class);
                if (jobs != null) jobs.cancel(BootReceiver.JOB_ID);
            } catch (RuntimeException error) {
                new MaterialAlertDialogBuilder(this).setTitle(R.string.boot_save_failed)
                        .setMessage(getString(R.string.error_details, error.toString())).setPositiveButton(R.string.close, null).show();
                report.setText(R.string.boot_save_retry);
                group.clearCheck();
                bootSummary.setText(bootLabel());
                return;
            }
            bootSummary.setText(bootLabel());
            report.setText(boot.status(this));
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.after_reboot).setView(scroll)
                .setPositiveButton(R.string.close, null).show();
    }

    private void exportSettings() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, SettingsBackup.FILE_NAME);
        startActivityForResult(intent, REQUEST_EXPORT_SETTINGS);
    }

    private void importSettings() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/json", "text/plain" });
        startActivityForResult(intent, REQUEST_IMPORT_SETTINGS);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_EXPORT_SETTINGS) {
            AlertDialog progress = Ui.progress(this, getString(R.string.exporting_backup));
            new Thread(() -> {
                try {
                    Inventory inv = CloneApplication.inventory(this).read(true).join();
                    String json = SettingsBackup.exportJson(this, inv);
                    try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                        if (out == null) throw new IllegalStateException("No output stream");
                        out.write(json.getBytes(StandardCharsets.UTF_8));
                    }
                    int profileCount = inv == null ? 0 : inv.profiles.size();
                    runOnUiThread(() -> {
                        if (progress.isShowing()) progress.dismiss();
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, getString(R.string.backup_exported_summary, profileCount), Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        if (progress.isShowing()) progress.dismiss();
                        if (!isFinishing() && !isDestroyed()) {
                            new MaterialAlertDialogBuilder(this).setTitle(R.string.export_settings_failed)
                                    .setMessage(getString(R.string.error_details, error.toString()))
                                    .setPositiveButton(R.string.close, null).show();
                        }
                    });
                }
            }, "backup-export").start();
        } else if (requestCode == REQUEST_IMPORT_SETTINGS) {
            AlertDialog progress = Ui.progress(this, getString(R.string.importing_profiles));
            new Thread(() -> {
                try {
                    String raw;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new IllegalStateException("No input stream");
                        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int maxBytes = 1024 * 1024;
                        int total = 0;
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            total += n;
                            if (total > maxBytes) {
                                throw new IllegalArgumentException("Backup file exceeds 1 MB limit");
                            }
                            out.write(buf, 0, n);
                        }
                        raw = new String(out.toByteArray(), StandardCharsets.UTF_8);
                    }
                    SettingsBackup.BackupPlan plan = SettingsBackup.parse(raw);
                    runOnUiThread(() -> {
                        if (progress.isShowing()) progress.dismiss();
                        if (isFinishing() || isDestroyed()) return;
                        if (plan.profiles.isEmpty()) {
                            try {
                                int count = SettingsBackup.applySettings(this, plan);
                                syncAllControls();
                                Toast.makeText(this, getString(R.string.settings_imported, count), Toast.LENGTH_LONG).show();
                            } catch (Exception error) {
                                new MaterialAlertDialogBuilder(this).setTitle(R.string.import_settings_failed)
                                        .setMessage(getString(R.string.error_details, error.getMessage() != null ? error.getMessage() : error.toString()))
                                        .setPositiveButton(R.string.close, null).show();
                            }
                        } else {
                            confirmBackupImport(plan);
                        }
                    });
                } catch (Exception error) {
                    runOnUiThread(() -> {
                        if (progress.isShowing()) progress.dismiss();
                        if (!isFinishing() && !isDestroyed()) {
                            new MaterialAlertDialogBuilder(this).setTitle(R.string.import_settings_failed)
                                    .setMessage(getString(R.string.error_details, error.getMessage() != null ? error.getMessage() : error.toString()))
                                    .setPositiveButton(R.string.close, null).show();
                        }
                    });
                }
            }, "backup-read").start();
        }
    }

    private void confirmBackupImport(SettingsBackup.BackupPlan plan) {
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), Ui.dp(this, 8));
        body.addView(Ui.text(this, getString(R.string.import_backup_summary, plan.profiles.size(), plan.totalApps()),
                14, R.color.ink, false));

        StringBuilder previewText = new StringBuilder();
        int shown = Math.min(plan.profiles.size(), 8);
        for (int i = 0; i < shown; i++) {
            SettingsBackup.ProfileBlueprint bp = plan.profiles.get(i);
            if (i > 0) previewText.append('\n');
            previewText.append("\u2022 ").append(bp.name);
            if (!bp.account.isEmpty()) previewText.append(" (").append(bp.account).append(')');
            previewText.append(" \u2014 ").append(getResources().getQuantityString(R.plurals.app_count, bp.packages.size(), bp.packages.size()));
        }
        if (plan.profiles.size() > shown) {
            previewText.append("\n\u2022 +").append(plan.profiles.size() - shown).append(" more");
        }
        body.addView(Ui.text(this, previewText.toString(), 13, R.color.muted, false), Ui.margins(this, 0, 10, 0, 12));

        com.google.android.material.checkbox.MaterialCheckBox restoreProfilesBox =
                new com.google.android.material.checkbox.MaterialCheckBox(this);
        restoreProfilesBox.setText(R.string.import_recreate_profiles);
        restoreProfilesBox.setChecked(true);
        body.addView(restoreProfilesBox);
        body.addView(Ui.text(this, getString(R.string.import_recreate_profiles_help), 12, R.color.muted, false));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.import_backup_title)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.import_action, (dialog, which) -> {
                    int settingsCount = SettingsBackup.applySettings(this, plan);
                    syncAllControls();
                    if (!restoreProfilesBox.isChecked()) {
                        Toast.makeText(this, getString(R.string.settings_imported, settingsCount), Toast.LENGTH_LONG).show();
                        return;
                    }
                    AlertDialog progress = Ui.progress(this, getString(R.string.importing_profiles));
                    new Thread(() -> {
                        try {
                            SettingsBackup.RestoreResult res = SettingsBackup.restoreProfiles(this, plan.profiles, msg ->
                                    runOnUiThread(() -> {
                                        if (progress.isShowing()) {
                                            TextView tv = progress.findViewById(android.R.id.message);
                                            if (tv != null) tv.setText(msg);
                                        }
                                    }));
                            runOnUiThread(() -> {
                                if (progress.isShowing()) progress.dismiss();
                                if (!isFinishing() && !isDestroyed()) {
                                    String msg = getString(R.string.import_profiles_done,
                                            res.profilesCreated, res.profilesReused, res.appsInstalled, res.appsSkippedMissing);
                                    if (res.errors > 0) {
                                        msg = msg + "\n\n" + getString(R.string.import_profiles_errors, res.errors);
                                    }
                                    new MaterialAlertDialogBuilder(this)
                                            .setTitle(R.string.import_backup_complete)
                                            .setMessage(msg)
                                            .setPositiveButton(R.string.close, null).show();
                                }
                            });
                        } catch (Exception error) {
                            runOnUiThread(() -> {
                                if (progress.isShowing()) progress.dismiss();
                                if (!isFinishing() && !isDestroyed()) {
                                    new MaterialAlertDialogBuilder(this).setTitle(R.string.import_settings_failed)
                                            .setMessage(getString(R.string.error_details, error.toString()))
                                            .setPositiveButton(R.string.close, null).show();
                                }
                            });
                        }
                    }, "backup-import").start();
                })
                .show();
    }

    private void syncAllControls() {
        syncing = true;
        try {
            String mode = Settings.homeMode(this);
            homeModeGroup.check(Settings.HOME_MODE_TABS.equals(mode) ? homeTabsChip.getId()
                    : (Settings.HOME_MODE_CLASSIC.equals(mode) ? homeClassicChip.getId() : homeUnifiedChip.getId()));
            LayoutPreview.renderHomeMode(this, homePreviewBox, mode);
            boolean byApp = Settings.profilesByApp(this);
            profilesLayoutGroup.check(byApp ? layoutByAppChip.getId() : layoutFlatChip.getId());
            LayoutPreview.renderProfilesLayout(this, profilesPreviewBox, byApp);
            String filter = Settings.pickerDefaultFilter(this);
            pickerFilterGroup.check(Settings.PICKER_FILTER_ALL.equals(filter) ? filterAllChip.getId()
                    : (Settings.PICKER_FILTER_REMEMBER.equals(filter) ? filterRememberChip.getId() : filterUserChip.getId()));
            String privMode = Settings.privilegeMode(this);
            privilegeModeGroup.check(Shell.MODE_ROOT.equals(privMode) ? privilegeRootChip.getId()
                    : (Shell.MODE_SHIZUKU.equals(privMode) ? privilegeShizukuChip.getId() : privilegeAutoChip.getId()));
            updatePrivilegeStatus();
            languageSummary.setText(LanguagePicker.current(this));
            bootSummary.setText(bootLabel());
            defaultProfileSummary.setText(Settings.defaultProfileName(this));
            prefix.setChecked(Settings.prefix(this));
            if (!Settings.format(this).equals(format.getText().toString())) {
                format.setText(Settings.format(this));
            }
            autoPinSwitch.setChecked(Settings.autoPin(this));
            confirmTogglesSwitch.setChecked(Settings.confirmToggles(this));
            clonePrivateDnsSwitch.setChecked(Settings.clonePrivateDns(this));
            preloadAppsSwitch.setChecked(Settings.preloadPickerApps(this));
            updateEnabled();
        } finally {
            syncing = false;
        }
    }

    @Override protected void onStart() {
        super.onStart();
        ShizukuShell.addPermissionListener(shizukuPermListener);
    }

    @Override protected void onStop() {
        ShizukuShell.removePermissionListener(shizukuPermListener);
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        syncAllControls();
    }

    private void updatePrivilegeStatus() {
        String selected = Settings.privilegeMode(this);
        String active = Shell.activeBackend();
        boolean needsPerm = ShizukuShell.needsPermission();
        grantShizukuChip.setVisibility(needsPerm ? View.VISIBLE : View.GONE);
        if (Shell.MODE_SHIZUKU.equals(selected)) {
            if (needsPerm) privilegeStatus.setText(R.string.privilege_status_shizuku_needs_perm);
            else if (!ShizukuShell.isAvailable()) privilegeStatus.setText(R.string.privilege_status_shizuku_not_running);
            else privilegeStatus.setText(ShizukuShell.serverUid() == 0
                    ? R.string.privilege_status_shizuku_root : R.string.privilege_status_shizuku_adb);
        } else if (Shell.MODE_ROOT.equals(selected)) {
            privilegeStatus.setText(R.string.privilege_status_root);
        } else {
            if (Shell.BACKEND_ROOT.equals(active)) privilegeStatus.setText(R.string.privilege_status_root);
            else if (Shell.BACKEND_SHIZUKU_ROOT.equals(active)) privilegeStatus.setText(R.string.privilege_status_shizuku_root);
            else if (Shell.BACKEND_SHIZUKU_ADB.equals(active)) privilegeStatus.setText(R.string.privilege_status_shizuku_adb);
            else if (needsPerm) privilegeStatus.setText(R.string.privilege_status_shizuku_needs_perm);
            else privilegeStatus.setText(R.string.privilege_status_auto_ready);
        }
    }

    private Chip tokenButton(final String token) {
        Chip button = new Chip(this);
        button.setText(token);
        button.setCheckable(false);
        button.setEnsureMinTouchTargetSize(true);
        button.setContentDescription(getString(R.string.insert_format_token, Ui.bidi(this, token)));
        button.setOnClickListener(v -> {
            int start = Math.max(0, format.getSelectionStart());
            int end = Math.max(start, format.getSelectionEnd());
            format.getText().replace(start, end, token);
        });
        return button;
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return ""; }
    }

    private void updateEnabled() {
        boolean on = prefix.isChecked();
        formatFields.setVisibility(on ? View.VISIBLE : View.GONE);
        format.setEnabled(on);
        for (int i = 0; i < tokenRow.getChildCount(); i++) tokenRow.getChildAt(i).setEnabled(on);
        updatePreview();
    }

    private void updatePreview() {
        preview.setText(getString(R.string.label_preview,
                Ui.bidi(this, Labels.format(format.getText().toString(), 12,
                        getString(R.string.preview_app_name), getString(R.string.preview_profile_name)))));
    }
}
