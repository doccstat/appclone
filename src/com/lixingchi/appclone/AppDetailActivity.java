package com.lixingchi.appclone;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import com.google.android.material.appbar.MaterialToolbar;

/** All instances of one package, including disabled apps and stopped profiles. */
public final class AppDetailActivity extends InventoryActivity {
    static final String EXTRA_PKG = "pkg";
    private String pkg;
    private MaterialToolbar toolbar;
    private androidx.activity.OnBackPressedCallback selectionBack;
    private Button add;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        pkg = getIntent().getStringExtra(EXTRA_PKG);
        LinearLayout root = Ui.column(this);
        toolbar = Ui.toolbar(this, root, getString(R.string.clone_app), true);
        bindNormalToolbar();
        InventoryList list = new InventoryList(this);
        list.setSelectionListener(this::updateToolbarMode);
        useList(list);
        if (state != null) body.restorePosition(state.getParcelable("listPosition"));
        android.widget.FrameLayout content = Ui.content(this, root, body);
        add = Ui.addAction(this, content, getString(R.string.add_another_clone), body);
        Ui.applyInsets(root, 0, 0, 0, 0, add);
        add.setOnClickListener(v -> {
            if (inventory == null) return;
            Inventory.Entry entry = inventory.app(pkg);
            if (entry != null) AddClone.chooseProfile(this, entry.app);
        });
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
        toolbar.getMenu().add(0, 1, 0, R.string.refresh).setIcon(R.drawable.ic_refresh)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) { refresh(); return true; }
            return false;
        });
    }

    private void updateToolbarMode() {
        if (body == null || !body.isSelecting()) {
            if (selectionBack != null) selectionBack.setEnabled(false);
            bindNormalToolbar();
            Inventory.Entry entry = inventory == null ? null : inventory.app(pkg);
            if (entry != null) toolbar.setTitle(entry.app.label);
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

    @Override void renderInventory() {
        List<InventoryList.Item> rows = new ArrayList<>();
        Inventory.Entry entry = inventory == null ? null : inventory.app(pkg);
        add.setEnabled(entry != null);
        if (entry == null) {
            status.setText(R.string.no_app_clones);
            rows.add(InventoryList.Item.empty(getString(R.string.no_clones_to_show), getString(R.string.return_to_apps)));
        } else {
            if (!body.isSelecting()) toolbar.setTitle(entry.app.label);
            status.setText(getString(R.string.app_summary,
                    getResources().getQuantityString(R.plurals.clone_count, entry.profiles.size(), entry.profiles.size()), Ui.bidi(this, pkg)));
            for (Inventory.Profile profile : entry.profiles) rows.add(InventoryList.Item.instance(this, entry, profile, false));
        }
        body.show(rows);
    }
}
