package com.lixingchi.appclone;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import androidx.appcompat.widget.PopupMenu;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** App-first inventory with configurable home app-list modes (Unified, 3 tabs, Classic) and Profiles view. */
public final class MainActivity extends InventoryActivity {
    private static final int FILTER_USER = 0, FILTER_SYSTEM = 1, FILTER_ALL = 2, FILTER_SELECTED = 3;
    private static final int SORT_AZ = 0, SORT_RECENT = 1, SORT_SELECTED = 2;
    private static final int CATEGORY_ALL = Integer.MIN_VALUE;

    private String homeMode;
    private boolean threeTabs;
    private int profilesIndex;
    private int catalogIndex;
    private int currentPage;
    private boolean didAutoSwitchCatalog;

    private EditText[] searches;
    private InventoryList[] pages;
    private ViewPager pager;
    private final Set<String> collapsedGroups = new HashSet<>();
    private final Set<String> selectedCatalogPkgs = new LinkedHashSet<>();
    private List<AddClone.PickItem> installedApps;
    private boolean catalogLoading;

    private LinearLayout catalogControls;
    private ChipGroup catalogFilterGroup;
    private Chip catUserChip, catSystemChip, catAllChip, catSelectedChip, catSortChip, catCategoryChip;
    private int activeCatalogFilter = FILTER_USER;
    private int activeCatalogSort = SORT_AZ;
    private int activeCatalogCategory = CATEGORY_ALL;

    private ChipGroup layoutChips;
    private Chip flatChip, byAppChip;
    private Button add;
    private MaterialToolbar toolbar;
    private androidx.activity.OnBackPressedCallback selectionBack;
    private String pendingReport;
    private static final int REQUEST_EXPORT = 1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        homeMode = Settings.homeMode(this);
        threeTabs = Settings.HOME_MODE_TABS.equals(homeMode);
        int pageCount = threeTabs ? 3 : 2;
        profilesIndex = threeTabs ? 2 : 1;
        catalogIndex = threeTabs ? 1 : 0;
        searches = new EditText[pageCount];
        pages = new InventoryList[pageCount];

        if (state != null) {
            boolean sameMode = homeMode.equals(state.getString("homeMode"));
            if (sameMode) {
                currentPage = Math.min(state.getInt("page", state.getBoolean("profiles") ? profilesIndex : 0), pageCount - 1);
                didAutoSwitchCatalog = state.getBoolean("didAutoSwitchCatalog", false);
            } else {
                currentPage = state.getBoolean("profiles") ? profilesIndex : 0;
                didAutoSwitchCatalog = false;
            }
        } else {
            currentPage = 0;
        }
        initDefaultCatalogFilter();

        LinearLayout root = Ui.column(this);
        toolbar = Ui.toolbar(this, root, getString(R.string.app_name), false);
        pendingReport = (String) getLastCustomNonConfigurationInstance();
        bindNormalToolbar();

        TabLayout tabs = new TabLayout(this);
        tabs.setTabMode(TabLayout.MODE_FIXED);
        tabs.setBackground(Ui.shape(this, R.color.surface, 24));
        tabs.setSelectedTabIndicator(Ui.shape(this, R.color.accent_tint, 24));
        tabs.setSelectedTabIndicatorColor(Ui.color(this, R.color.accent_tint));
        tabs.setSelectedTabIndicatorGravity(TabLayout.INDICATOR_GRAVITY_STRETCH);
        tabs.setTabIndicatorFullWidth(true);
        tabs.setTabTextColors(Ui.color(this, R.color.muted),
                com.google.android.material.color.MaterialColors.getColor(this,
                        com.google.android.material.R.attr.colorOnPrimaryContainer, "App Clone"));
        root.addView(tabs, Ui.margins(this, 16, 0, 16, 8));

