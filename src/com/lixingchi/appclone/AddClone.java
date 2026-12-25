package com.lixingchi.appclone;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

final class AddClone {
    static final class PickItem {
        final Apps.App app;
        final boolean system;
        final Drawable icon;
        final int category;
        final long installedAt;

        PickItem(Apps.App app, boolean system, Drawable icon) {
            this(app, system, icon, ApplicationInfo.CATEGORY_UNDEFINED, 0L);
        }

        PickItem(Apps.App app, boolean system, Drawable icon, int category, long installedAt) {
            this.app = app;
            this.system = system;
            this.icon = icon;
            this.category = category;
            this.installedAt = installedAt;
        }
    }

    private static final int FILTER_USER = 0, FILTER_SYSTEM = 1, FILTER_ALL = 2, FILTER_SELECTED = 3;
    private static final int SORT_AZ = 0, SORT_RECENT = 1, SORT_SELECTED = 2;
    private static final int CATEGORY_ALL = Integer.MIN_VALUE;
    private static volatile List<PickItem> preloaded;
    private static final Object PRELOAD_LOCK = new Object();

    static void clearPreload() {
        preloaded = null;
    }

    static void preloadAsync(android.content.Context context) {
        final android.content.Context appContext = context.getApplicationContext();
        new Thread(() -> {
            synchronized (PRELOAD_LOCK) {
                if (preloaded != null) return;
                preloaded = loadInstalled(appContext);
            }
        }, "picker-preload").start();
    }

