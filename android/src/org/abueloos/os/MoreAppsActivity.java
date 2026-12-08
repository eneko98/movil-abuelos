package org.abueloos.os;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.util.List;

/**
 * Second zero-scroll screen with the rest of the everyday apps (Chrome, YouTube, Facebook,
 * radio and bank). Keeping them here lets the six home keys stay big enough for shaky hands.
 */
public final class MoreAppsActivity extends Activity {
    private static final String TAG = "AbueloMoreApps";
    private static final int COLUMNS = 2;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.page));
        Ui.applySafeInsets(root, 12, 10, 12);

        TextView title = Ui.text(this, "MÁS APLICACIONES", 26, R.color.ink, Ui.WEIGHT_HEAVY);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        root.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        List<Tile> tiles = Tile.moreTiles(this);
        if (tiles.isEmpty()) {
            TextView empty = Ui.text(this, "No hay más aplicaciones instaladas.", 22,
                    R.color.ink_muted, Ui.WEIGHT_BOLD);
            empty.setGravity(Gravity.CENTER);
            root.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.VERTICAL);
            int gap = Ui.dp(this, 6);
            LinearLayout row = null;
            for (int i = 0; i < tiles.size(); i++) {
                if (i % COLUMNS == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    grid.addView(row, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
                }
                Tile tile = tiles.get(i);
                TileView view = new TileView(this, tile, () -> launch(tile));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(gap, gap, gap, gap);
                row.addView(view, lp);
            }
            if (row != null && row.getChildCount() == 1) {
                android.view.View spacer = new android.view.View(this);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                sp.setMargins(gap, gap, gap, gap);
                row.addView(spacer, sp);
            }
            root.addView(grid, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        TextView home = Ui.buildHomeButton(this);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, 8);
        root.addView(home, hlp);

        setContentView(root);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goHome);
        }
    }

    private void launch(Tile tile) {
        Intent i = tile.launchIntent(this);
        if (i == null) {
            android.widget.Toast.makeText(this,
                    getString(R.string.app_missing, getString(tile.labelRes)),
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        if (tile.internalActivity == null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        }
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "cannot open " + getString(tile.labelRes), e);
            android.widget.Toast.makeText(this,
                    getString(R.string.app_missing, getString(tile.labelRes)),
                    android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void goHome() {
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        goHome();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        return Ui.blockVolumeKeys(this, event) || super.dispatchKeyEvent(event);
    }
}
