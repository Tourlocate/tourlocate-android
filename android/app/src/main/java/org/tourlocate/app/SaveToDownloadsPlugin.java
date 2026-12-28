package org.tourlocate.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Projekteigenes Plugin: sichert eine Base64-Datei in den ÖFFENTLICHEN
 * Download-Ordner (sichtbar für alle Datei-Apps, unabhängig von der
 * App-Installation). Nötig, weil die WebView blob-/&lt;a download&gt;-Exporte nicht
 * ablegt und der Teilen-Dialog den Download-Ordner nicht zuverlässig als Ziel
 * anbietet (z. B. Samsung „Eigene Dateien" fehlt dort).
 *
 * Analog zum GalleryPlugin: Android 10+ (API 29) via MediaStore.Downloads mit
 * RELATIVE_PATH, OHNE jede Berechtigung; Android ≤ 9 direkt in den Download-Ordner
 * (WRITE_EXTERNAL_STORAGE, im Manifest auf maxSdkVersion=28 begrenzt) + MediaScanner.
 */
@CapacitorPlugin(name = "SaveToDownloads")
public class SaveToDownloadsPlugin extends Plugin {

    @PluginMethod
    public void save(PluginCall call) {
        String data = call.getString("data");
        String fileName = call.getString("fileName");
        String mimeType = call.getString("mimeType", "application/octet-stream");
        if (data == null || fileName == null) {
            call.reject("no-data");
            return;
        }

        // Optionales „data:...;base64,"-Präfix abschneiden.
        int comma = data.indexOf(',');
        if (data.startsWith("data:") && comma >= 0) {
            data = data.substring(comma + 1);
        }

        byte[] bytes;
        try {
            bytes = Base64.decode(data, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            call.reject("bad-base64", e);
            return;
        }

        try {
            Uri uri = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ? saveViaMediaStore(bytes, fileName, mimeType)
                : saveLegacy(bytes, fileName, mimeType);
            JSObject ret = new JSObject();
            ret.put("uri", uri != null ? uri.toString() : null);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("save-failed", e);
        }
    }

    // Android 10+ : öffentlicher Eintrag in Download/ über MediaStore, keine Berechtigung nötig.
    private Uri saveViaMediaStore(byte[] bytes, String fileName, String mimeType) throws Exception {
        ContentResolver resolver = getContext().getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        values.put(MediaStore.Downloads.IS_PENDING, 1);

        Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri item = resolver.insert(collection, values);
        if (item == null) throw new Exception("insert-returned-null");

        try (OutputStream os = resolver.openOutputStream(item)) {
            if (os == null) throw new Exception("openOutputStream-null");
            os.write(bytes);
        }

        // Eintrag freigeben (IS_PENDING zurücksetzen), sonst bleibt er unsichtbar.
        values.clear();
        values.put(MediaStore.Downloads.IS_PENDING, 0);
        resolver.update(item, values, null, null);
        return item;
    }

    // Android ≤ 9 : direkt in den öffentlichen Download-Ordner + Medien-Index anstoßen.
    private Uri saveLegacy(byte[] bytes, String fileName, String mimeType) throws Exception {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("mkdirs-failed");
        File out = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(bytes);
        }
        MediaScannerConnection.scanFile(getContext(),
            new String[]{ out.getAbsolutePath() }, new String[]{ mimeType }, null);
        return Uri.fromFile(out);
    }
}