    static void loadInstalledAsync(android.app.Activity activity, Consumer<List<PickItem>> onLoaded) {
        List<PickItem> cached = preloaded;
        if (cached != null) {
            onLoaded.accept(cached);
            return;
        }
        final android.content.Context appContext = activity.getApplicationContext();
        new Thread(() -> {
            List<PickItem> loaded;
            synchronized (PRELOAD_LOCK) {
                if (preloaded == null) preloaded = loadInstalled(appContext);
                loaded = preloaded;
            }
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) onLoaded.accept(loaded);
            });
        }, "catalog-load").start();
    }

    private static List<PickItem> loadInstalled(android.content.Context context) {
        List<PickItem> list = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        String selfPkg = context.getPackageName();
        for (android.content.pm.PackageInfo pkgInfo : pm.getInstalledPackages(0)) {
            ApplicationInfo info = pkgInfo.applicationInfo;
            if (info == null || info.packageName.equals(selfPkg)) continue;
            boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            Drawable icon = null;
            try { icon = pm.getApplicationIcon(info); } catch (RuntimeException ignored) { }
            list.add(new PickItem(new Apps.App(String.valueOf(pm.getApplicationLabel(info)), info.packageName, ""),
                    system, icon, info.category, pkgInfo.firstInstallTime));
        }
        list.sort((a, b) -> {
            int label = a.app.label.compareToIgnoreCase(b.app.label);
            return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
        });
        return list;
    }

    private static List<PickItem> filterForDestination(List<PickItem> all, Inventory.Profile destination) {
        if (destination == null) return new ArrayList<>(all);
        List<PickItem> out = new ArrayList<>(all.size());
        for (PickItem item : all) {
            if (!destination.packages.contains(item.app.pkg)) out.add(item);
        }
        return out;
    }

    static void chooseApp(InventoryActivity activity, Inventory.Profile destination) {
        chooseApps(activity, destination, Collections.emptySet(), null);
    }

    static void chooseApps(InventoryActivity activity, Inventory.Profile destination,
                           Set<String> preselected, Consumer<List<Apps.App>> onPicked) {
        if (activity.inventory == null) return;
        List<PickItem> cached = Settings.preloadPickerApps(activity) ? preloaded : null;
        if (cached != null) {
            picker(activity, filterForDestination(cached, destination), destination, preselected, onPicked);
            return;
        }
        final List<PickItem> apps = new ArrayList<>();
        activity.work(activity.getString(R.string.reading_available_apps), () -> {
            List<PickItem> all;
            if (Settings.preloadPickerApps(activity)) {
                synchronized (PRELOAD_LOCK) {
                    if (preloaded == null) preloaded = loadInstalled(activity.getApplicationContext());
                    all = preloaded;
                }
            } else {
                all = loadInstalled(activity);
            }
            apps.addAll(filterForDestination(all, destination));
            return new Shell.Result(0, "");
        }, () -> picker(activity, apps, destination, preselected, onPicked), false);
    }

    static void picker(InventoryActivity activity, List<PickItem> apps, Inventory.Profile destination,
                       Set<String> initialSelected, Consumer<List<Apps.App>> onPicked) {
        LinearLayout form = Ui.column(activity);
        form.setPadding(Ui.dp(activity, 20), 0, Ui.dp(activity, 20), 0);
        EditText search = Ui.search(activity, form, activity.getString(R.string.search_apps_packages));

        int userCount = 0, systemCount = 0;
        for (PickItem item : apps) if (item.system) systemCount++; else userCount++;
        final int totalUser = userCount, totalSystem = systemCount;

        HorizontalScrollView chipScroll = new HorizontalScrollView(activity);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setHorizontalFadingEdgeEnabled(true);
        chipScroll.setFadingEdgeLength(Ui.dp(activity, 16));
        chipScroll.setClipToPadding(false);
        chipScroll.setPadding(0, 0, Ui.dp(activity, 12), 0);
        ChipGroup chips = new ChipGroup(activity);
        chips.setSingleLine(true);
        chips.setSingleSelection(true);
        chips.setSelectionRequired(true);
        chips.setChipSpacingHorizontal(Ui.dp(activity, 6));
        Chip userChip = filterChip(activity, activity.getString(R.string.filter_user_apps, totalUser));
        Chip systemChip = filterChip(activity, activity.getString(R.string.filter_system_apps, totalSystem));
        Chip allChip = filterChip(activity, activity.getString(R.string.filter_all_apps, apps.size()));
        Chip selectedChip = filterChip(activity, activity.getString(R.string.filter_selected_apps, initialSelected.size()));
        userChip.setId(View.generateViewId());
        systemChip.setId(View.generateViewId());
        allChip.setId(View.generateViewId());
        selectedChip.setId(View.generateViewId());
        chips.addView(userChip);
        chips.addView(systemChip);
        chips.addView(allChip);
        chips.addView(selectedChip);
        chipScroll.addView(chips);
        form.addView(chipScroll, Ui.margins(activity, 0, 2, 0, 4));

        final int[] activeSort = new int[] { SORT_AZ };
        final int[] activeCategory = new int[] { CATEGORY_ALL };

        HorizontalScrollView toolScroll = new HorizontalScrollView(activity);
        toolScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout toolsRow = Ui.row(activity);
        Chip sortChip = new Chip(activity);
        sortChip.setCheckable(false);
        sortChip.setEnsureMinTouchTargetSize(false);
        sortChip.setText(activity.getString(R.string.picker_sort_label, activity.getString(R.string.sort_az)));
        toolsRow.addView(sortChip, Ui.margins(activity, 0, 0, 8, 0));

        Chip categoryChip = new Chip(activity);
        categoryChip.setCheckable(false);
        categoryChip.setEnsureMinTouchTargetSize(false);
        categoryChip.setText(R.string.category_all);
        toolsRow.addView(categoryChip);
        toolScroll.addView(toolsRow);
        form.addView(toolScroll, Ui.margins(activity, 0, 0, 0, 4));

        LinearLayout metaRow = Ui.row(activity);
        TextView showing = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.muted);
        metaRow.addView(showing, Ui.weight(1));
        TextView toggleAll = Ui.type(activity, activity.getString(R.string.select_all),
                com.google.android.material.R.style.TextAppearance_Material3_LabelLarge, R.color.accent);
        toggleAll.setPadding(Ui.dp(activity, 8), Ui.dp(activity, 6), Ui.dp(activity, 4), Ui.dp(activity, 6));
        toggleAll.setBackground(Ui.selectable(activity));
        metaRow.addView(toggleAll);
        form.addView(metaRow, Ui.margins(activity, 2, 0, 2, 4));

        RecyclerView list = new RecyclerView(activity);
        list.setId(R.id.picker_list);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setItemAnimator(null);
        form.addView(list, new LinearLayout.LayoutParams(-1, Ui.dp(activity, 320)));

        final Set<String> selected = new LinkedHashSet<>(initialSelected);
        final List<PickItem> shown = new ArrayList<>();
        String filterMode = Settings.pickerDefaultFilter(activity);
        int initialFilter;
        if (Settings.PICKER_FILTER_ALL.equals(filterMode)) {
            initialFilter = FILTER_ALL;
        } else if (Settings.PICKER_FILTER_REMEMBER.equals(filterMode)) {
            int saved = Settings.pickerLastFilter(activity);
            initialFilter = (saved == FILTER_SYSTEM || saved == FILTER_ALL) ? saved : FILTER_USER;
        } else {
            initialFilter = (Settings.systemApps(activity) || (totalUser == 0 && totalSystem > 0)) ? FILTER_ALL : FILTER_USER;
        }
        final int[] activeFilter = new int[] { initialFilter };
        chips.check(initialFilter == FILTER_ALL ? allChip.getId()
                : (initialFilter == FILTER_SYSTEM ? systemChip.getId() : userChip.getId()));

        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.add_clone_apps)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(onPicked != null ? R.string.done_count : (destination == null ? R.string.next : R.string.add), null)
                .create();

        final Runnable[] refreshUi = new Runnable[1];
        RecyclerView.Adapter<PickerRow> adapter = new RecyclerView.Adapter<PickerRow>() {
            @Override public int getItemCount() { return shown.size(); }
            @Override public PickerRow onCreateViewHolder(ViewGroup parent, int viewType) { return new PickerRow(activity); }
            @Override public void onBindViewHolder(PickerRow holder, int position) {
                PickItem item = shown.get(position);
                boolean checked = selected.contains(item.app.pkg);
                holder.bind(item, checked);
                holder.itemView.setOnClickListener(v -> {
                    if (selected.contains(item.app.pkg)) selected.remove(item.app.pkg);
                    else selected.add(item.app.pkg);
                    if (activeFilter[0] == FILTER_SELECTED || activeSort[0] == SORT_SELECTED) refreshUi[0].run();
                    else {
                        notifyItemChanged(holder.getAdapterPosition());
                        updateHeader(activity, selected, shown, selectedChip, toggleAll, dialog, destination, onPicked);
                    }
                });
            }
        };
        list.setAdapter(adapter);

        refreshUi[0] = () -> {
            String query = search.getText().toString().toLowerCase(Locale.ROOT).trim();
            shown.clear();
            for (PickItem item : apps) {
                if (activeFilter[0] == FILTER_USER && item.system) continue;
                if (activeFilter[0] == FILTER_SYSTEM && !item.system) continue;
                if (activeFilter[0] == FILTER_SELECTED && !selected.contains(item.app.pkg)) continue;
                if (activeCategory[0] != CATEGORY_ALL && item.category != activeCategory[0]) continue;
                if (!query.isEmpty() && !(item.app.label + " " + item.app.pkg).toLowerCase(Locale.ROOT).contains(query)) continue;
                shown.add(item);
            }
            if (activeSort[0] == SORT_RECENT) {
                shown.sort((a, b) -> {
                    int t = Long.compare(b.installedAt, a.installedAt);
                    if (t != 0) return t;
                    int label = a.app.label.compareToIgnoreCase(b.app.label);
                    return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
                });
            } else if (activeSort[0] == SORT_SELECTED) {
                shown.sort((a, b) -> {
                    int s = Boolean.compare(selected.contains(b.app.pkg), selected.contains(a.app.pkg));
                    if (s != 0) return s;
                    int label = a.app.label.compareToIgnoreCase(b.app.label);
                    return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
                });
            } else {
                shown.sort((a, b) -> {
                    int label = a.app.label.compareToIgnoreCase(b.app.label);
                    return label != 0 ? label : a.app.pkg.compareTo(b.app.pkg);
                });
            }
            showing.setText(activity.getString(R.string.picker_showing_count, shown.size()));
            boolean hasDefinedCategory = false;
            for (PickItem item : apps) {
                if (activeFilter[0] == FILTER_USER && item.system) continue;
                if (activeFilter[0] == FILTER_SYSTEM && !item.system) continue;
                if (activeFilter[0] == FILTER_SELECTED && !selected.contains(item.app.pkg)) continue;
                if (item.category != ApplicationInfo.CATEGORY_UNDEFINED) { hasDefinedCategory = true; break; }
            }
            categoryChip.setVisibility(hasDefinedCategory || activeCategory[0] != CATEGORY_ALL ? View.VISIBLE : View.GONE);
            adapter.notifyDataSetChanged();
            updateHeader(activity, selected, shown, selectedChip, toggleAll, dialog, destination, onPicked);
        };

        sortChip.setOnClickListener(v -> {
            androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(activity, v);
            menu.getMenu().add(0, SORT_AZ, 0, R.string.sort_az);
            menu.getMenu().add(0, SORT_RECENT, 1, R.string.sort_recent);
            menu.getMenu().add(0, SORT_SELECTED, 2, R.string.sort_selected_first);
            menu.setOnMenuItemClickListener(item -> {
                activeSort[0] = item.getItemId();
                sortChip.setText(activity.getString(R.string.picker_sort_label, item.getTitle()));
                refreshUi[0].run();
                return true;
            });
            menu.show();
        });

        categoryChip.setOnClickListener(v -> {
            java.util.Map<Integer, Integer> counts = new java.util.LinkedHashMap<>();
            for (PickItem item : apps) {
                if (activeFilter[0] == FILTER_USER && item.system) continue;
                if (activeFilter[0] == FILTER_SYSTEM && !item.system) continue;
                if (activeFilter[0] == FILTER_SELECTED && !selected.contains(item.app.pkg)) continue;
                counts.put(item.category, counts.getOrDefault(item.category, 0) + 1);
            }
            List<Integer> cats = new ArrayList<>(counts.keySet());
            cats.sort((a, b) -> categoryTitle(activity, a).compareToIgnoreCase(categoryTitle(activity, b)));
            androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(activity, v);
            menu.getMenu().add(0, 0, 0, R.string.category_all);
            for (int i = 0; i < cats.size(); i++) {
                int cat = cats.get(i);
                menu.getMenu().add(0, i + 1, i + 1, activity.getString(R.string.category_count,
                        categoryTitle(activity, cat), counts.get(cat)));
            }
            menu.setOnMenuItemClickListener(item -> {
                int idx = item.getItemId();
                if (idx == 0) {
                    activeCategory[0] = CATEGORY_ALL;
                    categoryChip.setText(R.string.category_all);
                } else {
                    int cat = cats.get(idx - 1);
                    activeCategory[0] = cat;
                    categoryChip.setText(categoryTitle(activity, cat));
                }
                refreshUi[0].run();
                return true;
            });
            menu.show();
        });

        chips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == userChip.getId()) activeFilter[0] = FILTER_USER;
            else if (id == systemChip.getId()) activeFilter[0] = FILTER_SYSTEM;
            else if (id == allChip.getId()) activeFilter[0] = FILTER_ALL;
            else if (id == selectedChip.getId()) activeFilter[0] = FILTER_SELECTED;
            if (activeFilter[0] != FILTER_SELECTED) Settings.pickerLastFilter(activity, activeFilter[0]);
            if (activeCategory[0] != CATEGORY_ALL) {
                boolean hasCat = false;
                for (PickItem item : apps) {
                    if (activeFilter[0] == FILTER_USER && item.system) continue;
                    if (activeFilter[0] == FILTER_SYSTEM && !item.system) continue;
                    if (activeFilter[0] == FILTER_SELECTED && !selected.contains(item.app.pkg)) continue;
                    if (item.category == activeCategory[0]) { hasCat = true; break; }
                }
                if (!hasCat) {
                    activeCategory[0] = CATEGORY_ALL;
                    categoryChip.setText(R.string.category_all);
                }
            }
            refreshUi[0].run();
        });

        toggleAll.setOnClickListener(v -> {
            boolean allChecked = !shown.isEmpty();
            for (PickItem item : shown) if (!selected.contains(item.app.pkg)) { allChecked = false; break; }
            for (PickItem item : shown) {
                if (allChecked) selected.remove(item.app.pkg);
                else selected.add(item.app.pkg);
            }
            refreshUi[0].run();
        });

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { refreshUi[0].run(); }
            public void afterTextChanged(Editable s) {}
        });

        refreshUi[0].run();
        dialog.setOnShowListener(unused -> {
            refreshUi[0].run();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                List<Apps.App> chosen = new ArrayList<>();
                for (PickItem item : apps) if (selected.contains(item.app.pkg)) chosen.add(item.app);
                if (chosen.isEmpty() && onPicked == null) return;
                dialog.dismiss();
                if (onPicked != null) onPicked.accept(chosen);
                else if (destination == null) chooseProfiles(activity, chosen);
                else installBatch(activity, chosen, Collections.singletonList(destination));
            });
        });
        dialog.show();
        if (apps.isEmpty()) search.setHint(R.string.no_available_apps);
    }

    private static void updateHeader(InventoryActivity activity, Set<String> selected, List<PickItem> shown,
                                     Chip selectedChip, TextView toggleAll, AlertDialog dialog,
                                     Inventory.Profile destination, Consumer<List<Apps.App>> onPicked) {
        selectedChip.setText(activity.getString(R.string.filter_selected_apps, selected.size()));
        boolean allChecked = !shown.isEmpty();
        for (PickItem item : shown) if (!selected.contains(item.app.pkg)) { allChecked = false; break; }
        toggleAll.setText(allChecked ? R.string.clear_selection : R.string.select_all);
        toggleAll.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) {
            positive.setEnabled(onPicked != null || !selected.isEmpty());
            if (onPicked != null) {
                positive.setText(activity.getString(R.string.done_count, selected.size()));
            } else if (destination == null) {
                positive.setText(selected.isEmpty() ? activity.getString(R.string.next)
                        : activity.getString(R.string.next_count, selected.size()));
            } else {
                positive.setText(selected.isEmpty() ? activity.getString(R.string.add)
                        : activity.getString(R.string.add_apps_count, selected.size()));
            }
        }
    }

    private static Chip filterChip(InventoryActivity activity, String label) {
        Chip chip = new Chip(activity);
        chip.setText(label);
        chip.setCheckable(true);
        chip.setEnsureMinTouchTargetSize(false);
        return chip;
    }

    private static final class PickerRow extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title, pkg, badge;
        final MaterialCheckBox check;

        PickerRow(InventoryActivity activity) {
            super(Ui.column(activity));
            LinearLayout root = (LinearLayout) itemView;
            root.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            LinearLayout line = Ui.row(activity);
            line.setPadding(Ui.dp(activity, 4), Ui.dp(activity, 8), Ui.dp(activity, 4), Ui.dp(activity, 8));
            line.setBackground(Ui.selectable(activity));

            icon = new ImageView(activity);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            line.addView(icon, new LinearLayout.LayoutParams(Ui.dp(activity, 36), Ui.dp(activity, 36)));

            LinearLayout labels = Ui.column(activity);
            LinearLayout titleRow = Ui.row(activity);
            title = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_TitleMedium, R.color.ink);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1);
            titleRow.addView(title, titleParams);

            badge = Ui.type(activity, activity.getString(R.string.system_badge),
                    com.google.android.material.R.style.TextAppearance_Material3_LabelSmall, R.color.accent);
            badge.setId(R.id.row_badge);
            badge.setBackground(Ui.shape(activity, R.color.surface, 6));
            badge.setPadding(Ui.dp(activity, 6), Ui.dp(activity, 2), Ui.dp(activity, 6), Ui.dp(activity, 2));
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(-2, -2);
            badgeParams.setMarginStart(Ui.dp(activity, 6));
            titleRow.addView(badge, badgeParams);

            pkg = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.muted);
            pkg.setMaxLines(1);
            pkg.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            labels.addView(titleRow);
            labels.addView(pkg);
            line.addView(labels, Ui.weightWithStart(activity, 1, 10));

            check = new MaterialCheckBox(activity);
            check.setId(R.id.row_check);
            check.setClickable(false);
            check.setFocusable(false);
            line.addView(check);

            root.addView(line);
            root.addView(Ui.divider(activity, 46));
        }

        void bind(PickItem item, boolean checked) {
            icon.setImageDrawable(item.icon);
            icon.setVisibility(item.icon != null ? View.VISIBLE : View.INVISIBLE);
            title.setText(item.app.label);
            pkg.setText(item.app.pkg);
            badge.setVisibility(item.system ? View.VISIBLE : View.GONE);
            check.setChecked(checked);
        }
    }

    static void chooseProfile(InventoryActivity activity, Apps.App app) {
        chooseProfiles(activity, Collections.singletonList(app));
    }

    static void chooseProfiles(InventoryActivity activity, List<Apps.App> apps) {
        chooseProfiles(activity, apps, null);
    }

    static void chooseProfiles(InventoryActivity activity, List<Apps.App> apps, Runnable onConfirmed) {
        if (activity.inventory == null) { activity.refresh(); return; }
        List<Inventory.Profile> profiles = activity.inventory.profiles;
        if (profiles.isEmpty()) {
            confirmCloneAndCreateProfiles(activity, apps, onConfirmed);
            return;
        }
        LinearLayout form = Ui.column(activity);
        form.setPadding(Ui.dp(activity, 20), 0, Ui.dp(activity, 20), 0);

        StringBuilder appNames = new StringBuilder();
        for (int i = 0; i < apps.size(); i++) {
            if (i > 0) appNames.append(", ");
            appNames.append(apps.get(i).label);
        }
        TextView summary = Ui.text(activity,
                activity.getString(R.string.selected_apps_summary, apps.size(), appNames.toString()),
                13, R.color.muted, false);
        form.addView(summary, Ui.margins(activity, 0, 4, 0, 8));

        Set<Integer> selectedIds = new LinkedHashSet<>();

        RecyclerView list = new RecyclerView(activity);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setItemAnimator(null);
        int listHeight = Math.min(Ui.dp(activity, 280), Math.max(Ui.dp(activity, 80), Ui.dp(activity, 68) * profiles.size()));
        form.addView(list, new LinearLayout.LayoutParams(-1, listHeight));

        Button newProfilesBtn = Ui.quiet(activity, activity.getString(R.string.create_new_profiles_action));
        form.addView(newProfilesBtn, Ui.margins(activity, 0, 8, 0, 0));

        String titleText = apps.size() == 1
                ? activity.getString(R.string.add_app_to, Ui.bidi(activity, apps.get(0).label))
                : activity.getString(R.string.add_apps_to_title,
                        activity.getResources().getQuantityString(R.plurals.app_count, apps.size(), apps.size()));

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(titleText)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.install, null)
                .create();

        Runnable updateConfirm = () -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) {
                positive.setEnabled(!selectedIds.isEmpty());
                positive.setText(selectedIds.isEmpty() ? activity.getString(R.string.install)
                        : activity.getString(R.string.install_into_profiles, selectedIds.size()));
            }
        };

        list.setAdapter(new RecyclerView.Adapter<ProfilePickRow>() {
            @Override public int getItemCount() { return profiles.size(); }
            @Override public ProfilePickRow onCreateViewHolder(ViewGroup parent, int viewType) { return new ProfilePickRow(activity); }
            @Override public void onBindViewHolder(ProfilePickRow holder, int position) {
                Inventory.Profile profile = profiles.get(position);
                int already = 0;
                for (Apps.App app : apps) if (profile.packages.contains(app.pkg)) already++;
                boolean allInstalled = already == apps.size();
                String runState = activity.getString(profile.clone.running ? R.string.running : R.string.stopped);
                String subtitle = allInstalled
                        ? activity.getString(R.string.all_already_installed)
                        : already > 0
                                ? activity.getString(R.string.profile_picker_installed,
                                        Inventory.location(activity, profile), runState,
                                        activity.getString(R.string.already_installed_count, already))
                                : activity.getString(R.string.profile_picker_item,
                                        Inventory.location(activity, profile), runState);
                holder.bind(profile.clone.name, subtitle, selectedIds.contains(profile.clone.id), !allInstalled);
                holder.itemView.setOnClickListener(v -> {
                    if (allInstalled) return;
                    if (selectedIds.contains(profile.clone.id)) selectedIds.remove(profile.clone.id);
                    else selectedIds.add(profile.clone.id);
                    notifyItemChanged(holder.getAdapterPosition());
                    updateConfirm.run();
                });
            }
        });

        newProfilesBtn.setOnClickListener(v -> {
            List<Inventory.Profile> chosen = collectProfiles(profiles, selectedIds);
            dialog.dismiss();
            if (onConfirmed != null) onConfirmed.run();
            create(activity, apps, chosen);
        });

        dialog.setOnShowListener(unused -> {
            updateConfirm.run();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                List<Inventory.Profile> chosen = collectProfiles(profiles, selectedIds);
                if (chosen.isEmpty()) return;
                dialog.dismiss();
                if (onConfirmed != null) onConfirmed.run();
                installBatch(activity, apps, chosen);
            });
        });
        dialog.show();
    }

    private static void confirmCloneAndCreateProfiles(InventoryActivity activity, List<Apps.App> apps, Runnable onConfirmed) {
        LinearLayout form = Ui.column(activity);
        form.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 8), Ui.dp(activity, 24), Ui.dp(activity, 8));
        form.addView(Ui.text(activity, activity.getString(R.string.confirm_clone_no_profiles_message), 14, R.color.muted, false));

        LinearLayout listBox = Ui.column(activity);
        for (Apps.App app : apps) {
            LinearLayout row = Ui.row(activity);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            Drawable icon = appIcon(activity, app.pkg);
            if (icon != null) {
                ImageView iv = new ImageView(activity);
                iv.setImageDrawable(icon);
                int sz = Ui.dp(activity, 32);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
                lp.setMarginEnd(Ui.dp(activity, 12));
                row.addView(iv, lp);
            }
            LinearLayout labels = Ui.column(activity);
            labels.addView(Ui.type(activity, app.label,
                    com.google.android.material.R.style.TextAppearance_Material3_BodyMedium, R.color.ink));
            TextView pkgView = Ui.type(activity, app.pkg,
                    com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.muted);
            pkgView.setSingleLine(true);
            pkgView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            labels.addView(pkgView);
            row.addView(labels, Ui.weight(1));
            listBox.addView(row, Ui.margins(activity, 0, 8, 0, 0));
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(listBox);
        form.addView(scroll, Ui.margins(activity, 0, 8, 0, 0));

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.confirm_clone_create_profiles_title)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm_clone_create_profiles_action, (d, which) -> {
                    if (onConfirmed != null) onConfirmed.run();
                    create(activity, apps, Collections.emptyList());
                })
                .show();
    }

    private static List<Inventory.Profile> collectProfiles(List<Inventory.Profile> profiles, Set<Integer> ids) {
        List<Inventory.Profile> out = new ArrayList<>();
        for (Inventory.Profile profile : profiles) if (ids.contains(profile.clone.id)) out.add(profile);
        return out;
    }

    private static final class ProfilePickRow extends RecyclerView.ViewHolder {
        final TextView title, subtitle;
        final MaterialCheckBox check;

        ProfilePickRow(InventoryActivity activity) {
            super(Ui.column(activity));
            LinearLayout root = (LinearLayout) itemView;
            root.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            LinearLayout line = Ui.row(activity);
            line.setPadding(Ui.dp(activity, 4), Ui.dp(activity, 8), Ui.dp(activity, 4), Ui.dp(activity, 8));
            line.setBackground(Ui.selectable(activity));
            LinearLayout labels = Ui.column(activity);
            title = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_TitleMedium, R.color.ink);
            subtitle = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.muted);
            labels.addView(title);
            labels.addView(subtitle);
            line.addView(labels, Ui.weight(1));
            check = new MaterialCheckBox(activity);
            check.setClickable(false);
            check.setFocusable(false);
            line.addView(check);
            root.addView(line);
            root.addView(Ui.divider(activity));
        }

        void bind(String name, String detail, boolean checked, boolean enabled) {
            title.setText(name);
            subtitle.setText(detail);
            check.setChecked(checked);
            check.setEnabled(enabled);
            itemView.setEnabled(enabled);
            itemView.setAlpha(enabled ? 1f : 0.45f);
        }
    }

    private static void installBatch(InventoryActivity activity, List<Apps.App> apps, List<Inventory.Profile> profiles) {
        String message = (apps.size() == 1 && profiles.size() == 1)
                ? activity.getString(R.string.add_clone_message,
                        Ui.bidi(activity, apps.get(0).label), Inventory.location(activity, profiles.get(0)))
                : activity.getString(R.string.add_apps_confirm_message,
                        activity.getResources().getQuantityString(R.plurals.app_count, apps.size(), apps.size()),
                        activity.getResources().getQuantityString(R.plurals.profile_count, profiles.size(), profiles.size()));
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.add_clone_question)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.add, (dialog, which) -> {
                    final List<CloneApps.Target> toPin = Collections.synchronizedList(new ArrayList<>());
                    activity.work(
                            activity.getString(apps.size() == 1 && profiles.size() == 1 ? R.string.adding_clone : R.string.adding_apps_batch),
                            () -> {
                                int total = 0;
                                for (Inventory.Profile profile : profiles) {
                                    for (Apps.App app : apps) if (!profile.packages.contains(app.pkg)) total++;
                                }
                                int step = 0;
                                for (Inventory.Profile profile : profiles) {
                                    for (Apps.App app : apps) {
                                        if (profile.packages.contains(app.pkg)) continue;
                                        step++;
                                        if (total > 1) activity.updateWorkMessage(activity.getString(R.string.adding_progress, step, total));
                                        Shell.Result res = Apps.change(profile.clone.id, profile.serial, app.pkg, Apps.Action.INSTALL);
                                        if (!res.ok()) return res;
                                        if (Settings.autoPin(activity)) {
                                            toPin.add(new CloneApps.Target(profile.clone.id, profile.clone.name, app, profile.serial));
                                        }
                                    }
                                }
                                return new Shell.Result(0, "");
                            }, () -> pinBatch(activity, toPin));
                }).show();
    }

    static void create(InventoryActivity activity, Apps.App app) {
        create(activity, app == null ? Collections.emptyList() : Collections.singletonList(app), Collections.emptyList());
    }

    private static final class ProfilePlan {
        final List<String> names;
        final List<Apps.App> apps;
        ProfilePlan(List<String> names, List<Apps.App> apps) { this.names = names; this.apps = apps; }
    }

    private static final class AppPlanCard {
        final Apps.App app;
        final EditText name, count;
        final MaterialCheckBox append, format;
        final TextView preview;
        boolean manualAppend;

        AppPlanCard(InventoryActivity activity, LinearLayout parent, Apps.App app, Runnable onChange) {
            this.app = app;
            LinearLayout card = Ui.column(activity);
            card.setPadding(Ui.dp(activity, 12), Ui.dp(activity, 10), Ui.dp(activity, 12), Ui.dp(activity, 6));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(Ui.dp(activity, 16));
            bg.setStroke(Ui.dp(activity, 1), com.google.android.material.color.MaterialColors.getColor(activity,
                    com.google.android.material.R.attr.colorOutlineVariant, Ui.color(activity, R.color.line)));
            card.setBackground(bg);
            LinearLayout header = Ui.row(activity);
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);
            Drawable icon = appIcon(activity, app.pkg);
            if (icon != null) {
                ImageView iv = new ImageView(activity);
                iv.setImageDrawable(icon);
                int sz = Ui.dp(activity, 28);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
                lp.setMarginEnd(Ui.dp(activity, 10));
                header.addView(iv, lp);
            }
            header.addView(Ui.type(activity, app.label,
                    com.google.android.material.R.style.TextAppearance_Material3_TitleSmall, R.color.ink), Ui.weight(1));
            card.addView(header, Ui.margins(activity, 0, 0, 0, 4));
            name = Ui.input(activity, card, activity.getString(R.string.profile_name));
            name.setText(Settings.defaultProfileName(activity));
            count = Ui.input(activity, card, activity.getString(R.string.profile_quantity));
            count.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            count.setText("1");
            ChipGroup presets = new ChipGroup(activity);
            presets.setSingleLine(true);
            presets.setChipSpacingHorizontal(Ui.dp(activity, 6));
            for (final int value : new int[] {1, 2, 3, 5}) {
                Chip chip = new Chip(activity);
                chip.setText(Integer.toString(value));
                chip.setCheckable(false);
                chip.setEnsureMinTouchTargetSize(false);
                chip.setOnClickListener(v -> count.setText(Integer.toString(value)));
                presets.addView(chip);
            }
            card.addView(presets, Ui.margins(activity, 0, 0, 0, 4));
            append = new MaterialCheckBox(activity);
            append.setText(R.string.append_numbering);
            card.addView(append);
            format = new MaterialCheckBox(activity);
            format.setText(R.string.format_app_profile_name);
            card.addView(format);
            preview = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.accent);
            card.addView(preview, Ui.margins(activity, 2, 0, 2, 4));
            parent.addView(card, Ui.margins(activity, 0, 4, 0, 8));

            append.setOnClickListener(v -> manualAppend = true);
            append.setOnCheckedChangeListener((b, c) -> onChange.run());
            format.setOnCheckedChangeListener((b, c) -> onChange.run());
            name.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) { onChange.run(); }
                public void afterTextChanged(Editable s) {}
            });
            count.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                    try {
                        int n = Integer.parseInt(s.toString().trim());
                        if (!manualAppend && n > 1 && !append.isChecked()) append.setChecked(true);
                    } catch (NumberFormatException ignored) { }
                    onChange.run();
                }
                public void afterTextChanged(Editable s) {}
            });
        }

        List<String> resolve(List<Clones.Clone> taken) {
            return resolveProfileNames(name.getText().toString(), Integer.parseInt(count.getText().toString().trim()),
                    append.isChecked(), format.isChecked(), Collections.singletonList(app), taken);
        }
    }

    static List<List<String>> resolvePerAppNames(List<String> bases, List<Integer> counts, List<Boolean> appends,
                                                 List<Boolean> formats, List<Apps.App> apps, List<Clones.Clone> existing) {
        List<Clones.Clone> taken = new ArrayList<>(existing);
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < apps.size(); i++) {
            List<String> names = resolveProfileNames(bases.get(i), counts.get(i), appends.get(i), formats.get(i),
                    Collections.singletonList(apps.get(i)), taken);
            for (String n : names) taken.add(new Clones.Clone(-1, n, ""));
            out.add(names);
        }
        return out;
    }

    static void create(InventoryActivity activity, List<Apps.App> initialApps, List<Inventory.Profile> alsoInstallInto) {
        final List<Apps.App> starterApps = new ArrayList<>(initialApps);
        LinearLayout form = Ui.column(activity);
        form.setPadding(Ui.dp(activity, 24), 0, Ui.dp(activity, 24), 0);

        com.google.android.material.materialswitch.MaterialSwitch customize =
                new com.google.android.material.materialswitch.MaterialSwitch(activity);
        customize.setText(R.string.customize_each_app);
        customize.setMinHeight(Ui.dp(activity, 48));
        form.addView(customize, new LinearLayout.LayoutParams(-1, -2));
        TextView customizeHelp = Ui.text(activity, activity.getString(R.string.customize_each_app_help), 13, R.color.muted, false);
        form.addView(customizeHelp, Ui.margins(activity, 0, 0, 0, 6));

        LinearLayout perAppBox = Ui.column(activity);
        perAppBox.setVisibility(View.GONE);
        form.addView(perAppBox);
        List<AppPlanCard> cards = new ArrayList<>();

        LinearLayout sharedBox = Ui.column(activity);
        form.addView(sharedBox);

        EditText name = Ui.input(activity, sharedBox, activity.getString(R.string.profile_name));
        name.setText(Settings.defaultProfileName(activity));

        EditText count = Ui.input(activity, sharedBox, activity.getString(R.string.profile_quantity));
        count.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        count.setText("1");

        ChipGroup presets = new ChipGroup(activity);
        presets.setSingleLine(true);
        presets.setChipSpacingHorizontal(Ui.dp(activity, 6));
        int[] presetValues = new int[] {1, 2, 3, 5, 10};
        for (final int value : presetValues) {
            Chip chip = new Chip(activity);
            chip.setText(Integer.toString(value));
            chip.setCheckable(false);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setOnClickListener(v -> count.setText(Integer.toString(value)));
            presets.addView(chip);
        }
        sharedBox.addView(presets, Ui.margins(activity, 0, 0, 0, 4));

        MaterialCheckBox append = new MaterialCheckBox(activity);
        append.setText(R.string.append_numbering);
        append.setChecked(false);
        sharedBox.addView(append);

        MaterialCheckBox formatWithApp = new MaterialCheckBox(activity);
        formatWithApp.setText(R.string.format_app_profile_name);
        formatWithApp.setChecked(false);
        formatWithApp.setVisibility(starterApps.isEmpty() ? View.GONE : View.VISIBLE);
        sharedBox.addView(formatWithApp);

        TextView preview = Ui.type(activity, "", com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.accent);
        sharedBox.addView(preview, Ui.margins(activity, 2, 2, 2, 8));

        Runnable updateCardPreviews = () -> {
            List<Clones.Clone> taken = new ArrayList<>();
            if (activity.inventory != null) for (Inventory.Profile p : activity.inventory.profiles) taken.add(p.clone);
            for (AppPlanCard card : cards) {
                try {
                    List<String> names = card.resolve(taken);
                    for (String n : names) taken.add(new Clones.Clone(-1, n, ""));
                    card.preview.setText(names.size() <= 3
                            ? activity.getString(R.string.profile_name_preview, TextUtils.join(", ", names))
                            : activity.getString(R.string.profile_name_preview_more,
                                    TextUtils.join(", ", names.subList(0, 3)), names.size()));
                    card.preview.setVisibility(View.VISIBLE);
                } catch (IllegalArgumentException error) {
                    card.preview.setVisibility(View.GONE);
                }
            }
        };
        Runnable rebuildCards = () -> {
            perAppBox.removeAllViews();
            cards.clear();
            if (!customize.isChecked()) return;
            for (Apps.App app : starterApps) cards.add(new AppPlanCard(activity, perAppBox, app, () -> updateCardPreviews.run()));
            updateCardPreviews.run();
        };
        Runnable applyCustomizeMode = () -> {
            boolean available = starterApps.size() >= 2;
            customize.setVisibility(available ? View.VISIBLE : View.GONE);
            customizeHelp.setVisibility(available ? View.VISIBLE : View.GONE);
            if (!available && customize.isChecked()) customize.setChecked(false);
            boolean on = available && customize.isChecked();
            sharedBox.setVisibility(on ? View.GONE : View.VISIBLE);
            perAppBox.setVisibility(on ? View.VISIBLE : View.GONE);
            rebuildCards.run();
        };
        customize.setOnCheckedChangeListener((b, c) -> applyCustomizeMode.run());

        Button starterBtn = Ui.quiet(activity, "");
        Runnable updateStarterLabel = () -> {
            if (starterApps.isEmpty()) starterBtn.setText(R.string.starter_apps_button);
            else starterBtn.setText(activity.getString(R.string.starter_apps_selected,
                    activity.getResources().getQuantityString(R.plurals.app_count, starterApps.size(), starterApps.size())));
            formatWithApp.setVisibility(starterApps.isEmpty() ? View.GONE : View.VISIBLE);
            if (starterApps.isEmpty()) formatWithApp.setChecked(false);
            applyCustomizeMode.run();
        };
        updateStarterLabel.run();
        form.addView(starterBtn, Ui.margins(activity, 0, 0, 0, 8));

        String help = activity.getString(R.string.create_profiles_help);
        if (Shell.isShizukuAdbMode()) {
            help = help + "\n\n" + activity.getString(R.string.shizuku_clone_limit_note);
        }
        TextView helpView = Ui.text(activity, starterApps.size() == 1
                ? activity.getString(R.string.create_profiles_app_help, help, Ui.bidi(activity, starterApps.get(0).label))
                : help, 14, R.color.muted, false);
        form.addView(helpView);

        final boolean[] manualAppend = new boolean[] { false };
        append.setOnClickListener(v -> manualAppend[0] = true);

        Runnable updatePreview = () -> {
            try {
                int n = Integer.parseInt(count.getText().toString().trim());
                List<Clones.Clone> existing = new ArrayList<>();
                if (activity.inventory != null) for (Inventory.Profile p : activity.inventory.profiles) existing.add(p.clone);
                List<String> names = resolveProfileNames(name.getText().toString(), n, append.isChecked(),
                        formatWithApp.isChecked(), starterApps, existing);
                if (names.size() <= 3) {
                    preview.setText(activity.getString(R.string.profile_name_preview, TextUtils.join(", ", names)));
                } else {
                    preview.setText(activity.getString(R.string.profile_name_preview_more,
                            TextUtils.join(", ", names.subList(0, 3)), names.size()));
                }
                preview.setVisibility(View.VISIBLE);
            } catch (IllegalArgumentException error) {
                preview.setVisibility(View.GONE);
            }
        };

        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { updatePreview.run(); }
            public void afterTextChanged(Editable s) {}
        });
        count.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                try {
                    int n = Integer.parseInt(s.toString().trim());
                    if (!manualAppend[0] && n > 1 && !append.isChecked()) append.setChecked(true);
                } catch (NumberFormatException ignored) { }
                updatePreview.run();
            }
            public void afterTextChanged(Editable s) {}
        });
        append.setOnCheckedChangeListener((btn, checked) -> updatePreview.run());
        formatWithApp.setOnCheckedChangeListener((btn, checked) -> updatePreview.run());
        updatePreview.run();

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(form);
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.new_profile)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(starterApps.isEmpty() && alsoInstallInto.isEmpty() ? R.string.create : R.string.create_and_install, null)
                .create();

        starterBtn.setOnClickListener(v -> {
            Set<String> pre = new LinkedHashSet<>();
            for (Apps.App a : starterApps) pre.add(a.pkg);
            chooseApps(activity, null, pre, picked -> {
                starterApps.clear();
                starterApps.addAll(picked);
                updateStarterLabel.run();
                updatePreview.run();
                Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (pos != null) pos.setText(starterApps.isEmpty() && alsoInstallInto.isEmpty() ? R.string.create : R.string.create_and_install);
            });
        });

        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<ProfilePlan> plans = new ArrayList<>();
            if (activity.inventory == null) {
                count.setError(activity.getString(R.string.invalid_profile_input, activity.getString(R.string.refresh_profiles_first)));
                return;
            }
            List<Clones.Clone> existing = new ArrayList<>();
            for (Inventory.Profile profile : activity.inventory.profiles) existing.add(profile.clone);
            if (customize.isChecked() && !cards.isEmpty()) {
                List<Clones.Clone> taken = new ArrayList<>(existing);
                for (AppPlanCard card : cards) {
                    try {
                        List<String> names = card.resolve(taken);
                        for (String n : names) taken.add(new Clones.Clone(-1, n, ""));
                        plans.add(new ProfilePlan(names, Collections.singletonList(card.app)));
                    } catch (IllegalArgumentException error) {
                        card.count.setError(activity.getString(R.string.invalid_profile_input, error.getMessage()));
                        return;
                    }
                }
            } else {
                try {
                    plans.add(new ProfilePlan(resolveProfileNames(name.getText().toString(),
                            Integer.parseInt(count.getText().toString().trim()),
                            append.isChecked(), formatWithApp.isChecked(), starterApps, existing), new ArrayList<>(starterApps)));
                } catch (IllegalArgumentException error) {
                    count.setError(activity.getString(R.string.invalid_profile_input, error.getMessage()));
                    return;
                }
            }
            dialog.dismiss();
            final List<CloneApps.Target> toPin = Collections.synchronizedList(new ArrayList<>());
            activity.work(activity.getString(R.string.creating_profiles), () -> {
                int made = 0;
                int totalInstalls = 0;
                for (ProfilePlan plan : plans) totalInstalls += plan.names.size() * plan.apps.size();
                for (Inventory.Profile ep : alsoInstallInto) {
                    for (Apps.App a : starterApps) if (!ep.packages.contains(a.pkg)) totalInstalls++;
                }
                int installStep = 0;
                for (ProfilePlan plan : plans) for (String profileName : plan.names) {
                    int id = Clones.create(profileName);
                    if (id < 0) return new Shell.Result(-1, activity.getResources().getQuantityString(
                            R.plurals.create_profiles_failed, made, made, Clones.lastCreateError));
                    made++;
                    try {
                        long serial = Inventory.serial(activity, id);
                        synchronized (Clones.class) {
                            Shell.Result checked = Clones.verify(id, serial, Shell::root);
                            if (!checked.ok()) throw new IllegalStateException(checked.out);
                            Shell.Result started = Clones.setRunning(id, true);
                            if (!started.ok()) throw new IllegalStateException(started.out);
                        }
                        for (Apps.App app : plan.apps) {
                            installStep++;
                            if (totalInstalls > 1) {
                                activity.updateWorkMessage(activity.getString(R.string.adding_progress, installStep, totalInstalls));
                            }
                            Shell.Result installed = Apps.change(id, serial, app.pkg, Apps.Action.INSTALL);
                            if (!installed.ok()) throw new IllegalStateException(installed.out);
                            if (Settings.autoPin(activity)) toPin.add(new CloneApps.Target(id, profileName, app, serial));
                        }
                    } catch (RuntimeException error) {
                        return new Shell.Result(-1, activity.getResources().getQuantityString(
                                R.plurals.profile_setup_failed, made, made, Integer.toString(id), error.toString()));
                    }
                }
                for (Inventory.Profile existingProfile : alsoInstallInto) {
                    for (Apps.App app : starterApps) {
                        if (existingProfile.packages.contains(app.pkg)) continue;
                        installStep++;
                        if (totalInstalls > 1) {
                            activity.updateWorkMessage(activity.getString(R.string.adding_progress, installStep, totalInstalls));
                        }
                        Shell.Result installed = Apps.change(existingProfile.clone.id, existingProfile.serial, app.pkg, Apps.Action.INSTALL);
                        if (!installed.ok()) return installed;
                        if (Settings.autoPin(activity)) {
                            toPin.add(new CloneApps.Target(existingProfile.clone.id, existingProfile.clone.name, app, existingProfile.serial));
                        }
                    }
                }
                return new Shell.Result(0, "");
            }, () -> {
                pinBatch(activity, toPin);
                if (!Settings.prefix(activity) && !Settings.shortcutTipShown(activity) && activity.body != null) {
                    Settings.shortcutTipShown(activity, true);
                    com.google.android.material.snackbar.Snackbar.make(activity.body,
                            R.string.shortcut_tip_message, com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                            .setAction(R.string.settings, btn -> activity.startActivity(
                                    new android.content.Intent(activity, SettingsActivity.class)))
                            .show();
                }
            });
        }));
        dialog.show();
    }

    static String categoryTitle(android.content.Context context, int category) {
        if (category == ApplicationInfo.CATEGORY_UNDEFINED) return context.getString(R.string.category_other);
        CharSequence title = ApplicationInfo.getCategoryTitle(context, category);
        return title == null || title.length() == 0 ? context.getString(R.string.category_other) : title.toString();
    }

    private static List<String> resolveProfileNames(String base, int count, boolean append, boolean formatWithApp,
                                                    List<Apps.App> starterApps, List<Clones.Clone> existing) {
        if (!formatWithApp || starterApps.isEmpty()) return Clones.names(base, count, append, existing);
        String appLabel = starterApps.get(0).label;
        String prefix = appLabel + " (";
        List<Clones.Clone> unwrapped = new ArrayList<>();
        for (Clones.Clone c : existing) {
            if (c.name != null && c.name.startsWith(prefix) && c.name.endsWith(")")) {
                String inner = c.name.substring(prefix.length(), c.name.length() - 1);
                unwrapped.add(new Clones.Clone(c.id, inner, ""));
            }
        }
        List<String> raw = Clones.names(base, count, append, unwrapped);
        List<String> out = new ArrayList<>(raw.size());
        for (String item : raw) out.add(prefix + item + ")");
        return out;
    }

    private static Drawable appIcon(InventoryActivity activity, String pkg) {
        try { return activity.getPackageManager().getApplicationIcon(pkg); }
        catch (PackageManager.NameNotFoundException ignored) { return null; }
    }

    private static void pinBatch(InventoryActivity activity, List<CloneApps.Target> targets) {
        if (targets.isEmpty() || activity.isFinishing() || activity.isDestroyed()) return;
        if (targets.size() == 1) {
            Shortcuts.pin(activity, targets.get(0));
            return;
        }
        LinearLayout form = Ui.column(activity);
        form.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 8), Ui.dp(activity, 24), Ui.dp(activity, 8));
        form.addView(Ui.text(activity, activity.getString(R.string.pin_shortcuts_help), 14, R.color.muted, false));
        LinearLayout rows = Ui.column(activity);
        for (CloneApps.Target target : targets) {
            LinearLayout row = Ui.row(activity);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            Drawable icon = appIcon(activity, target.app.pkg);
            if (icon != null) {
                ImageView iv = new ImageView(activity);
                iv.setImageDrawable(icon);
                int sz = Ui.dp(activity, 32);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
                lp.setMarginEnd(Ui.dp(activity, 12));
                row.addView(iv, lp);
            }
            LinearLayout labels = Ui.column(activity);
            labels.addView(Ui.type(activity, Shortcuts.label(activity, target),
                    com.google.android.material.R.style.TextAppearance_Material3_BodyMedium, R.color.ink));
            labels.addView(Ui.type(activity, target.name,
                    com.google.android.material.R.style.TextAppearance_Material3_BodySmall, R.color.muted));
            row.addView(labels, Ui.weight(1));
            Button pinBtn = Ui.quiet(activity, activity.getString(R.string.pin_action));
            pinBtn.setOnClickListener(v -> {
                Shortcuts.pin(activity, target);
                pinBtn.setEnabled(false);
            });
            row.addView(pinBtn);
            rows.addView(row, Ui.margins(activity, 0, 8, 0, 0));
        }
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(rows);
        form.addView(scroll, Ui.margins(activity, 0, 8, 0, 0));
        new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.pin_shortcuts_title, targets.size()))
                .setView(form)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
