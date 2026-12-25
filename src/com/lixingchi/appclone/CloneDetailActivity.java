package com.lixingchi.appclone;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import com.google.android.material.appbar.MaterialToolbar;

/** Installed apps in one profile; adding/removing apps is always an explicit action. */
public final class CloneDetailActivity extends InventoryActivity {
    static final String EXTRA_ID = "id";
    static final String EXTRA_SERIAL = "serial";
    private int id;
    private long serial;
    private MaterialToolbar toolbar;
    private androidx.activity.OnBackPressedCallback selectionBack;
    private Button add;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getIntExtra(EXTRA_ID, -1);
        serial = getIntent().getLongExtra(EXTRA_SERIAL, -1);
        LinearLayout root = Ui.column(this);
        toolbar = Ui.toolbar(this, root, getString(R.string.profile), true);
        bindNormalToolbar();
        InventoryList list = new InventoryList(this);
        list.setSelectionListener(this::updateToolbarMode);
        useList(list);
        if (state != null) body.restorePosition(state.getParcelable("listPosition"));
        android.widget.FrameLayout content = Ui.content(this, root, body);
        add = Ui.addAction(this, content, getString(R.string.add_app_to_profile), body);
        Ui.applyInsets(root, 0, 0, 0, 0, add);
        add.setOnClickListener(v -> { Inventory.Profile profile = current(); if (profile != null) AddClone.chooseApp(this, profile); });
        setContentView(root);
        selectionBack = new androidx.activity.OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { if (body != null) body.clearSelection(); }
        };
        getOnBackPressedDispatcher().addCallback(this, selectionBack);
    }

    private void bindNormalToolbar() {
        toolbar.getMenu().clear();
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.back);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.getMenu().add(0, 1, 0, R.string.start_stop_profile);
        toolbar.getMenu().add(0, 2, 1, R.string.show_system_apps).setCheckable(true).setChecked(Settings.systemApps(this));
        toolbar.getMenu().add(0, 3, 2, R.string.delete_profile);
        toolbar.getMenu().add(0, 4, 3, R.string.refresh).setIcon(R.drawable.ic_refresh)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        toolbar.getMenu().add(0, 5, 0, R.string.rename_profile);
        toolbar.getMenu().add(0, 6, 4, R.string.duplicate_app_set);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 4) { refresh(); return true; }
            Inventory.Profile profile = current();
            if (profile == null) return true;
            if (item.getItemId() == 1) AppControls.power(this, profile);
            else if (item.getItemId() == 2) {
                Settings.systemApps(this, !Settings.systemApps(this)); render();
            } else if (item.getItemId() == 5) ProfileControls.rename(this, profile);
            else if (item.getItemId() == 6) ProfileControls.duplicate(this, profile);
            else if (item.getItemId() == 3) ProfileControls.remove(this, profile, this::finish);
            return true;
        });
    }

    private void updateToolbarMode() {
        if (body == null || !body.isSelecting()) {
            if (selectionBack != null) selectionBack.setEnabled(false);
            bindNormalToolbar();
            Inventory.Profile profile = current();
            if (profile != null) {
                toolbar.setTitle(profile.clone.name);
                if (toolbar.getMenu().findItem(1) != null) {
                    toolbar.getMenu().findItem(1).setTitle(profile.clone.running ? R.string.stop_profile : R.string.start_profile);
                }
            }
            if (add != null) add.setVisibility(View.VISIBLE);
            return;
        }
        if (selectionBack != null) selectionBack.setEnabled(true);
        if (add != null) add.setVisibility(View.GONE);
        toolbar.getMenu().clear();
        toolbar.setNavigationIcon(R.drawable.ic_close);
        toolbar.setNavigationContentDescription(R.string.cancel);
        toolbar.setNavigationOnClickListener(v -> body.clearSelection());
        toolbar.setTitle(getString(R.string.selected_count, body.selectedCount()));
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

    private Inventory.Profile current() {
        Inventory.Profile profile = inventory == null ? null : inventory.profile(id);
        return profile != null && profile.serial == serial ? profile : null;
    }

    @Override void renderInventory() {
        if (toolbar.getMenu().findItem(2) != null) toolbar.getMenu().findItem(2).setChecked(Settings.systemApps(this));
        List<InventoryList.Item> rows = new ArrayList<>();
        Inventory.Profile profile = current();
        add.setEnabled(profile != null);
        if (profile == null) {
            status.setText(R.string.profile_replaced);
            rows.add(InventoryList.Item.empty(getString(R.string.profile_unavailable), getString(R.string.return_to_profiles)));
            body.show(rows);
            return;
        }
        if (!body.isSelecting()) {
            toolbar.setTitle(profile.clone.name);
            if (toolbar.getMenu().findItem(1) != null) {
                toolbar.getMenu().findItem(1).setTitle(profile.clone.running ? R.string.stop_profile : R.string.start_profile);
            }
        }
        int count = 0;
        for (Inventory.Entry entry : inventory.apps) {
            if (!profile.packages.contains(entry.app.pkg) || (entry.system && !Settings.systemApps(this))) continue;
            count++;
            rows.add(InventoryList.Item.instance(this, entry, profile, true));
        }
        String summary = getString(R.string.profile_status, Integer.toString(id),
                getString(profile.clone.running ? R.string.running : R.string.stopped),
                getResources().getQuantityString(R.plurals.app_count, count, count));
        status.setText(Settings.systemApps(this) ? summary
                : getString(R.string.filtered_summary, summary, getString(R.string.system_apps_hidden)));
        if (count == 0) rows.add(InventoryList.Item.empty(getString(R.string.no_apps_to_show), getString(R.string.no_apps_help)));
        body.show(rows);
    }
}
