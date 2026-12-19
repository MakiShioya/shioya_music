package com.shioyasoft.music;

import android.content.Intent;

import androidx.core.content.ContextCompat;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * JS（index.html）から通知欄の曲名・再生の状態を更新し、通知欄のボタンが押されたら JS に知らせる。
 * iPhone では WebView の navigator.mediaSession がそのままロック画面に出るが、
 * Android の WebView は出さないので、この部品で代わりをする（Android だけ）。
 */
@CapacitorPlugin(name = "MusicControls")
public class MusicControlsPlugin extends Plugin {

    @Override
    public void load() {
        MusicPlaybackService.listener = (action, seekTime) -> {
            JSObject data = new JSObject();
            data.put("action", action);
            if (seekTime >= 0) data.put("seekTime", seekTime);
            notifyListeners("action", data);
        };
    }

    /** title, artist, artwork（アプリの中の画像の場所）, playing, position, duration（秒） */
    @PluginMethod
    public void update(PluginCall call) {
        Intent intent = new Intent(getContext(), MusicPlaybackService.class);
        intent.setAction(MusicPlaybackService.ACTION_UPDATE);
        intent.putExtra("title", call.getString("title", ""));
        intent.putExtra("artist", call.getString("artist", ""));
        intent.putExtra("artwork", call.getString("artwork", ""));
        intent.putExtra("playing", call.getBoolean("playing", false));
        intent.putExtra("position", call.getDouble("position", 0.0));
        intent.putExtra("duration", call.getDouble("duration", 0.0));
        try {
            if (call.getBoolean("playing", false)) {
                ContextCompat.startForegroundService(getContext(), intent);
            } else if (MusicPlaybackService.instance != null) {
                // 止めている間は、動いているサービスに直接伝える（裏からはサービスを始め直せないことがあるため）
                MusicPlaybackService.instance.apply(intent);
            }
            call.resolve();
        } catch (Exception e) {
            call.reject("通知を更新できませんでした: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        if (MusicPlaybackService.instance != null) MusicPlaybackService.instance.finish();
        call.resolve();
    }

    @Override
    protected void handleOnDestroy() {
        MusicPlaybackService.listener = null;
        if (MusicPlaybackService.instance != null) MusicPlaybackService.instance.finish();
    }
}
