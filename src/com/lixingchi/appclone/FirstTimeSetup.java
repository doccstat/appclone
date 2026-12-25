package com.lixingchi.appclone;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

/** Lightweight, high-contrast one-screen setup shown once on first launch and re-openable from Settings. */
final class FirstTimeSetup {
    private static boolean shownInProcess;

    static void maybeShow(MainActivity activity) {
        if (shownInProcess || Settings.setupDone(activity)) return;
        if (activity.inventory == null || !activity.inventory.profiles.isEmpty()) return;
        shownInProcess = true;
        show(activity, R.string.setup_save_and_add, () -> {
            activity.syncLayoutFromSettings();
            if (Settings.HOME_MODE_CLASSIC.equals(Settings.homeMode(activity)) && activity.inventory != null) {
                AddClone.chooseApp(activity, null);
            }
        });
    }

    static void show(Activity activity, int positiveLabelRes, Runnable onSaved) {
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Ui.color(activity, R.color.ink));
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Ui.color(activity, R.color.muted));
        int primary = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Ui.color(activity, R.color.accent));
        int primaryContainer = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimaryContainer, Ui.color(activity, R.color.accent_tint));
        int onPrimaryContainer = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnPrimaryContainer, onSurface);
        int cardBg = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurfaceContainerHigh, Ui.color(activity, R.color.surface));
        int outline = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutline, Ui.color(activity, R.color.line));

        LinearLayout form = Ui.column(activity);
        form.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 8), Ui.dp(activity, 20), Ui.dp(activity, 8));

        TextView subtitle = new TextView(activity);
        subtitle.setText(R.string.setup_subtitle);
        subtitle.setTextSize(14);
        subtitle.setTextColor(onSurfaceVariant);
        form.addView(subtitle, Ui.margins(activity, 2, 0, 2, 12));

        // Card 1: Home app list mode (3 options) + Profiles layout
        LinearLayout layoutCard = sectionCard(activity, cardBg, outline);
        layoutCard.addView(sectionTitle(activity, R.string.home_app_list_mode, primary));
        layoutCard.addView(sectionHelp(activity, R.string.setup_home_layout_help, onSurfaceVariant));

        ChipGroup homeGroup = chipGroup(activity);
        Chip unifiedChip = choiceChip(activity, R.string.home_mode_unified_short, primaryContainer, onPrimaryContainer, onSurface, outline);
        Chip tabsChip = choiceChip(activity, R.string.home_mode_tabs_short, primaryContainer, onPrimaryContainer, onSurface, outline);
        Chip classicChip = choiceChip(activity, R.string.home_mode_classic_short, primaryContainer, onPrimaryContainer, onSurface, outline);
        homeGroup.addView(unifiedChip);
        homeGroup.addView(tabsChip);
        homeGroup.addView(classicChip);
        String savedHome = Settings.homeMode(activity);
        homeGroup.check(Settings.HOME_MODE_TABS.equals(savedHome) ? tabsChip.getId()
                : (Settings.HOME_MODE_CLASSIC.equals(savedHome) ? classicChip.getId() : unifiedChip.getId()));
        layoutCard.addView(homeGroup, Ui.margins(activity, 0, 6, 0, 8));
        LinearLayout homePreview = LayoutPreview.container(activity);
        LayoutPreview.renderHomeMode(activity, homePreview, savedHome);
        layoutCard.addView(homePreview, Ui.margins(activity, 0, 0, 0, 12));
        homeGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int hid = ids.get(0);
            String m = hid == tabsChip.getId() ? Settings.HOME_MODE_TABS
                    : (hid == classicChip.getId() ? Settings.HOME_MODE_CLASSIC : Settings.HOME_MODE_UNIFIED);
            LayoutPreview.renderHomeMode(activity, homePreview, m);
        });

        layoutCard.addView(sectionTitle(activity, R.string.profiles_layout, primary));
        ChipGroup layoutGroup = chipGroup(activity);
        Chip flatChip = choiceChip(activity, R.string.profiles_layout_flat_short, primaryContainer, onPrimaryContainer, onSurface, outline);
        Chip byAppChip = choiceChip(activity, R.string.profiles_layout_by_app_short, primaryContainer, onPrimaryContainer, onSurface, outline);
        layoutGroup.addView(flatChip);
        layoutGroup.addView(byAppChip);
        boolean savedByApp = Settings.profilesByApp(activity);
        layoutGroup.check(savedByApp ? byAppChip.getId() : flatChip.getId());
        layoutCard.addView(layoutGroup, Ui.margins(activity, 0, 6, 0, 8));
        LinearLayout profilesPreview = LayoutPreview.container(activity);
        LayoutPreview.renderProfilesLayout(activity, profilesPreview, savedByApp);
        layoutCard.addView(profilesPreview);
        layoutGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            LayoutPreview.renderProfilesLayout(activity, profilesPreview, ids.get(0) == byAppChip.getId());
        });
        form.addView(layoutCard, Ui.margins(activity, 0, 0, 0, 10));

        // Card 2: App list filter & preload
        LinearLayout pickerCard = sectionCard(activity, cardBg, outline);
        pickerCard.addView(sectionTitle(activity, R.string.picker_default_filter, primary));
        ChipGroup filterGroup = chipGroup(activity);
        Chip userChip = choiceChip(activity, R.string.picker_filter_user_only, primaryContainer, onPrimaryContainer, onSurface, outline);
        Chip allChip = choiceChip(activity, R.string.picker_filter_all_apps, primaryContainer, onPrimaryContainer, onSurface, outline);
        Chip rememberChip = choiceChip(activity, R.string.picker_filter_remember, primaryContainer, onPrimaryContainer, onSurface, outline);
        filterGroup.addView(userChip);
        filterGroup.addView(allChip);
        filterGroup.addView(rememberChip);
        String savedFilter = Settings.pickerDefaultFilter(activity);
        filterGroup.check(Settings.PICKER_FILTER_ALL.equals(savedFilter) ? allChip.getId()
                : (Settings.PICKER_FILTER_REMEMBER.equals(savedFilter) ? rememberChip.getId() : userChip.getId()));
        pickerCard.addView(filterGroup, Ui.margins(activity, 0, 6, 0, 8));

        MaterialSwitch preload = new MaterialSwitch(activity);
        preload.setText(R.string.preload_picker_apps);
        preload.setTextColor(onSurface);
        preload.setChecked(Settings.preloadPickerApps(activity));
        preload.setMinHeight(Ui.dp(activity, 48));
        pickerCard.addView(preload, new LinearLayout.LayoutParams(-1, -2));
        pickerCard.addView(sectionHelp(activity, R.string.preload_picker_apps_help, onSurfaceVariant));
        form.addView(pickerCard, Ui.margins(activity, 0, 0, 0, 10));

        // Card 3: Profile defaults
        LinearLayout defaultsCard = sectionCard(activity, cardBg, outline);
        defaultsCard.addView(sectionTitle(activity, R.string.default_profile_name_setting, primary));
        EditText defaultName = Ui.input(activity, defaultsCard, activity.getString(R.string.default_profile_name_setting));
        defaultName.setText(Settings.defaultProfileName(activity));
        defaultName.setTextColor(onSurface);

        MaterialSwitch confirm = new MaterialSwitch(activity);
        confirm.setText(R.string.confirm_toggles);
        confirm.setTextColor(onSurface);
        confirm.setChecked(Settings.confirmToggles(activity));
        confirm.setMinHeight(Ui.dp(activity, 48));
        defaultsCard.addView(confirm, new LinearLayout.LayoutParams(-1, -2));
        form.addView(defaultsCard);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(form);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.setup_title)
                .setView(scroll)
                .setNegativeButton(R.string.setup_skip, (d, w) -> Settings.setupDone(activity, true))
                .setPositiveButton(positiveLabelRes, (d, w) -> {
                    int hid = homeGroup.getCheckedChipId();
                    Settings.homeMode(activity, hid == tabsChip.getId() ? Settings.HOME_MODE_TABS
                            : (hid == classicChip.getId() ? Settings.HOME_MODE_CLASSIC : Settings.HOME_MODE_UNIFIED));
                    Settings.profilesByApp(activity, layoutGroup.getCheckedChipId() == byAppChip.getId());
                    int fid = filterGroup.getCheckedChipId();
                    Settings.pickerDefaultFilter(activity, fid == allChip.getId() ? Settings.PICKER_FILTER_ALL
                            : (fid == rememberChip.getId() ? Settings.PICKER_FILTER_REMEMBER : Settings.PICKER_FILTER_USER));
                    boolean doPreload = preload.isChecked();
                    Settings.preloadPickerApps(activity, doPreload);
                    if (doPreload) AddClone.preloadAsync(activity);
                    else AddClone.clearPreload();
                    String typed = defaultName.getText().toString().trim();
                    if (!typed.isEmpty()) Settings.defaultProfileName(activity, typed);
                    Settings.confirmToggles(activity, confirm.isChecked());
                    Settings.setupDone(activity, true);
                    if (onSaved != null) onSaved.run();
                })
                .setOnCancelListener(d -> Settings.setupDone(activity, true))
                .create();
        dialog.show();
    }

    private static LinearLayout sectionCard(Activity activity, int fillColor, int strokeColor) {
        LinearLayout card = Ui.column(activity);
        int p = Ui.dp(activity, 14);
        card.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fillColor);
        bg.setCornerRadius(Ui.dp(activity, 16));
        bg.setStroke(Ui.dp(activity, 1), strokeColor);
        card.setBackground(bg);
        return card;
    }

    private static TextView sectionTitle(Activity activity, int textRes, int color) {
        TextView tv = new TextView(activity);
        tv.setText(textRes);
        tv.setTextSize(13);
        tv.setTextColor(color);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        return tv;
    }

    private static TextView sectionHelp(Activity activity, int textRes, int color) {
        TextView tv = new TextView(activity);
        tv.setText(textRes);
        tv.setTextSize(12);
        tv.setTextColor(color);
        return tv;
    }

    private static ChipGroup chipGroup(Activity activity) {
        ChipGroup group = new ChipGroup(activity);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        group.setChipSpacingHorizontal(Ui.dp(activity, 8));
        group.setChipSpacingVertical(Ui.dp(activity, 4));
        return group;
    }

    private static Chip choiceChip(Activity activity, int textRes, int checkedBg, int checkedInk, int uncheckedInk, int outline) {
        Chip chip = new Chip(activity);
        chip.setId(View.generateViewId());
        chip.setText(textRes);
        chip.setCheckable(true);
        chip.setCheckedIconVisible(true);
        chip.setEnsureMinTouchTargetSize(false);
        int[][] states = new int[][] { new int[] { android.R.attr.state_checked }, new int[] {} };
        chip.setChipBackgroundColor(new ColorStateList(states, new int[] { checkedBg, android.graphics.Color.TRANSPARENT }));
        chip.setTextColor(new ColorStateList(states, new int[] { checkedInk, uncheckedInk }));
        chip.setCheckedIconTint(ColorStateList.valueOf(checkedInk));
        chip.setChipStrokeWidth(Ui.dp(activity, 1));
        chip.setChipStrokeColor(new ColorStateList(states, new int[] { checkedBg, outline }));
        return chip;
    }

    private FirstTimeSetup() {}
}
