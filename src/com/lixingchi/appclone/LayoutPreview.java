package com.lixingchi.appclone;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.color.MaterialColors;

/** Compact, Material You wireframe previews for Home app-list modes and Profiles layouts. */
final class LayoutPreview {

    static LinearLayout container(Context context) {
        LinearLayout box = Ui.column(context);
        int bgColor = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurface, Ui.color(context, R.color.surface));
        int strokeColor = MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOutlineVariant, Ui.color(context, R.color.line));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(Ui.dp(context, 12));
        bg.setStroke(Ui.dp(context, 1), strokeColor);
        box.setBackground(bg);
        box.setPadding(Ui.dp(context, 10), Ui.dp(context, 8), Ui.dp(context, 10), Ui.dp(context, 8));
        return box;
    }

    static void renderHomeMode(Context context, LinearLayout box, String mode) {
        box.removeAllViews();
        int ink = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Ui.color(context, R.color.ink));
        int muted = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Ui.color(context, R.color.muted));
        int primary = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, Ui.color(context, R.color.accent));
        int primaryCont = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimaryContainer, Ui.color(context, R.color.accent_tint));
        int onPrimaryCont = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimaryContainer, ink);
        int surfaceVar = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHighest, Ui.color(context, R.color.surface));

        boolean isTabs = Settings.HOME_MODE_TABS.equals(mode);
        boolean isClassic = Settings.HOME_MODE_CLASSIC.equals(mode);

        // Mini tab bar
        LinearLayout tabs = Ui.row(context);
        tabs.setPadding(Ui.dp(context, 2), Ui.dp(context, 2), Ui.dp(context, 2), Ui.dp(context, 2));
        GradientDrawable tabBarBg = new GradientDrawable();
        tabBarBg.setColor(surfaceVar);
        tabBarBg.setCornerRadius(Ui.dp(context, 10));
        tabs.setBackground(tabBarBg);

        if (isTabs) {
            tabs.addView(miniTab(context, context.getString(R.string.tab_cloned), false, primaryCont, onPrimaryCont, muted), weight1());
            tabs.addView(miniTab(context, context.getString(R.string.tab_all_apps), true, primaryCont, onPrimaryCont, muted), weight1());
            tabs.addView(miniTab(context, context.getString(R.string.profiles), false, primaryCont, onPrimaryCont, muted), weight1());
        } else {
            tabs.addView(miniTab(context, context.getString(R.string.apps), true, primaryCont, onPrimaryCont, muted), weight1());
            tabs.addView(miniTab(context, context.getString(R.string.profiles), false, primaryCont, onPrimaryCont, muted), weight1());
        }
        box.addView(tabs, Ui.margins(context, 0, 0, 0, 6));

        if (isTabs) {
            box.addView(miniRow(context, "User · System · All", false, true, surfaceVar, primary, muted, ink), Ui.margins(context, 0, 0, 0, 4));
            box.addView(miniRow(context, "Chat", true, false, surfaceVar, primary, muted, ink), Ui.margins(context, 0, 0, 0, 3));
            box.addView(miniRow(context, "Mail", true, false, surfaceVar, primary, muted, ink));
        } else if (isClassic) {
            box.addView(miniRow(context, "Chat · Work", false, false, surfaceVar, primary, muted, ink), Ui.margins(context, 0, 0, 0, 4));
            LinearLayout fabWrap = Ui.row(context);
            fabWrap.setGravity(Gravity.END);
            TextView fab = new TextView(context);
            fab.setText("+ " + context.getString(R.string.add_clone_app));
            fab.setTextSize(10);
            fab.setTypeface(null, Typeface.BOLD);
            fab.setTextColor(onPrimaryCont);
            fab.setPadding(Ui.dp(context, 8), Ui.dp(context, 3), Ui.dp(context, 8), Ui.dp(context, 3));
            GradientDrawable fabBg = new GradientDrawable();
            fabBg.setColor(primaryCont);
            fabBg.setCornerRadius(Ui.dp(context, 10));
            fab.setBackground(fabBg);
            fabWrap.addView(fab);
            box.addView(fabWrap, Ui.margins(context, 0, 2, 0, 0));
        } else {
            // Unified
            box.addView(miniSection(context, context.getString(R.string.section_cloned_apps), primary), Ui.margins(context, 2, 0, 0, 2));
            box.addView(miniRow(context, "Chat · Work", false, false, surfaceVar, primary, muted, ink), Ui.margins(context, 0, 0, 0, 4));
            box.addView(miniSection(context, context.getString(R.string.section_installed_apps), primary), Ui.margins(context, 2, 0, 0, 2));
            box.addView(miniRow(context, "Mail", true, false, surfaceVar, primary, muted, ink));
        }
    }

    static void renderProfilesLayout(Context context, LinearLayout box, boolean byApp) {
        box.removeAllViews();
        int ink = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Ui.color(context, R.color.ink));
        int muted = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Ui.color(context, R.color.muted));
        int primary = MaterialColors.getColor(context, androidx.appcompat.R.attr.colorPrimary, Ui.color(context, R.color.accent));
        int surfaceVar = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceContainerHighest, Ui.color(context, R.color.surface));

        if (byApp) {
            box.addView(miniSection(context, "Chat \u25BE  (2)", primary), Ui.margins(context, 2, 0, 0, 3));
            LinearLayout r1 = miniRow(context, "Work", false, false, surfaceVar, primary, muted, ink);
            box.addView(r1, Ui.margins(context, 10, 0, 0, 3));
            LinearLayout r2 = miniRow(context, "Personal", false, false, surfaceVar, primary, muted, ink);
            box.addView(r2, Ui.margins(context, 10, 0, 0, 0));
        } else {
            box.addView(miniRow(context, "Work · 2 apps", false, false, surfaceVar, primary, muted, ink), Ui.margins(context, 0, 0, 0, 3));
            box.addView(miniRow(context, "Personal · 1 app", false, false, surfaceVar, primary, muted, ink));
        }
    }

    private static TextView miniTab(Context ctx, String label, boolean active, int activeBg, int activeInk, int muted) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(10);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4), Ui.dp(ctx, 4));
        if (active) {
            tv.setTypeface(null, Typeface.BOLD);
            tv.setTextColor(activeInk);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(activeBg);
            bg.setCornerRadius(Ui.dp(ctx, 8));
            tv.setBackground(bg);
        } else {
            tv.setTextColor(muted);
        }
        return tv;
    }

    private static TextView miniSection(Context ctx, String text, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(9);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(color);
        return tv;
    }

    private static LinearLayout miniRow(Context ctx, String title, boolean checkbox, boolean chipBar,
                                        int rowBg, int primary, int muted, int ink) {
        LinearLayout row = Ui.row(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 4), Ui.dp(ctx, 8), Ui.dp(ctx, 4));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(rowBg);
        bg.setCornerRadius(Ui.dp(ctx, 7));
        row.setBackground(bg);

        if (!chipBar) {
            View dot = new View(ctx);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(primary);
            dot.setBackground(dotBg);
            row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(ctx, 10), Ui.dp(ctx, 10)));
        }

        TextView label = new TextView(ctx);
        label.setText(title);
        label.setTextSize(10);
        label.setTextColor(chipBar ? muted : ink);
        label.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(chipBar ? 0 : Ui.dp(ctx, 6));
        row.addView(label, lp);

        if (!chipBar) {
            View control = new View(ctx);
            GradientDrawable ctrlBg = new GradientDrawable();
            if (checkbox) {
                ctrlBg.setCornerRadius(Ui.dp(ctx, 2));
                ctrlBg.setStroke(Ui.dp(ctx, 1), muted);
                row.addView(control, new LinearLayout.LayoutParams(Ui.dp(ctx, 10), Ui.dp(ctx, 10)));
            } else {
                ctrlBg.setCornerRadius(Ui.dp(ctx, 6));
                ctrlBg.setColor(primary);
                row.addView(control, new LinearLayout.LayoutParams(Ui.dp(ctx, 18), Ui.dp(ctx, 10)));
            }
            control.setBackground(ctrlBg);
        }
        return row;
    }

    private static LinearLayout.LayoutParams weight1() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private LayoutPreview() { }
}
