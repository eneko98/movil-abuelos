package org.abueloos.os;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telecom.TelecomManager;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.io.InputStream;

/**
 * Ultra-simple, 100% FIXED (ZERO SCROLL) Home Screen for grandparents born in the 1940s:
 * - Clean night band (Clock + Date + Battery)
 * - Fasting Lab Alert banner ONLY on days with a scheduled blood test (hidden otherwise)
 * - Direct 4-face row for 1-tap calling to closest family
 * - huge fixed tiles (Teléfono, Contactos, WhatsApp, Galería, Cámara y Más apps)
 */
public class HomeActivity extends Activity {
    static final String EXTRA_SPLASH = "abuelo_splash";
    private static final String TAG = "AbueloOS";
    private static final int COLUMNS = 3;
    private static final long LAUNCH_DEBOUNCE_MS = 900L;
    private static final long FAMILY_HOLD_MS = 4000L;
    private static final long MESSAGE_MS = 4500L;
    private static final long LIVE_SYNC_MS = 10_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable openFamily = this::openFamily;
    private final Runnable hideMessage = () -> this.message.setVisibility(View.GONE);
    private final Runnable ensureLocked = this::syncKioskLockState;
    private final Runnable liveSyncTick = new Runnable() {
        @Override
        public void run() {
            AbueloCoreService.requestSyncNow(HomeActivity.this);
            handler.postDelayed(this, LIVE_SYNC_MS);
        }
    };

    private FrameLayout root;
    private LinearLayout mainColumn;
    private LinearLayout dynamicArea;
    private Header header;
    private TextView maintenanceBanner;
    private TextView fastingBanner;
    private LinearLayout noticeBanner;
    private TextView noticeTitle;
    private TextView noticeAction;
    private TextView message;
    private View splash;
    private long lastLaunchAt;