        for (int i = 0; i < pageCount; i++) {
            final int page = i;
            pages[i] = new InventoryList(this);
            pages[i].setSelectionListener(this::updateToolbarMode);
            if (state != null) pages[i].restorePosition(state.getParcelable("position" + i));
            LinearLayout searchForm = Ui.column(this);
            int hintRes = i == profilesIndex ? R.string.search_profiles_ids
                    : (threeTabs && i == 1 ? R.string.search_apps_packages : R.string.search_apps_profiles);
            searches[i] = Ui.search(this, searchForm, getString(hintRes));
            if (state != null) searches[i].setText(state.getString("query" + i, ""));

            if (i == catalogIndex) {
                catalogControls = buildCatalogControls();
                catalogControls.setVisibility(View.GONE);
                searchForm.addView(catalogControls, Ui.margins(this, 0, 2, 0, 2));
            }

            if (i == profilesIndex) {
                layoutChips = new ChipGroup(this);
                layoutChips.setId(R.id.profiles_layout_bar);
                layoutChips.setSingleLine(true);
                layoutChips.setSingleSelection(true);
                layoutChips.setSelectionRequired(true);
                layoutChips.setChipSpacingHorizontal(Ui.dp(this, 8));
                flatChip = layoutChip(R.string.profiles_layout_flat_short);
                byAppChip = layoutChip(R.string.profiles_layout_by_app_short);
                layoutChips.addView(flatChip);
                layoutChips.addView(byAppChip);
                syncLayoutChips();
                layoutChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
                    if (checkedIds.isEmpty()) return;
                    boolean byApp = checkedIds.get(0) == byAppChip.getId();
                    if (byApp != Settings.profilesByApp(this)) {
                        Settings.profilesByApp(this, byApp);
                        render();
                    }
                });
                searchForm.addView(layoutChips, Ui.margins(this, 0, 2, 0, 2));
            }
            pages[i].header.addView(searchForm, 0);
            searches[i].addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    if (page == currentPage) { render(); pages[page].top(); }
                }
                public void afterTextChanged(Editable s) {}
            });
        }

        useList(pages[currentPage]);
        pager = new ViewPager(this);
        pager.setOffscreenPageLimit(pageCount - 1);
        android.widget.FrameLayout content = Ui.content(this, root, pager);
        add = Ui.addAction(this, content, getString(isProfiles() ? R.string.new_profile : R.string.add_clone_app), pages);
        Ui.applyInsets(root, 0, 0, 0, 0, add);
        add.setOnClickListener(v -> onPrimaryFabClick());

        pager.setAdapter(new PagerAdapter() {
            public int getCount() { return pages.length; }
            public boolean isViewFromObject(View view, Object object) { return view == object; }
            public CharSequence getPageTitle(int position) {
                if (threeTabs) {
                    if (position == 0) return getString(R.string.tab_cloned);
                    if (position == 1) return getString(R.string.tab_all_apps);
                    return getString(R.string.profiles);
                }
                return getString(position == 0 ? R.string.apps : R.string.profiles);
            }
            public Object instantiateItem(ViewGroup parent, int position) { parent.addView(pages[position]); return pages[position]; }
            public void destroyItem(ViewGroup parent, int position, Object object) { parent.removeView((View) object); }
        });
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override public void onPageSelected(int position) {
                for (InventoryList page : pages) page.clearSelection();
                currentPage = position;
                useList(pages[position]);
                updateToolbarMode();
                render();
            }
        });
        tabs.setupWithViewPager(pager);
        pager.setCurrentItem(currentPage, false);
        setContentView(root);
        selectionBack = new androidx.activity.OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { if (body != null) body.clearSelection(); }
        };
        getOnBackPressedDispatcher().addCallback(this, selectionBack);
    }

    private boolean isProfiles() {
        return currentPage == profilesIndex;
    }

    private boolean isCatalogTab() {
        return threeTabs && currentPage == 1;
    }

    private boolean showsCatalogOnCurrentPage() {
        return isCatalogTab() || (!threeTabs && currentPage == 0 && Settings.HOME_MODE_UNIFIED.equals(homeMode));
    }

    private void initDefaultCatalogFilter() {
        String mode = Settings.pickerDefaultFilter(this);
        if (Settings.PICKER_FILTER_ALL.equals(mode)) activeCatalogFilter = FILTER_ALL;
        else if (Settings.PICKER_FILTER_REMEMBER.equals(mode)) {
            int saved = Settings.pickerLastFilter(this);
            activeCatalogFilter = (saved >= FILTER_USER && saved <= FILTER_ALL) ? saved : FILTER_USER;
        } else {
            activeCatalogFilter = FILTER_USER;
        }
    }

    private LinearLayout buildCatalogControls() {
        LinearLayout box = Ui.column(this);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setHorizontalFadingEdgeEnabled(true);
        chipScroll.setFadingEdgeLength(Ui.dp(this, 16));
        chipScroll.setClipToPadding(false);
        chipScroll.setPadding(0, 0, Ui.dp(this, 12), 0);

        catalogFilterGroup = new ChipGroup(this);
        catalogFilterGroup.setSingleLine(true);
        catalogFilterGroup.setSingleSelection(true);
        catalogFilterGroup.setSelectionRequired(true);
        catalogFilterGroup.setChipSpacingHorizontal(Ui.dp(this, 6));

        catUserChip = layoutChip(R.string.filter_user_apps);
        catSystemChip = layoutChip(R.string.filter_system_apps);
        catAllChip = layoutChip(R.string.filter_all_apps);
        catSelectedChip = layoutChip(R.string.filter_selected_apps);
        catalogFilterGroup.addView(catUserChip);
        catalogFilterGroup.addView(catSystemChip);
        catalogFilterGroup.addView(catAllChip);
        catalogFilterGroup.addView(catSelectedChip);
        catalogFilterGroup.check(activeCatalogFilter == FILTER_ALL ? catAllChip.getId()
                : (activeCatalogFilter == FILTER_SYSTEM ? catSystemChip.getId() : catUserChip.getId()));

        catalogFilterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == catUserChip.getId()) activeCatalogFilter = FILTER_USER;
            else if (id == catSystemChip.getId()) activeCatalogFilter = FILTER_SYSTEM;
            else if (id == catAllChip.getId()) activeCatalogFilter = FILTER_ALL;
            else if (id == catSelectedChip.getId()) activeCatalogFilter = FILTER_SELECTED;
            if (activeCatalogFilter != FILTER_SELECTED) Settings.pickerLastFilter(this, activeCatalogFilter);
            if (activeCatalogCategory != CATEGORY_ALL && installedApps != null) {
                boolean hasCat = false;
                for (AddClone.PickItem item : installedApps) {
                    if (!matchesCatalogFilter(item)) continue;
                    if (item.category == activeCatalogCategory) { hasCat = true; break; }
                }
                if (!hasCat) {
                    activeCatalogCategory = CATEGORY_ALL;
                    catCategoryChip.setText(R.string.category_all);
                }
            }
            render();
        });
        chipScroll.addView(catalogFilterGroup);
        box.addView(chipScroll, Ui.margins(this, 0, 0, 0, 4));

        HorizontalScrollView toolScroll = new HorizontalScrollView(this);
        toolScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout toolsRow = Ui.row(this);

        catSortChip = new Chip(this);
        catSortChip.setCheckable(false);
        catSortChip.setEnsureMinTouchTargetSize(false);
        catSortChip.setText(getString(R.string.picker_sort_label, getString(R.string.sort_az)));
        catSortChip.setOnClickListener(this::showCatalogSortMenu);
        toolsRow.addView(catSortChip, Ui.margins(this, 0, 0, 8, 0));

        catCategoryChip = new Chip(this);
        catCategoryChip.setCheckable(false);
        catCategoryChip.setEnsureMinTouchTargetSize(false);
        catCategoryChip.setText(R.string.category_all);
        catCategoryChip.setOnClickListener(this::showCatalogCategoryMenu);
        toolsRow.addView(catCategoryChip);

        toolScroll.addView(toolsRow);
        box.addView(toolScroll);
        updateCatalogFilterLabels();
        return box;
    }

    private void showCatalogSortMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, SORT_AZ, 0, R.string.sort_az);
        menu.getMenu().add(0, SORT_RECENT, 1, R.string.sort_recent);
        menu.getMenu().add(0, SORT_SELECTED, 2, R.string.sort_selected_first);
        menu.setOnMenuItemClickListener(item -> {
            activeCatalogSort = item.getItemId();
            catSortChip.setText(getString(R.string.picker_sort_label, item.getTitle()));
            render();
            return true;
        });
        menu.show();
    }

    private void showCatalogCategoryMenu(View anchor) {
        if (installedApps == null) return;
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        for (AddClone.PickItem item : installedApps) {
            if (!matchesCatalogFilter(item)) continue;
            counts.put(item.category, counts.getOrDefault(item.category, 0) + 1);
        }
        List<Map.Entry<Integer, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort((a, b) -> {
            if (a.getKey() == ApplicationInfo.CATEGORY_UNDEFINED) return 1;
            if (b.getKey() == ApplicationInfo.CATEGORY_UNDEFINED) return -1;
            return AddClone.categoryTitle(this, a.getKey()).compareToIgnoreCase(AddClone.categoryTitle(this, b.getKey()));
        });
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 0, 0, R.string.category_all);
        final List<Integer> orderedCats = new ArrayList<>();
        orderedCats.add(CATEGORY_ALL);
        int idx = 1;
        for (Map.Entry<Integer, Integer> e : entries) {
            orderedCats.add(e.getKey());
            menu.getMenu().add(0, idx++, idx, AddClone.categoryTitle(this, e.getKey()) + " (" + e.getValue() + ")");
        }
        menu.setOnMenuItemClickListener(item -> {
            int pos = item.getItemId();
            if (pos >= 0 && pos < orderedCats.size()) {
                activeCatalogCategory = orderedCats.get(pos);
                catCategoryChip.setText(activeCatalogCategory == CATEGORY_ALL
                        ? getString(R.string.category_all)
                        : AddClone.categoryTitle(this, activeCatalogCategory));
                render();
            }
            return true;
        });
        menu.show();
    }

    private boolean matchesCatalogFilter(AddClone.PickItem item) {
        if (activeCatalogFilter == FILTER_USER && item.system) return false;
        if (activeCatalogFilter == FILTER_SYSTEM && !item.system) return false;
        if (activeCatalogFilter == FILTER_SELECTED && !selectedCatalogPkgs.contains(item.app.pkg)) return false;
        return true;
    }

    private void updateCatalogFilterLabels() {
        if (catUserChip == null) return;
        int u = 0, s = 0, all = 0;
        if (installedApps != null) {
            all = installedApps.size();
            for (AddClone.PickItem item : installedApps) if (item.system) s++; else u++;
        }
        catUserChip.setText(getString(R.string.filter_user_apps, u));
        catSystemChip.setText(getString(R.string.filter_system_apps, s));
        catAllChip.setText(getString(R.string.filter_all_apps, all));
        catSelectedChip.setText(getString(R.string.filter_selected_apps, selectedCatalogPkgs.size()));
    }

    @Override void onRefreshRequested() {
        AddClone.clearPreload();
        installedApps = null;
        catalogLoading = false;
        ensureCatalogLoaded();
    }

    private void ensureCatalogLoaded() {
        if (Settings.HOME_MODE_CLASSIC.equals(homeMode) || installedApps != null || catalogLoading) return;
        catalogLoading = true;
        AddClone.loadInstalledAsync(this, list -> {
            catalogLoading = false;
            installedApps = list;
            updateCatalogControlsVisibility();
            updateCatalogFilterLabels();
            render();
        });
    }

    private void onPrimaryFabClick() {
        if (inventory == null) { refresh(); return; }
        if (!selectedCatalogPkgs.isEmpty() && installedApps != null) {
            List<Apps.App> chosen = new ArrayList<>();
            for (AddClone.PickItem item : installedApps) {
                if (selectedCatalogPkgs.contains(item.app.pkg)) chosen.add(item.app);
            }
            if (!chosen.isEmpty()) {
                AddClone.chooseProfiles(this, chosen, () -> {
                    selectedCatalogPkgs.clear();
                    updateCatalogFilterLabels();
                    updateFabText();
                    render();
                });
                return;
            }
        }
        if (isProfiles()) {
            AddClone.create(this, null);
            return;
        }
        if (threeTabs && currentPage == 0 && pager != null) {
            pager.setCurrentItem(1, true);
            return;
        }
        AddClone.chooseApp(this, null);
    }

    private Chip layoutChip(int labelRes) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(labelRes);
        chip.setCheckable(true);
        chip.setEnsureMinTouchTargetSize(false);
        return chip;
    }

    private void syncLayoutChips() {
        if (layoutChips == null) return;
        int want = Settings.profilesByApp(this) ? byAppChip.getId() : flatChip.getId();
        if (layoutChips.getCheckedChipId() != want) layoutChips.check(want);
    }

    private void bindNormalToolbar() {
        toolbar.setNavigationIcon(null);
        toolbar.setTitle(R.string.app_name);
        toolbar.getMenu().clear();
        toolbar.getMenu().add(0, 1, 0, R.string.settings).setIcon(R.drawable.ic_settings).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.getMenu().add(0, 4, 1, R.string.refresh).setIcon(R.drawable.ic_refresh).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.getMenu().add(0, 2, 2, R.string.show_system_apps).setCheckable(true).setChecked(Settings.systemApps(this))
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 3, 3, R.string.export_diagnostics).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 5, 4, R.string.delete_all_profiles).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) { startActivity(new Intent(this, SettingsActivity.class)); return true; }
            if (item.getItemId() == 4) { refresh(); return true; }
            if (item.getItemId() == 2) {
                boolean next = !item.isChecked();
                Settings.systemApps(this, next);
                item.setChecked(next);
                render();
                return true;
            }
            if (item.getItemId() == 3) { exportDiagnostics(); return true; }
            if (item.getItemId() == 5) { deleteAll(); return true; }
            return false;
        });
    }

    private void updateToolbarMode() {
        if (body == null || !body.isSelecting()) {
            if (selectionBack != null) selectionBack.setEnabled(false);
            bindNormalToolbar();
            updateFabText();
            return;
        }
        if (selectionBack != null) selectionBack.setEnabled(true);
        if (add != null) add.setVisibility(View.GONE);
        toolbar.getMenu().clear();
        toolbar.setNavigationIcon(R.drawable.ic_close);
        toolbar.setNavigationContentDescription(R.string.cancel);
        toolbar.setNavigationOnClickListener(v -> body.clearSelection());
        toolbar.setTitle(getString(R.string.selected_count, body.selectedCount()));
        if (isProfiles()) {
            toolbar.getMenu().add(0, 10, 0, R.string.batch_stop_profiles).setIcon(R.drawable.ic_disable)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbar.getMenu().add(0, 11, 1, R.string.batch_start_profiles).setIcon(R.drawable.ic_enable)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbar.getMenu().add(0, 15, 2, R.string.batch_delete_profiles).setIcon(R.drawable.ic_delete)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbar.setOnMenuItemClickListener(item -> {
                List<InventoryList.Item> selected = body.selectedItems();
                if (item.getItemId() == 10) { AppControls.batchProfiles(this, selected, false, body::clearSelection); return true; }
                if (item.getItemId() == 11) { AppControls.batchProfiles(this, selected, true, body::clearSelection); return true; }
                if (item.getItemId() == 15) { AppControls.batchDeleteProfiles(this, selected, body::clearSelection); return true; }
                return false;
            });
        } else {
            toolbar.getMenu().add(0, 12, 0, R.string.batch_disable).setIcon(R.drawable.ic_disable)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbar.getMenu().add(0, 13, 1, R.string.batch_enable).setIcon(R.drawable.ic_enable)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbar.getMenu().add(0, 14, 2, R.string.batch_remove).setIcon(R.drawable.ic_delete)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbar.setOnMenuItemClickListener(item -> {
                List<InventoryList.Item> selected = body.selectedItems();
                if (item.getItemId() == 12) { AppControls.batchApps(this, selected, Apps.Action.DISABLE, body::clearSelection); return true; }
                if (item.getItemId() == 13) { AppControls.batchApps(this, selected, Apps.Action.ENABLE, body::clearSelection); return true; }
                if (item.getItemId() == 14) { AppControls.batchApps(this, selected, Apps.Action.REMOVE, body::clearSelection); return true; }
                return false;
            });
        }
    }

    private void updateCatalogControlsVisibility() {
        if (catalogControls == null) return;
        boolean show = !Settings.HOME_MODE_CLASSIC.equals(homeMode)
                && (threeTabs || (installedApps != null && !installedApps.isEmpty()));
        catalogControls.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    void syncLayoutFromSettings() {
        String latestMode = Settings.homeMode(this);
        boolean latestThreeTabs = Settings.HOME_MODE_TABS.equals(latestMode);
        if (latestThreeTabs != threeTabs) {
            recreate();
            return;
        }
        boolean modeChanged = !latestMode.equals(homeMode);
        homeMode = latestMode;
        if (modeChanged) selectedCatalogPkgs.clear();
        updateCatalogControlsVisibility();
        syncLayoutChips();
        ensureCatalogLoaded();
        render();
    }

    @Override protected void onResume() {
        String latestMode = Settings.homeMode(this);
        boolean latestThreeTabs = Settings.HOME_MODE_TABS.equals(latestMode);
        if (latestThreeTabs != threeTabs) {
            super.onResume();
            recreate();
            return;
        }
        boolean modeChanged = !latestMode.equals(homeMode);
        homeMode = latestMode;
        if (modeChanged) selectedCatalogPkgs.clear();
        updateCatalogControlsVisibility();
        syncLayoutChips();
        ensureCatalogLoaded();
        super.onResume();
        if (inventory != null) render();
    }

    @Override void renderInventory() {
        if (toolbar.getMenu().findItem(2) != null) toolbar.getMenu().findItem(2).setChecked(Settings.systemApps(this));
        syncLayoutChips();
        updateFabText();
        if (inventory == null) return;
        FirstTimeSetup.maybeShow(this);

        if (threeTabs && !didAutoSwitchCatalog && currentPage == 0 && inventory.apps.isEmpty()) {
            didAutoSwitchCatalog = true;
            pager.setCurrentItem(1, false);
            return;
        }

        List<InventoryList.Item> rows = new ArrayList<>();
        String query = searches[currentPage].getText().toString().toLowerCase(Locale.ROOT);
        int shown = 0;

        if (isProfiles()) {
            int running = 0;
            for (Inventory.Profile profile : inventory.profiles) if (profile.clone.running) running++;
            if (Settings.profilesByApp(this)) {
                shown = renderProfilesByApp(rows, query);
            } else {
                for (Inventory.Profile profile : inventory.profiles) {
                    String acct = Settings.profileAccount(this, profile.serial).toLowerCase(Locale.ROOT);
                    if (!Inventory.location(this, profile).toLowerCase(Locale.ROOT).contains(query) && !acct.contains(query)) continue;
                    shown++;
                    List<Drawable> icons = new ArrayList<>();
                    int count = 0;
                    for (Inventory.Entry entry : inventory.apps) {
                        if ((!entry.system || Settings.systemApps(this)) && profile.packages.contains(entry.app.pkg)) {
                            count++;
                            if (entry.icon != null) icons.add(entry.icon);
                        }
                    }
                    rows.add(InventoryList.Item.profile(this, profile, count, icons,
                            "profile:" + profile.clone.id + ":" + profile.serial));
                }
            }
            String summary = getString(R.string.profiles_summary,
                    getResources().getQuantityString(R.plurals.profile_count, inventory.profiles.size(), inventory.profiles.size()),
                    getResources().getQuantityString(R.plurals.running_count, running, running));
            status.setText(Settings.systemApps(this) ? summary
                    : getString(R.string.filtered_summary, summary, getString(R.string.system_apps_hidden)));
            if (shown == 0) {
                rows.add(InventoryList.Item.empty(getString(query.isEmpty() ? R.string.no_profiles : R.string.no_matches),
                        getString(!query.isEmpty() ? R.string.search_help : R.string.no_profiles_help)));
            }
        } else if (isCatalogTab()) {
            shown = appendCatalogRows(rows, query, false);
            if (installedApps == null) {
                status.setText(R.string.loading_installed_apps);
            } else {
                status.setText(getString(R.string.picker_showing_count, shown));
                if (shown == 0) {
                    rows.add(InventoryList.Item.empty(getString(R.string.no_matches), getString(R.string.search_help)));
                }
            }
        } else {
            int clonedShown = 0;
            for (Inventory.Entry entry : inventory.apps) {
                if (entry.system && !Settings.systemApps(this)) continue;
                StringBuilder locations = new StringBuilder();
                for (Inventory.Profile profile : entry.profiles) {
                    if (locations.length() > 0) locations.append("\n");
                    locations.append(Inventory.location(this, profile));
                }
                if (!(entry.app.label + " " + entry.app.pkg + " " + locations).toLowerCase(Locale.ROOT).contains(query)) continue;
                if (clonedShown == 0 && !threeTabs && Settings.HOME_MODE_UNIFIED.equals(homeMode)
                        && installedApps != null && !installedApps.isEmpty()) {
                    rows.add(InventoryList.Item.groupHeader("section:cloned", getString(R.string.section_cloned_apps),
                            "", null, false, null));
                }
                clonedShown++;
                rows.add(InventoryList.Item.heading(this, entry));
                for (Inventory.Profile profile : entry.profiles) rows.add(InventoryList.Item.instance(this, entry, profile, false));
            }
            shown = clonedShown;
            status.setText(getString(R.string.filtered_summary,
                    getResources().getQuantityString(R.plurals.cloned_app_count, clonedShown, clonedShown),
                    getString(Settings.systemApps(this) ? R.string.including_system_apps : R.string.system_apps_hidden)));

            if (!threeTabs && Settings.HOME_MODE_UNIFIED.equals(homeMode) && installedApps != null) {
                int catalogShown = appendCatalogRows(rows, query, true);
                shown += catalogShown;
            }

            if (shown == 0) {
                rows.add(InventoryList.Item.empty(getString(query.isEmpty() ? R.string.no_cloned_apps : R.string.no_matches),
                        getString(!query.isEmpty() ? R.string.search_help : R.string.no_cloned_apps_help)));
            }
        }
        body.show(rows);
    }

    private int appendCatalogRows(List<InventoryList.Item> rows, String query, boolean addSectionHeader) {
        if (installedApps == null) return 0;
        Map<String, Integer> clonedCounts = new HashMap<>();
        if (inventory != null) {
            for (Inventory.Entry e : inventory.apps) clonedCounts.put(e.app.pkg, e.profiles.size());
        }
        List<AddClone.PickItem> filtered = new ArrayList<>();
        boolean hasDefinedCategory = false;
        for (AddClone.PickItem item : installedApps) {
            if (!matchesCatalogFilter(item)) continue;
            if (item.category != ApplicationInfo.CATEGORY_UNDEFINED) hasDefinedCategory = true;
            if (activeCatalogCategory != CATEGORY_ALL && item.category != activeCatalogCategory) continue;
            if (!query.isEmpty() && !(item.app.label + " " + item.app.pkg).toLowerCase(Locale.ROOT).contains(query)) continue;
            filtered.add(item);
        }
        if (catCategoryChip != null) {
            catCategoryChip.setVisibility(hasDefinedCategory || activeCatalogCategory != CATEGORY_ALL ? View.VISIBLE : View.GONE);
        }
        if (activeCatalogSort == SORT_RECENT) {
            filtered.sort((a, b) -> {
                int t = Long.compare(b.installedAt, a.installedAt);
                if (t != 0) return t;
                int label = a.app.label.compareToIgnoreCase(b.app.label);
                return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
            });
        } else if (activeCatalogSort == SORT_SELECTED) {
            filtered.sort((a, b) -> {
                int s = Boolean.compare(selectedCatalogPkgs.contains(b.app.pkg), selectedCatalogPkgs.contains(a.app.pkg));
                if (s != 0) return s;
                int label = a.app.label.compareToIgnoreCase(b.app.label);
                return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
            });
        } else {
            filtered.sort((a, b) -> {
                int label = a.app.label.compareToIgnoreCase(b.app.label);
                return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
            });
        }
        if (addSectionHeader && !filtered.isEmpty()) {
            rows.add(InventoryList.Item.groupHeader("section:installed", getString(R.string.section_installed_apps),
                    getString(R.string.picker_showing_count, filtered.size()), null, false, null));
        }
        for (AddClone.PickItem item : filtered) {
            final String pkg = item.app.pkg;
            boolean checked = selectedCatalogPkgs.contains(pkg);
            Integer cCount = clonedCounts.get(pkg);
            String badge = cCount != null && cCount > 0 ? getString(R.string.catalog_cloned_badge, cCount)
                    : (item.system ? getString(R.string.system_badge) : "");
            rows.add(InventoryList.Item.catalog("catalog:" + pkg, item.app.label, pkg, badge, item.icon, checked, () -> {
                if (selectedCatalogPkgs.contains(pkg)) selectedCatalogPkgs.remove(pkg);
                else selectedCatalogPkgs.add(pkg);
                updateCatalogFilterLabels();
                updateFabText();
                render();
            }));
        }
        return filtered.size();
    }

    private void updateFabText() {
        if (add == null) return;
        if (body != null && body.isSelecting()) {
            add.setVisibility(View.GONE);
            return;
        }
        if (!selectedCatalogPkgs.isEmpty()) {
            add.setText(getString(R.string.clone_selected_count, selectedCatalogPkgs.size()));
            add.setVisibility(View.VISIBLE);
        } else if (isProfiles()) {
            add.setText(R.string.new_profile);
            add.setVisibility(View.VISIBLE);
        } else if (showsCatalogOnCurrentPage()) {
            add.setVisibility(View.GONE);
        } else {
            add.setText(R.string.add_clone_app);
            add.setVisibility(View.VISIBLE);
        }
    }

    private int renderProfilesByApp(List<InventoryList.Item> rows, String query) {
        int shown = 0;
        Set<Integer> groupedProfileIds = new HashSet<>();
        for (Inventory.Entry entry : inventory.apps) {
            if (entry.system && !Settings.systemApps(this)) continue;
            boolean appMatches = (entry.app.label + " " + entry.app.pkg).toLowerCase(Locale.ROOT).contains(query);
            List<Inventory.Profile> matched = new ArrayList<>();
            for (Inventory.Profile profile : entry.profiles) {
                groupedProfileIds.add(profile.clone.id);
                if (query.isEmpty() || appMatches || Inventory.location(this, profile).toLowerCase(Locale.ROOT).contains(query)) {
                    matched.add(profile);
                }
            }
            if (matched.isEmpty()) continue;
            shown += matched.size();
            String groupKey = "group:" + entry.app.pkg;
            boolean collapsed = collapsedGroups.contains(groupKey);
            rows.add(InventoryList.Item.groupHeader(groupKey, entry.app.label,
                    getResources().getQuantityString(R.plurals.profile_count, matched.size(), matched.size()),
                    entry, collapsed, () -> toggleGroup(groupKey)));
            if (!collapsed) {
                for (Inventory.Profile profile : matched) {
                    int count = visibleAppCount(profile);
                    rows.add(InventoryList.Item.profile(this, profile, count, java.util.Collections.emptyList(),
                            "group:" + entry.app.pkg + ":profile:" + profile.clone.id + ":" + profile.serial));
                }
            }
        }
        List<Inventory.Profile> emptyProfiles = new ArrayList<>();
        for (Inventory.Profile profile : inventory.profiles) {
            if (groupedProfileIds.contains(profile.clone.id)) continue;
            if (!query.isEmpty() && !Inventory.location(this, profile).toLowerCase(Locale.ROOT).contains(query)) continue;
            emptyProfiles.add(profile);
        }
        if (!emptyProfiles.isEmpty()) {
            shown += emptyProfiles.size();
            String emptyKey = "group:empty";
            boolean collapsed = collapsedGroups.contains(emptyKey);
            rows.add(InventoryList.Item.groupHeader(emptyKey, getString(R.string.empty_profiles),
                    getResources().getQuantityString(R.plurals.profile_count, emptyProfiles.size(), emptyProfiles.size()),
                    null, collapsed, () -> toggleGroup(emptyKey)));
            if (!collapsed) {
                for (Inventory.Profile profile : emptyProfiles) {
                    rows.add(InventoryList.Item.profile(this, profile, 0, java.util.Collections.emptyList(),
                            "group:empty:profile:" + profile.clone.id + ":" + profile.serial));
                }
            }
        }
        return shown;
    }

    private int visibleAppCount(Inventory.Profile profile) {
        int count = 0;
        for (Inventory.Entry entry : inventory.apps) {
            if ((!entry.system || Settings.systemApps(this)) && profile.packages.contains(entry.app.pkg)) count++;
        }
        return count;
    }

    private void toggleGroup(String key) {
        if (collapsedGroups.contains(key)) collapsedGroups.remove(key);
        else collapsedGroups.add(key);
        render();
    }

    private void deleteAll() {
        if (inventory == null || inventory.profiles.isEmpty()) return;
        List<Inventory.Profile> targets = new ArrayList<>(inventory.profiles);
        LinearLayout form = Ui.column(this);
        form.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), 0);
        form.addView(Ui.text(this, getResources().getQuantityString(R.plurals.delete_all_message, targets.size(), targets.size()),
                16, R.color.muted, false));
        String token = getString(R.string.delete_token);
        EditText confirm = Ui.input(this, form, getString(R.string.delete_confirmation, token));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.delete_all_question)
                .setView(scroll).setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.delete_all, null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(-1).setOnClickListener(v -> {
            if (!token.equals(confirm.getText().toString())) { confirm.setError(getString(R.string.delete_confirmation_error, token)); return; }
            dialog.dismiss();
            work(getString(R.string.deleting_profiles), () -> {
                for (Inventory.Profile profile : targets) {
                    Shell.Result result = Clones.remove(profile.clone.id, profile.serial);
                    if (!result.ok()) return new Shell.Result(-1, getString(R.string.delete_batch_failed, Inventory.location(this, profile), result.out));
                }
                return new Shell.Result(0, "");
            }, null);
        }));
        dialog.show();
    }

    private void exportDiagnostics() {
        work(getString(R.string.collecting_diagnostics), () -> { pendingReport = Diagnostics.collect(this); return new Shell.Result(0, ""); }, () -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/plain").putExtra(Intent.EXTRA_TITLE, Diagnostics.fileName());
            startActivityForResult(intent, REQUEST_EXPORT);
        }, false);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_EXPORT) return;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (pendingReport == null) {
                new MaterialAlertDialogBuilder(this).setTitle(R.string.report_unavailable)
                        .setMessage(R.string.report_unavailable_help)
                        .setPositiveButton(R.string.close, null).show();
                return;
            }
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out == null) throw new IllegalStateException("No output stream");
                out.write(pendingReport.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, R.string.diagnostics_saved, Toast.LENGTH_LONG).show();
            } catch (Exception error) {
                new MaterialAlertDialogBuilder(this).setTitle(R.string.could_not_save_diagnostics)
                        .setMessage(getString(R.string.error_details, error.toString())).setPositiveButton(R.string.close, null).show();
            }
        }
        pendingReport = null;
    }

    // Keep potentially large reports out of the saved-state Binder transaction.
    @Override public Object onRetainCustomNonConfigurationInstance() { return pendingReport; }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("homeMode", homeMode);
        state.putInt("page", currentPage);
        state.putBoolean("profiles", isProfiles());
        state.putBoolean("didAutoSwitchCatalog", didAutoSwitchCatalog);
        for (int i = 0; i < pages.length; i++) {
            state.putString("query" + i, searches[i].getText().toString());
            state.putParcelable("position" + i, pages[i].position());
        }
    }
}
