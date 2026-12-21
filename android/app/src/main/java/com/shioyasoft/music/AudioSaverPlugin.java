package com.shioyasoft.music;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 曲の音声ファイル（mp3）を端末の「Music/Shioya Music」フォルダに保存する（Android だけ・2026-12-21〜）。
 * 保存したファイルは、ほかの音楽アプリやパソコンからも見える。
 * Android 10 以上は許可なしで MediaStore に書く。Android 7〜9 は「ストレージ」の許可をもらってから書く。
 */
@CapacitorPlugin(
    name = "AudioSaver",
    permissions = { @Permission(strings = { Manifest.permission.WRITE_EXTERNAL_STORAGE }, alias = "storage") }
)
public class AudioSaverPlugin extends Plugin {

    private static final String FOLDER = "Shioya Music";

    /** url（音声ファイルの場所）, title, artist */
    @PluginMethod
    public void save(PluginCall call) {
        if (call.getString("url", "").isEmpty()) {
            call.reject("url がありません");
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && getPermissionState("storage") != PermissionState.GRANTED) {
            requestPermissionForAlias("storage", call, "storageCallback");
            return;
        }
        startSave(call);
    }

    @PermissionCallback
    private void storageCallback(PluginCall call) {
        if (getPermissionState("storage") == PermissionState.GRANTED) {
            startSave(call);
        } else {
            call.reject("permission", "PERMISSION_DENIED");
        }
    }

    private void startSave(PluginCall call) {
        new Thread(() -> {
            try {
                String name = saveNow(call.getString("url"), call.getString("title", "Shioya Music"), call.getString("artist", ""));
                JSObject ret = new JSObject();
                ret.put("fileName", name);
                ret.put("folder", "Music/" + FOLDER);
                call.resolve(ret);
            } catch (Exception e) {
                call.reject(e.getMessage() != null ? e.getMessage() : "保存に失敗しました", e);
            }
        }).start();
    }

    private String saveNow(String url, String title, String artist) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);

        String type = conn.getContentType() != null ? conn.getContentType().toLowerCase() : "";
        String ext = "mp3", mime = "audio/mpeg";
        if (type.contains("mp4") || type.contains("m4a") || type.contains("aac")) { ext = "m4a"; mime = "audio/mp4"; }
        else if (type.contains("wav")) { ext = "wav"; mime = "audio/wav"; }
        String fileName = safeName(title) + "." + ext;

        try (InputStream in = conn.getInputStream()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver resolver = getContext().getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Audio.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Audio.Media.MIME_TYPE, mime);
                values.put(MediaStore.Audio.Media.TITLE, title);
                values.put(MediaStore.Audio.Media.ARTIST, artist);
                values.put(MediaStore.Audio.Media.ALBUM, "Shioya Music");
                values.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/" + FOLDER);
                values.put(MediaStore.Audio.Media.IS_PENDING, 1);
                Uri collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                Uri item = resolver.insert(collection, values);
                if (item == null) throw new Exception("保存先を作れませんでした");
                try (OutputStream out = resolver.openOutputStream(item)) {
                    copy(in, out);
                } catch (Exception e) {
                    resolver.delete(item, null, null);
                    throw e;
                }
                values.clear();
                values.put(MediaStore.Audio.Media.IS_PENDING, 0);
                resolver.update(item, values, null, null);
                // 同じ名前があると Android が「(1)」などを付けるので、実際の名前を返す
                try (android.database.Cursor c = resolver.query(item, new String[]{ MediaStore.Audio.Media.DISPLAY_NAME }, null, null, null)) {
                    if (c != null && c.moveToFirst()) fileName = c.getString(0);
                }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FOLDER);
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("フォルダを作れませんでした");
                File file = new File(dir, fileName);
                for (int i = 1; file.exists(); i++) file = new File(dir, safeName(title) + " (" + i + ")." + ext);
                try (OutputStream out = new FileOutputStream(file)) {
                    copy(in, out);
                }
                fileName = file.getName();
                MediaScannerConnection.scanFile(getContext(), new String[]{ file.getAbsolutePath() }, new String[]{ mime }, null);
            }
        } finally {
            conn.disconnect();
        }
        return fileName;
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        out.flush();
    }

    /** ファイル名に使えない文字を外す */
    private static String safeName(String s) {
        String t = (s == null ? "" : s).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) t = "Shioya Music";
        if (t.length() > 80) t = t.substring(0, 80);
        return t;
    }
}
