package com.shioyasoft.music;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.media.app.NotificationCompat.MediaStyle;
import androidx.media.session.MediaButtonReceiver;

import java.io.InputStream;

/**
 * 画面を閉じても音楽が止められないようにするための「前面サービス」。
 * Android は、裏に回ったアプリをしばらくすると凍らせる（音が止まる）。
 * 再生中は通知欄に曲名と操作ボタンを出し、このサービスを動かしておくことで、裏でも鳴り続ける。
 * 音そのものは WebView（index.html の audio）が鳴らし、ここは通知とボタンの受け付けだけをする。
 */
public class MusicPlaybackService extends Service {

    static final String CHANNEL_ID = "playback";
    static final int NOTIFICATION_ID = 1;

    static final String ACTION_UPDATE = "com.shioyasoft.music.UPDATE";
    static final String ACTION_STOP = "com.shioyasoft.music.STOP";

    private static MediaSessionCompat session;
    /** 動いている間だけ入る（プラグインから直接伝えるため） */
    static MusicPlaybackService instance;

    private String title = "";
    private String artist = "";
    private String artworkPath = "";
    private Bitmap artwork;
    private boolean playing = false;
    private long positionMs = 0;
    private long durationMs = 0;

    /** 通知欄・イヤホン・ロック画面のボタンが押されたとき、JS に伝える（MusicControlsPlugin が受け取る） */
    interface ActionListener { void onAction(String action, double seekTime); }
    static ActionListener listener;

    static MediaSessionCompat getSession(Context context) {
        if (session == null) {
            session = new MediaSessionCompat(context.getApplicationContext(), "ShioyaMusic");
            session.setCallback(new MediaSessionCompat.Callback() {
                @Override public void onPlay() { send("play", -1); }
                @Override public void onPause() { send("pause", -1); }
                @Override public void onSkipToNext() { send("nexttrack", -1); }
                @Override public void onSkipToPrevious() { send("previoustrack", -1); }
                @Override public void onSeekTo(long pos) { send("seekto", pos / 1000.0); }
                @Override public void onStop() { send("pause", -1); }
            });
            session.setActive(true);
        }
        return session;
    }

    private static void send(String action, double seekTime) {
        if (listener != null) listener.onAction(action, seekTime);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        getSession(this);
        instance = this;
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    void finish() {
        stopForegroundCompat(true);
        stopSelf();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // 通知のボタン（MediaButtonReceiver 経由）から来たものは、ここで MediaSession に渡す
        MediaButtonReceiver.handleIntent(getSession(this), intent);

        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            finish();
            return START_NOT_STICKY;
        }
        // startForegroundService で起こされたときは、すぐに一度は前面サービスにする約束がある
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(),
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : 0);
        apply(intent);
        return START_NOT_STICKY;
    }

    /** 曲名・再生の状態を受け取り、MediaSession と通知を新しくする */
    void apply(Intent intent) {
        if (intent != null && ACTION_UPDATE.equals(intent.getAction())) {
            title = nonNull(intent.getStringExtra("title"));
            artist = nonNull(intent.getStringExtra("artist"));
            playing = intent.getBooleanExtra("playing", false);
            positionMs = (long) (intent.getDoubleExtra("position", 0) * 1000);
            durationMs = (long) (intent.getDoubleExtra("duration", 0) * 1000);
            String path = nonNull(intent.getStringExtra("artwork"));
            if (!path.equals(artworkPath)) {
                artworkPath = path;
                artwork = loadArtwork(path);
            }
        }
        updateSession();
        Notification notification = buildNotification();
        if (playing) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification,
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : 0);
        } else {
            // 止めている間は、通知を残したまま前面サービスをやめる（通知を横に払って消せるように）
            stopForegroundCompat(false);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NOTIFICATION_ID, notification);
        }
    }

    private void stopForegroundCompat(boolean removeNotification) {
        ServiceCompat.stopForeground(this, removeNotification ? ServiceCompat.STOP_FOREGROUND_REMOVE : ServiceCompat.STOP_FOREGROUND_DETACH);
    }

    private void updateSession() {
        MediaSessionCompat s = getSession(this);
        MediaMetadataCompat.Builder meta = new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Shioya Music");
        if (durationMs > 0) meta.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs);
        if (artwork != null) meta.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
        s.setMetadata(meta.build());

        s.setPlaybackState(new PlaybackStateCompat.Builder()
                .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE
                        | PlaybackStateCompat.ACTION_PLAY_PAUSE
                        | PlaybackStateCompat.ACTION_SKIP_TO_NEXT | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackStateCompat.ACTION_SEEK_TO)
                .setState(playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED,
                        positionMs, playing ? 1f : 0f)
                .build());
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_music)
                .setContentTitle(title)
                .setContentText(artist)
                .setLargeIcon(artwork)
                .setContentIntent(contentIntent)
                .setDeleteIntent(MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_STOP))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .addAction(R.drawable.ic_stat_prev, "前の曲",
                        MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS))
                .addAction(playing ? R.drawable.ic_stat_pause : R.drawable.ic_stat_play, playing ? "一時停止" : "再生",
                        MediaButtonReceiver.buildMediaButtonPendingIntent(this,
                                playing ? PlaybackStateCompat.ACTION_PAUSE : PlaybackStateCompat.ACTION_PLAY))
                .addAction(R.drawable.ic_stat_next, "次の曲",
                        MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_SKIP_TO_NEXT))
                .setStyle(new MediaStyle()
                        .setMediaSession(getSession(this).getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "再生中の曲", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }

    /** ジャケットの絵は、アプリの中の画像（public/image/...）を読む */
    private Bitmap loadArtwork(String path) {
        if (path.isEmpty()) return null;
        try {
            String p = path;
            int q = p.indexOf('?');
            if (q >= 0) p = p.substring(0, q);
            int host = p.indexOf("://");
            if (host >= 0) { // https://localhost/image/... のような形なら、住所の後ろだけを使う
                int slash = p.indexOf('/', host + 3);
                p = slash >= 0 ? p.substring(slash + 1) : "";
            }
            while (p.startsWith("/")) p = p.substring(1);
            try (InputStream in = getAssets().open("public/" + p)) {
                return BitmapFactory.decodeStream(in);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static String nonNull(String s) { return s == null ? "" : s; }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // 最近使ったアプリの一覧から払って閉じたら、通知も消してサービスを終える
        finish();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
