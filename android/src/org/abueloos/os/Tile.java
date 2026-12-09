package org.abueloos.os;

import android.content.Context;
import android.content.Intent;
import android.provider.ContactsContract;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;

/**
 * Modular zero-scroll home screen tiles with bespoke Nano Banana 3D illustrations
 * and distinct color-coded physical button bezels + bottom action pills.
 */
final class Tile {
    final String key;
    final int labelRes;
    final int iconRes;
    final int pillColorRes;
    final int lipColorRes;
    final Class<?> internalActivity;
    final String[] externalPackages;

    private Tile(String key, int labelRes, int iconRes, int pillColorRes, int lipColorRes,
                 Class<?> internalActivity, String... externalPackages) {
        this.key = key;
        this.labelRes = labelRes;
        this.iconRes = iconRes;
        this.pillColorRes = pillColorRes;
        this.lipColorRes = lipColorRes;
        this.internalActivity = internalActivity;
        this.externalPackages = externalPackages;
    }

    static final String WHATSAPP = "com.whatsapp";
    static final String CHROME = "com.android.chrome";
    static final String YOUTUBE = "com.google.android.youtube";
    static final String FACEBOOK = "com.facebook.katana";
    static final String GALLERY_COLOROS = "com.coloros.gallery3d";
    static final String GALLERY_GOOGLE = "com.google.android.apps.photos";

    /** The contacts app differs between AOSP, ColorOS and Google editions. */
    static final String[] CONTACTS_PACKAGES = {
            "com.android.contacts",
            "com.coloros.contacts",
            "com.oppo.contacts",
            "com.google.android.contacts"
    };

    /** Same for the stock camera: ColorOS, AOSP and Google names. */
    static final String[] CAMERA_PACKAGES = {
            "com.oppo.camera",
            "com.coloros.camera",
            "com.android.camera",
            "com.android.camera2",
            "com.google.android.GoogleCamera"
    };

    static boolean isInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static boolean anyInstalled(Context c, String[] packages) {
        for (String pkg : packages) {
            if (isInstalled(c, pkg)) return true;
        }
        return false;
    }

    /**
     * The six big keys that fit on the home screen without shrinking them.
     * Chrome, YouTube, Facebook and bank live one tap away in MÁS APPS.
     */
    static List<Tile> homeTiles(Context c) {
        List<Tile> list = new ArrayList<>();
        list.add(new Tile("phone", R.string.tile_phone, R.drawable.nb_tile_phone,
                R.color.call_green, R.color.call_green_dark, DialerActivity.class));

        if (anyInstalled(c, CONTACTS_PACKAGES)) {
            list.add(new Tile("contacts", R.string.tile_contacts, 0,
                    R.color.contacts_indigo, R.color.contacts_indigo_dark, null,
                    CONTACTS_PACKAGES));
        }

        // WhatsApp is on by default whenever it is installed; the family can hide it.
        // iconRes 0: TileView shows the icon of the installed app, so it never looks like LLAMAR.
        if (AbueloStore.isTileEnabled(c, "whatsapp", isInstalled(c, WHATSAPP))) {
            list.add(new Tile("whatsapp", R.string.tile_whatsapp, 0,
                    R.color.whatsapp_green, R.color.whatsapp_green_dark, null, WHATSAPP));
        }

        boolean galleryInstalled = isInstalled(c, GALLERY_COLOROS) || isInstalled(c, GALLERY_GOOGLE);
        if (AbueloStore.isTileEnabled(c, "gallery", galleryInstalled)) {
            list.add(new Tile("gallery", R.string.tile_gallery, 0,
                    R.color.gallery_teal, R.color.gallery_teal_dark, null,
                    GALLERY_COLOROS, GALLERY_GOOGLE));
        }

        if (anyInstalled(c, CAMERA_PACKAGES)) {
            list.add(new Tile("camera", R.string.tile_camera, 0,
                    R.color.camera_slate, R.color.camera_slate_dark, null,
                    CAMERA_PACKAGES));
        }

        list.add(new Tile("more", R.string.tile_more, R.drawable.ic_more_apps,
                R.color.band_soft, R.color.band, MoreAppsActivity.class));
        return list;
    }

    /** Second screen: the rest of the everyday apps, still with huge keys. */
    static List<Tile> moreTiles(Context c) {
        List<Tile> list = new ArrayList<>();
        if (AbueloStore.isTileEnabled(c, "chrome", isInstalled(c, CHROME))) {
            list.add(new Tile("chrome", R.string.tile_chrome, 0,
                    R.color.chrome_blue, R.color.chrome_blue_dark, null, CHROME));
        }
        if (AbueloStore.isTileEnabled(c, "youtube", isInstalled(c, YOUTUBE))) {
            list.add(new Tile("youtube", R.string.tile_youtube, 0,
                    R.color.youtube_red, R.color.youtube_red_dark, null, YOUTUBE));
        }
        if (AbueloStore.isTileEnabled(c, "facebook", isInstalled(c, FACEBOOK))) {
            list.add(new Tile("facebook", R.string.tile_facebook, 0,
                    R.color.facebook_blue, R.color.facebook_blue_dark, null, FACEBOOK));
        }
        if (AbueloStore.isTileEnabled(c, "bank", false)) {
            list.add(new Tile("bank", R.string.tile_bank, R.drawable.nb_tile_bank,
                    R.color.bank_navy, R.color.bank_navy_dark, null,
                    "es.lacaixa.mobile.android.newwapicon",
                    "com.bbva.bbvacontigo",
                    "es.bancosantander.apps"));
        }
        return list;
    }

    Intent launchIntent(Context c) {
        if (internalActivity != null) {
            return new Intent(c, internalActivity);
        }
        // Open the contacts TAB (not the dialer tab) and avoid the "change default dialer"
        // prompt that the AOSP/ColorOS phone app shows when launched as a normal app.
        if ("contacts".equals(key)) {
            Intent i = new Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI);
            if (i.resolveActivity(c.getPackageManager()) != null) return i;
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS);
            if (main.resolveActivity(c.getPackageManager()) != null) return main;
        }
        if ("camera".equals(key)) {
            Intent i = new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            if (i.resolveActivity(c.getPackageManager()) != null) return i;
        }
        for (String pkg : externalPackages) {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) return i;
        }
        return null;
    }
}
