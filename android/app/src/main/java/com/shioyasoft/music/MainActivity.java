package com.shioyasoft.music;

import android.os.Bundle;
import android.webkit.WebView;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        // このアプリだけの部品（iPhone の AuthPlugin.swift などに当たるもの）を登録する
        registerPlugin(AuthPlugin.class);
        registerPlugin(GoogleAuthPlugin.class);
        registerPlugin(MusicControlsPlugin.class);
        super.onCreate(savedInstanceState);

        // 「戻る」：前のページ（マイページ→トップなど）があれば戻る。トップの画面では、アプリを終わらせずに裏へ回す。
        // そのまま終わらせると WebView ごと消えて、再生中の曲が止まってしまうため（2026-12-19〜）
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView webView = getBridge() != null ? getBridge().getWebView() : null;
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    moveTaskToBack(true);
                }
            }
        });
    }
}