    private final BroadcastReceiver systemEvents = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                header.refreshBattery(intent);
            } else if (FamilySyncClient.ACTION_SYNCED.equals(intent.getAction())
                    || NoticeCenter.ACTION_NOTICES_CHANGED.equals(intent.getAction())) {
                // Redraw only when the family changed something she sees, so the buttons
                // never jump under her finger on an ordinary 3-minute sync.
                if (!contentKey().equals(shownContentKey)) rebuildContent();
            } else {
                header.refreshClock();
            }
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        AbueloCoreService.start(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.page));

        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);

        header = new Header(this,
                () -> handler.postDelayed(openFamily, FAMILY_HOLD_MS),
                () -> handler.removeCallbacks(openFamily));
        mainColumn.addView(header.view, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        maintenanceBanner = buildMaintenanceBanner();
        mainColumn.addView(maintenanceBanner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        fastingBanner = buildFastingBanner();
        mainColumn.addView(fastingBanner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        noticeBanner = buildNoticeBanner();
        mainColumn.addView(noticeBanner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        dynamicArea = new LinearLayout(this);
        dynamicArea.setOrientation(LinearLayout.VERTICAL);
        mainColumn.addView(dynamicArea, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(mainColumn, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        message = buildMessage();
        root.addView(message);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.setOnApplyWindowInsetsListener(this::applyInsets);
            WindowInsetsController bars = getWindow().getInsetsController();
            if (bars != null) {
                bars.setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> { });
        }

        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_SPLASH, false)) {
            maybeShowSplash();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncKioskLockState();
        handler.postDelayed(ensureLocked, 450L);
        rebuildContent();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(FamilySyncClient.ACTION_SYNCED);
        f.addAction(NoticeCenter.ACTION_NOTICES_CHANGED);
        Intent batt = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                ? registerReceiver(systemEvents, f, Context.RECEIVER_NOT_EXPORTED)
                : registerReceiver(systemEvents, f);
        header.refreshBattery(batt);
        header.refreshClock();
        handler.removeCallbacks(liveSyncTick);
        handler.postDelayed(liveSyncTick, 1500L);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            syncKioskLockState();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(systemEvents);
        } catch (RuntimeException ignored) {}
        handler.removeCallbacks(openFamily);
        handler.removeCallbacks(ensureLocked);
        handler.removeCallbacks(liveSyncTick);
    }

    private TextView buildMaintenanceBanner() {
        TextView b = Ui.text(this, "🔧 MODO FAMILIAR ABIERTO · TOCAR AQUÍ PARA BLINDAR",
                17, R.color.on_green, Ui.WEIGHT_HEAVY);
        int p = Ui.dp(this, 10);
        b.setPadding(p, p, p, p);
        b.setGravity(Gravity.CENTER);
        b.setVisibility(View.GONE);
        Ui.styleColoredCard(b, R.color.call_green, R.color.call_green_dark, 0f, () -> {
            AbueloDeviceAdminReceiver.setFamilyMaintenanceMode(this, false);
            syncKioskLockState();
            showMessage("🔒 Móvil blindado para " + AbueloStore.elderName(this));
        });
        return b;
    }

    private void syncKioskLockState() {
        handler.removeCallbacks(ensureLocked);
        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (AbueloStore.isMaintenanceModeActive(this) && km != null && km.isKeyguardLocked()) {
            // If screen locked while maintenance was open, auto-relock so elder never hits PIN screen.
            AbueloStore.setMaintenanceMinutes(this, 0);
        }
        AbueloDeviceAdminReceiver.enforceKioskShield(this);
        boolean maintenance = AbueloStore.isMaintenanceModeActive(this);
        boolean isOwner = AbueloDeviceAdminReceiver.isDeviceOwner(this);
        if (maintenanceBanner != null) {
            maintenanceBanner.setVisibility(isOwner && maintenance ? View.VISIBLE : View.GONE);
        }
        if (!isOwner) return;
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        int state = am == null ? ActivityManager.LOCK_TASK_MODE_NONE : am.getLockTaskModeState();
        if (maintenance) {
            if (state != ActivityManager.LOCK_TASK_MODE_NONE) {
                try {
                    stopLockTask();
                } catch (RuntimeException ignored) {}
            }
        } else {
            boolean alreadyLocked = state == ActivityManager.LOCK_TASK_MODE_LOCKED;
            if (!alreadyLocked) {
                try {
                    startLockTask();
                } catch (RuntimeException e) {
                    Log.w(TAG, "startLockTask deferred", e);
                }
                // Right after boot the policy worker may still be setting the allowlist,
                // so the first startLockTask() can fail. Retry until the kiosk is locked.
                handler.postDelayed(ensureLocked, 1500L);
            }
        }
    }

    private TextView buildFastingBanner() {
        TextView b = Ui.text(this, "", 20, R.color.warn_ink, Ui.WEIGHT_HEAVY);
        b.setBackgroundColor(getColor(R.color.warn_bg));
        int p = Ui.dp(this, 12);
        b.setPadding(p, p, p, p);
        b.setGravity(Gravity.CENTER);
        b.setVisibility(View.GONE);
        return b;
    }

    private String shownContentKey = "";

    /** Everything the home screen draws from settings: contacts, buttons and reminders. */
    private String contentKey() {
        StringBuilder k = new StringBuilder();
        for (AbueloStore.ContactItem it : AbueloStore.contacts(this)) {
            k.append(it.id).append('|').append(it.name).append('|').append(it.phone)
                    .append('|').append(it.photoPath).append('|').append(it.speedDial).append(';');
        }
        for (Tile t : Tile.homeTiles(this)) k.append(t.key).append(',');
        for (AbueloStore.ReminderItem r : AbueloStore.reminders(this)) {
            k.append(r.id).append(r.timeHm).append(r.fastingAlert).append(r.confirmedDate).append(';');
        }
        k.append(NoticeCenter.summaryKey(this));
        return k.toString();
    }

    private void rebuildContent() {
        shownContentKey = contentKey();
        dynamicArea.removeAllViews();
        refreshFastingBanner();
        refreshNoticeBanner();

        // 1. Foto elegida por la familia (perros, casa...) en la parte superior.
        int gap = Ui.dp(this, 6);
        LinearLayout.LayoutParams photoLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 200));
        photoLp.setMargins(gap, gap, gap, 0);
        dynamicArea.addView(buildHomePhoto(), photoLp);

        // 2. Top 4 Speed-Dial Family Faces Row (Raku-Raku direct keys)
        List<AbueloStore.ContactItem> contacts = AbueloStore.contacts(this);
        LinearLayout facesRow = new LinearLayout(this);
        facesRow.setOrientation(LinearLayout.HORIZONTAL);
        int count = Math.min(4, contacts.size());
        for (int i = 0; i < count; i++) {
            final AbueloStore.ContactItem contact = contacts.get(i);
            final int slotNumber = i + 1;
            LinearLayout card = buildSpeedDialCard(contact, slotNumber, count);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(gap, gap, gap, gap);
            facesRow.addView(card, lp);
        }
        dynamicArea.addView(facesRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 2. Fixed 2-column Main Tiles Grid (Zero Scroll, fills screen evenly)
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        List<Tile> tiles = Tile.homeTiles(this);
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            }
            Tile tile = tiles.get(i);
            TileView tv = new TileView(this, tile, () -> launchTile(tile));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(gap, gap, gap, gap);
            row.addView(tv, lp);
        }
        // Keep the last row balanced when the number of tiles is not a multiple of 3:
        // invisible spacers occupy the empty columns instead of stretching the remaining tile.
        if (row != null) {
            int missing = COLUMNS - row.getChildCount();
            for (int i = 0; i < missing; i++) {
                View spacer = new View(this);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                sp.setMargins(gap, gap, gap, gap);
                row.addView(spacer, sp);
            }
        }
        dynamicArea.addView(grid, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // AYUDA stays outside the grid, full width: it is always visible and never shrinks
        // the six big keys, even when optional tiles (bank, etc.) are enabled.
        int sosGap = Ui.dp(this, 6);
        LinearLayout.LayoutParams sosLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sosLp.setMargins(sosGap, sosGap, sosGap, sosGap);
        dynamicArea.addView(buildSosBar(), sosLp);
    }

    private FrameLayout buildHomePhoto() {
        FrameLayout box = new FrameLayout(this);
        box.setBackground(Ui.rounded(this, R.color.band, 18));
        box.setClipToOutline(true);

        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setContentDescription("Foto de la familia");
        box.addView(photo, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView hint = Ui.text(this, "🖼️  Elige la foto de los perros\nen el panel familiar",
                18, R.color.band_accent, Ui.WEIGHT_HEAVY);
        hint.setGravity(Gravity.CENTER);
        hint.setMaxLines(2);
        box.addView(hint, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        loadHomePhoto(photo, hint);
        return box;
    }

    private void loadHomePhoto(ImageView photo, TextView hint) {
        String raw = AbueloStore.homePhotoUri(this);
        if (raw.isEmpty()) {
            photo.setVisibility(View.GONE);
            hint.setVisibility(View.VISIBLE);
            return;
        }
        try {
            Uri uri = Uri.parse(raw);
            int targetWidth = getResources().getDisplayMetrics().widthPixels;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in != null) BitmapFactory.decodeStream(in, null, bounds);
            }
            int sample = 1;
            if (bounds.outWidth > 0) {
                while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bmp = in == null ? null : BitmapFactory.decodeStream(in, null, opts);
            }
            if (bmp != null) {
                photo.setImageBitmap(bmp);
                photo.setVisibility(View.VISIBLE);
                hint.setVisibility(View.GONE);
            } else {
                photo.setVisibility(View.GONE);
                hint.setVisibility(View.VISIBLE);
            }
        } catch (Exception e) {
            Log.w(TAG, "No se pudo cargar la foto de inicio", e);
            photo.setVisibility(View.GONE);
            hint.setVisibility(View.VISIBLE);
        }
    }

    private TextView buildSosBar() {
        TextView b = Ui.text(this, "🆘  AYUDA · LLAMAR A LA FAMILIA", 22,
                R.color.on_danger, Ui.WEIGHT_HEAVY);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setAutoSizeTextTypeUniformWithConfiguration(
                15, 22, 1, TypedValue.COMPLEX_UNIT_SP);
        int p = Ui.dp(this, 14);
        b.setPadding(p, p, p, p);
        Ui.styleColoredCard(b, R.color.danger, R.color.danger_dark, 20f, this::callFirstFamily);
        return b;
    }

    private void callFirstFamily() {
        List<AbueloStore.ContactItem> list = AbueloStore.contacts(this);
        if (!list.isEmpty() && !list.get(0).phone.isEmpty()) {
            TelecomHelper.placeDirectCall(this, list.get(0).phone);
        } else {
            startActivity(new Intent(this, DialerActivity.class));
        }
    }

    private LinearLayout buildSpeedDialCard(AbueloStore.ContactItem c, int num, int faceCount) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int pad = Ui.dp(this, 6);
        box.setPadding(pad, pad, pad, pad);

        int avatarSize = faceCount >= 4 ? 54 : 66;
        ImageView avatar = new ImageView(this);
        avatar.setImageDrawable(Ui.avatarDrawableForName(this, c.name, c.photoPath,
                c.initials(), c.colorHex, avatarSize));
        box.addView(avatar, new LinearLayout.LayoutParams(
                Ui.dp(this, avatarSize), Ui.dp(this, avatarSize)));

        String shortName = c.name == null ? "" : c.name.trim();
        shortName = shortName.replaceFirst("(?i)^(hija|hijo|nieto|nieta|abuelo|abuela|tío|tía)\\s+", "");
        TextView label = Ui.text(this, num + " · " + shortName, faceCount >= 4 ? 18 : 20,
                R.color.ink, Ui.WEIGHT_HEAVY);
        label.setMaxLines(1);
        label.setGravity(Gravity.CENTER);
        label.setAutoSizeTextTypeUniformWithConfiguration(11, faceCount >= 4 ? 18 : 20, 1,
                TypedValue.COMPLEX_UNIT_DIP);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 3);
        box.addView(label, tlp);

        Ui.stylePhysicalKey(box, getColor(R.color.card), c.colorHex, 22f, () -> {
            if (c.phone == null || c.phone.trim().isEmpty()) {
                startActivity(new Intent(this, DialerActivity.class));
            } else {
                TelecomHelper.placeDirectCall(this, c.phone);
            }
        });
        return box;
    }

    private void refreshFastingBanner() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        for (AbueloStore.ReminderItem r : AbueloStore.reminders(this)) {
            if (r.fastingAlert && !today.equals(r.confirmedDate)) {
                fastingBanner.setText("⚠️ HOY NO DESAYUNES · ANALÍTICA (" + r.timeHm + ")");
                fastingBanner.setVisibility(View.VISIBLE);
                Ui.styleColoredCard(fastingBanner, R.color.warn_bg, R.color.warn_border, 0f, () -> {
                    Intent i = new Intent(this, ReminderActivity.class)
                            .putExtra(SystemEventReceiver.EXTRA_REMINDER_ID, r.id);
                    startActivity(i);
                });
                return;
            }
        }
        fastingBanner.setVisibility(View.GONE);
    }

    private LinearLayout buildNoticeBanner() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        int hp = Ui.dp(this, 14);
        int vp = Ui.dp(this, 10);
        card.setPadding(hp, vp, hp, Ui.dp(this, 13));
        noticeTitle = Ui.text(this, "", 20, R.color.ink, Ui.WEIGHT_HEAVY);
        noticeTitle.setGravity(Gravity.CENTER);
        noticeTitle.setMaxLines(1);
        noticeTitle.setEllipsize(TextUtils.TruncateAt.END);
        noticeTitle.setAutoSizeTextTypeUniformWithConfiguration(14, 20, 1, TypedValue.COMPLEX_UNIT_DIP);
        noticeAction = Ui.text(this, "", 17, R.color.danger_dark, Ui.WEIGHT_HEAVY);
        noticeAction.setGravity(Gravity.CENTER);
        noticeAction.setMaxLines(1);
        noticeAction.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(noticeTitle);
        card.addView(noticeAction);
        card.setVisibility(View.GONE);
        return card;
    }

    private void refreshNoticeBanner() {
        if (noticeBanner == null) return;
        List<NoticeCenter.NoticeItem> pending = NoticeCenter.pendingNotices(this);
        if (pending.isEmpty()) {
            noticeBanner.setVisibility(View.GONE);
            return;
        }
        NoticeCenter.NoticeItem top = pending.get(0);
        String more = pending.size() > 1 ? (" · +" + (pending.size() - 1) + " MÁS") : "";
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) noticeBanner.getLayoutParams();
        int m = Ui.dp(this, 10);
        lp.setMargins(m, Ui.dp(this, 8), m, Ui.dp(this, 2));
        noticeBanner.setLayoutParams(lp);

        if (top.isMissedCall()) {
            String countTag = top.count > 1 ? (" (" + top.count + ")") : (" (" + top.timeHm() + ")");
            noticeTitle.setText("📞 LLAMADA PERDIDA: " + top.senderName.toUpperCase() + countTag);
            noticeAction.setText("TOCA AQUÍ PARA LLAMAR O QUITAR" + more);
            noticeAction.setTextColor(getColor(R.color.danger_dark));
            Ui.styleColoredCard(noticeBanner, R.color.danger_bg, R.color.danger, 18f,
                    () -> startActivity(new Intent(this, NoticeActivity.class)));
        } else {
            noticeTitle.setText("✉️ MENSAJE DE: " + top.senderName.toUpperCase() + " (" + top.timeHm() + ")");
            noticeAction.setText("TOCA AQUÍ PARA ESCUCHARLO" + more);
            noticeAction.setTextColor(getColor(R.color.photos_blue_dark));
            Ui.styleColoredCard(noticeBanner, R.color.warn_bg, R.color.photos_blue, 18f,
                    () -> startActivity(new Intent(this, NoticeActivity.class)));
        }
        noticeBanner.setVisibility(View.VISIBLE);
    }

    private void launchTile(Tile tile) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastLaunchAt < LAUNCH_DEBOUNCE_MS) return;

        // SOS Family Urgency: calls #1 family contact immediately
        if ("sos".equals(tile.key)) {
            callFirstFamily();
            return;
        }

        // Anti-Vishing Shield: Never open Banking app while on an active phone call!
        if ("bank".equals(tile.key) && isPhoneInCall()) {
            showMessage(getString(R.string.vishing_block));
            VoiceSpeaker.speak(this, getString(R.string.vishing_block));
            return;
        }

        String label = getString(tile.labelRes);
        Intent i = tile.launchIntent(this);
        if (i == null) {
            showMessage(getString(R.string.app_missing, label));
            return;
        }
        lastLaunchAt = now;
        if (tile.internalActivity == null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        }
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "cannot open " + label, e);
            showMessage(getString(R.string.app_missing, label));
        }
    }

    @SuppressWarnings("MissingPermission")
    private boolean isPhoneInCall() {
        try {
            TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
            return tm != null && tm.isInCall();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private WindowInsets applyInsets(View v, WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            header.setTopInset(bars.top);
            int pad = Ui.dp(this, 8);
            dynamicArea.setPadding(pad + bars.left, pad, pad + bars.right, pad + bars.bottom);
            ((FrameLayout.LayoutParams) message.getLayoutParams()).bottomMargin = bars.bottom + Ui.dp(this, 16);
            message.requestLayout();
        }
        return WindowInsets.CONSUMED;
    }

    private TextView buildMessage() {
        TextView m = Ui.text(this, "", 22, R.color.on_message, Ui.WEIGHT_BOLD);
        m.setBackground(Ui.rounded(this, R.color.message_bg, 18));
        int pad = Ui.dp(this, 18);
        m.setPadding(pad, pad, pad, pad);
        m.setGravity(Gravity.CENTER);
        m.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        int side = Ui.dp(this, 16);
        lp.setMargins(side, 0, side, side);
        m.setLayoutParams(lp);
        return m;
    }

    private void openFamily() {
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        startActivity(new Intent(this, FamilyActivity.class));
    }

    private void showMessage(String text) {
        message.setText(text);
        message.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideMessage);
        handler.postDelayed(hideMessage, MESSAGE_MS);
    }

    private void maybeShowSplash() {
        if (splash != null) return;
        splash = Splash.build(this, () -> {
            if (splash != null) {
                root.removeView(splash);
                splash = null;
            }
        });
        root.addView(splash, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        return Ui.blockVolumeKeys(this, event) || super.dispatchKeyEvent(event);
    }
}
