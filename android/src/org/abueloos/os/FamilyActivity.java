package org.abueloos.os;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hidden technician panel ONLY for grandchildren/children (hold right side of Header for 4 seconds).
 * Lets the family assign which grandparent owns this phone (Carmen, Paco, Manolo, Pilar),
 * claim Default Dialer role, test post-call reminders, temporarily unlock app installs, or release Device Owner.
 */
public class FamilyActivity extends Activity {
    private static final String TAG = "AbueloFamilyAdmin";
    private static final int REQ_HOME_PHOTO = 202;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        render();
    }

    private void lockAndExitForElder() {
        AbueloDeviceAdminReceiver.setFamilyMaintenanceMode(this, false);
        toast("🔒 Móvil blindado para " + AbueloStore.elderName(this));
        Intent home = new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(home);
        finish();
    }

    private void render() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.page));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        col.setPadding(pad, Ui.dp(this, 36), pad, Ui.dp(this, 28));
        scroll.addView(col);

        col.addView(Ui.text(this, "Panel técnico AbueloOS", 26, R.color.ink, Ui.WEIGHT_HEAVY));
        boolean isOwner = AbueloDeviceAdminReceiver.isDeviceOwner(this);
        boolean maint = AbueloStore.isMaintenanceModeActive(this);
        String ownerBadge = isOwner
                ? ((maint ? "🔧 Modo Técnico abierto 15 min" : "🔒 Quiosco Blindado ACTIVO")
                    + " · Perfil: " + AbueloStore.elderName(this))
                : "⚠️ Modo estándar (sin Device Owner) · Perfil: " + AbueloStore.elderName(this);
        TextView badge = Ui.text(this, ownerBadge, 17, R.color.accent, Ui.WEIGHT_BOLD);
        badge.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 12));
        col.addView(badge);

        TextView lockNowBtn = Ui.text(this, "🔒  VOLVER AL INICIO BLINDADO",
                18, R.color.on_green, Ui.WEIGHT_HEAVY);
        int lpad = Ui.dp(this, 16);
        lockNowBtn.setPadding(lpad, lpad, lpad, lpad);
        lockNowBtn.setGravity(Gravity.CENTER);
        Ui.styleColoredCard(lockNowBtn, R.color.call_green, R.color.call_green_dark, 18f, this::lockAndExitForElder);
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lockLp.bottomMargin = Ui.dp(this, 16);
        col.addView(lockNowBtn, lockLp);

        // Quick 1-Tap Profile Presets for the 4 Grandparents!
        col.addView(Ui.text(this, "1. Asignar este móvil a un abuelo:", 19, R.color.ink, Ui.WEIGHT_HEAVY));
        addBtn(col, "👵 Abuela Carmen", () -> {
            AbueloStore.setElderProfile(this, "carmen", "Carmen", "");
            toast("Perfil configurado para Abuela Carmen");
            render();
        });
        addBtn(col, "👴 Abuelo Paco", () -> {
            AbueloStore.setElderProfile(this, "paco", "Paco", "");
            toast("Perfil configurado para Abuelo Paco");
            render();
        });
        addBtn(col, "👴 Abuelo Manolo", () -> {
            AbueloStore.setElderProfile(this, "manolo", "Manolo", "");
            toast("Perfil configurado para Abuelo Manolo");
            render();
        });
        addBtn(col, "👵 Abuela Pilar", () -> {
            AbueloStore.setElderProfile(this, "pilar", "Pilar", "");
            toast("Perfil configurado para Abuela Pilar");
            render();
        });
        addBtn(col, "👵 Abuela Ines", () -> {
            AbueloStore.setElderProfile(this, "ines", "Ines", "");
            toast("Perfil configurado para Abuela Ines");
            render();
        });

        // Without the cloud app there was no way to set the three faces. This local editor
        // writes the same contacts_json that the cloud sync uses, so it works offline.
        col.addView(sectionHeader("1b. Caras de llamada rápida:"));
        List<AbueloStore.ContactItem> speedContacts = AbueloStore.contacts(this);
        for (int i = 0; i < 4; i++) {
            final int slot = i;
            AbueloStore.ContactItem contact = i < speedContacts.size() ? speedContacts.get(i) : null;
            String name = contact == null ? "" : contact.name;
            String phone = contact == null || contact.phone.isEmpty() ? "sin número" : contact.phone;
            addBtn(col, "Cara " + (i + 1) + ": " + name + " · " + phone,
                    () -> editContact(slot));
        }

        addBtn(col, "🖼️ Elegir foto de inicio (galería)", this::pickHomePhoto);
        if (!AbueloStore.homePhotoUri(this).isEmpty()) {
            addBtn(col, "🗑️ Quitar foto de inicio", () -> {
                AbueloStore.setHomePhotoUri(this, "");
                toast("Foto de inicio quitada");
                render();
            });
        }

        // Modular screen toggles & Default Dialer role
        col.addView(sectionHeader("2. Funciones y Permisos Clave:"));
        addBtn(col, "📞 Activar Abuelo como Teléfono Principal (Pantalla XXL)", () -> {
            Intent req = TelecomHelper.buildDefaultDialerRequestIntent(this);
            if (req != null) {
                startActivityForResult(req, 101);
            } else {
                toast("Abuelo ya es la aplicación de Teléfono predeterminada ✓");
            }
        });

        boolean bankOn = AbueloStore.isTileEnabled(this, "bank", false);
        addBtn(col, (bankOn ? "✅ " : "⬜ ") + "Mostrar botón MI BANCO en MÁS APPS", () -> {
            AbueloStore.setTileEnabled(this, "bank", !bankOn);
            render();
        });

        // Everyday apps: on by default when installed, but the family can hide any of them.
        boolean chromeOn = AbueloStore.isTileEnabled(this, "chrome", Tile.isInstalled(this, Tile.CHROME));
        addBtn(col, (chromeOn ? "✅ " : "⬜ ") + "Mostrar CHROME en MÁS APPS", () -> {
            AbueloStore.setTileEnabled(this, "chrome", !chromeOn);
            render();
        });

        boolean youtubeOn = AbueloStore.isTileEnabled(this, "youtube", Tile.isInstalled(this, Tile.YOUTUBE));
        addBtn(col, (youtubeOn ? "✅ " : "⬜ ") + "Mostrar YOUTUBE en MÁS APPS", () -> {
            AbueloStore.setTileEnabled(this, "youtube", !youtubeOn);
            render();
        });

        boolean facebookOn = AbueloStore.isTileEnabled(this, "facebook", Tile.isInstalled(this, Tile.FACEBOOK));
        addBtn(col, (facebookOn ? "✅ " : "⬜ ") + "Mostrar FACEBOOK en MÁS APPS", () -> {
            AbueloStore.setTileEnabled(this, "facebook", !facebookOn);
            render();
        });

        boolean galleryOn = AbueloStore.isTileEnabled(this, "gallery",
                Tile.isInstalled(this, Tile.GALLERY_COLOROS) || Tile.isInstalled(this, Tile.GALLERY_GOOGLE));
        addBtn(col, (galleryOn ? "✅ " : "⬜ ") + "Mostrar GALERÍA en inicio", () -> {
            AbueloStore.setTileEnabled(this, "gallery", !galleryOn);
            render();
        });

        boolean whatsappOn = AbueloStore.isTileEnabled(this, "whatsapp", Tile.isInstalled(this, Tile.WHATSAPP));
        addBtn(col, (whatsappOn ? "✅ " : "⬜ ") + "Mostrar WHATSAPP en inicio", () -> {
            AbueloStore.setTileEnabled(this, "whatsapp", !whatsappOn);
            render();
        });

        boolean quietOn = AbueloStore.isTemporaryQuietActive(this);
        addBtn(col, quietOn ? "🔊 Quitar Modo Misa/Médico (Volver sonido 100%)" : "🤫 Probar Silencio 1 hora (Misa / Médico)", () -> {
            AbueloStore.setTemporaryQuietMinutes(this, quietOn ? 0 : 60);
            AbueloCoreService.enforceSafeState(this, "family_toggle");
            render();
        });

        addBtn(col, "💊 Probar Recordatorio Contextual de Medicina", () -> {
            // Shows the screen with a sample medicine; it is not saved, armed or sent to the family.
            startActivity(new Intent(this, ReminderActivity.class)
                    .putExtra(SystemEventReceiver.EXTRA_REMINDER_ID, "demo"));
        });

        addBtn(col, "📞 Probar Tarjeta de Llamada Perdida", () -> {
            List<AbueloStore.ContactItem> contacts = AbueloStore.contacts(this);
            String phone = (!contacts.isEmpty() && !contacts.get(0).phone.isEmpty())
                    ? contacts.get(0).phone : "600123456";
            NoticeCenter.recordMissedCall(this, phone, System.currentTimeMillis());
            lockAndExitForElder();
        });

        addBtn(col, "✉️ Probar Tarjeta de SMS (Cita Centro de Salud)", () -> {
            NoticeCenter.onIncomingSms(this, "Centro Salud",
                    "Recordatorio de cita médica mañana jueves a las 10:30 en consulta 4.",
                    System.currentTimeMillis());
            lockAndExitForElder();
        });

        addBtn(col, "⚙️ Abrir Ajustes de Android (Wi-Fi / Cuentas)", () -> open(new Intent(Settings.ACTION_SETTINGS)));
        addBtn(col, "🏠 Cambiar Launcher predeterminado", () -> open(new Intent(Settings.ACTION_HOME_SETTINGS)));

        if (isOwner) {
            addBtn(col, "🔓 Liberar Device Owner (Desbloqueo total familiar)", () -> {
                if (AbueloDeviceAdminReceiver.releaseDeviceOwner(this)) {
                    toast("Device Owner liberado limpiamente.");
                    render();
                }
            });
        }

        col.addView(sectionHeader("3. Todas las aplicaciones del sistema:"));
        for (ResolveInfo app : launchableApps()) {
            addAppRow(col, app);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                col.setPadding(pad + b.left, pad + b.top, pad + b.right, pad + b.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(scroll);
        Ui.darkSystemBarIcons(this);
    }

    private void editContact(int slot) {
        List<AbueloStore.ContactItem> contacts = new ArrayList<>(AbueloStore.contacts(this));
        while (contacts.size() <= slot) {
            int color = new int[]{0xFF1D4ED8, 0xFF047857, 0xFFB45309, 0xFFBE123C, 0xFF6D28D9}[contacts.size() % 5];
            contacts.add(new AbueloStore.ContactItem(java.util.UUID.randomUUID().toString(),
                    "Familiar " + (contacts.size() + 1), "Familia", "", "", color, true, false));
        }
        AbueloStore.ContactItem cur = contacts.get(slot);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        box.setPadding(pad, pad, pad, 0);

        EditText name = new EditText(this);
        name.setHint("Nombre (p. ej. Eneko)");
        name.setSingleLine(true);
        name.setText(cur.name.startsWith("Hijos") || cur.name.startsWith("Nietos")
                || cur.name.startsWith("Casa") || cur.name.startsWith("Familiar ")
                ? "" : cur.name);
        box.addView(name);

        EditText phone = new EditText(this);
        phone.setHint("Teléfono");
        phone.setSingleLine(true);
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        phone.setText(cur.phone);
        box.addView(phone);

        new AlertDialog.Builder(this)
                .setTitle("Cara " + (slot + 1))
                .setView(box)
                .setPositiveButton("Guardar", (dialog, which) -> {
                    String newName = name.getText().toString().trim();
                    String newPhone = phone.getText().toString().trim();
                    if (newName.isEmpty()) newName = "Familiar " + (slot + 1);
                    AbueloStore.ContactItem updated = new AbueloStore.ContactItem(
                            cur.id, newName, cur.relation, newPhone, cur.photoPath,
                            cur.colorHex, true, cur.autoAnswer);
                    contacts.set(slot, updated);
                    AbueloStore.saveContacts(this, contacts);
                    AbueloStore.setPendingUpload(this, "elder_contacts", updated.id, true);
                    toast("Cara " + (slot + 1) + " guardada");
                    render();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void pickHomePhoto() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(pick, REQ_HOME_PHOTO);
        } catch (ActivityNotFoundException e) {
            toast("No hay ninguna galería para elegir la foto.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_HOME_PHOTO) return;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (RuntimeException ignored) {}
            AbueloStore.setHomePhotoUri(this, uri.toString());
            toast("Foto de inicio guardada");
        }
        render();
    }

    private TextView sectionHeader(String title) {
        TextView t = Ui.text(this, title, 19, R.color.ink, Ui.WEIGHT_HEAVY);
        t.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 6));
        return t;
    }

    private void addBtn(LinearLayout col, String label, Runnable action) {
        TextView b = Ui.text(this, label, 18, R.color.ink, Ui.WEIGHT_BOLD);
        int pad = Ui.dp(this, 14);
        b.setPadding(pad, pad, pad, pad);
        b.setMinHeight(Ui.dp(this, 56));
        b.setGravity(Gravity.CENTER_VERTICAL);
        Ui.styleCard(v -> action.run(), b, 14f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 8);
        col.addView(b, lp);
    }

    private List<ResolveInfo> launchableApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(main, 0));
        Collator byName = Collator.getInstance(new Locale("es", "ES"));
        apps.sort((a, b) -> byName.compare(a.loadLabel(pm).toString(), b.loadLabel(pm).toString()));
        return apps;
    }

    private void addAppRow(LinearLayout col, ResolveInfo app) {
        PackageManager pm = getPackageManager();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 10);
        row.setPadding(pad, pad, pad, pad);
        String label = app.loadLabel(pm).toString();

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.loadIcon(pm));
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        TextView name = Ui.text(this, label, 18, R.color.ink, Ui.WEIGHT_SEMIBOLD);
        name.setPadding(Ui.dp(this, 12), 0, 0, 0);
        row.addView(name);

        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(app.activityInfo.packageName, app.activityInfo.name);
        Ui.styleCard(v -> open(launch), row, 12f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        col.addView(row, lp);
    }

    private void open(Intent i) {
        AbueloDeviceAdminReceiver.setFamilyMaintenanceMode(this, true);
        try {
            ActivityManager am = getSystemService(ActivityManager.class);
            if (am != null && am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE) {
                stopLockTask();
            }
        } catch (RuntimeException ignored) {}

        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override
                public void onDismissSucceeded() {
                    launchExternalNow(i);
                }
                @Override
                public void onDismissCancelled() {
                    AbueloDeviceAdminReceiver.setFamilyMaintenanceMode(FamilyActivity.this, false);
                    render();
                }
                @Override
                public void onDismissError() {
                    AbueloDeviceAdminReceiver.setFamilyMaintenanceMode(FamilyActivity.this, false);
                    render();
                }
            });
            return;
        }
        launchExternalNow(i);
    }

    private void launchExternalNow(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "cannot open " + i, e);
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
