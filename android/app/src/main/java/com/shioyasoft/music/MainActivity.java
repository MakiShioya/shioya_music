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
        registerPlugin(AudioSaverPlugin.class);
        super.onCreate(savedInstanceState);

        // 「戻る」（2026-12-19〜）
        // 1. 開いている画面（ヘルプ・設定・ログインなど）があれば、それを閉じる（theme.js の shioyaHandleBack）
        // 2. なければ、前のページ（マイページ→トップなど）に戻る
        // 3. トップの画面では、アプリを終わらせずに裏へ回す（終わらせると WebView ごと消えて、再生中の曲が止まるため）
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView webView = getBridge() != null ? getBridge().getWebView() : null;
                if (webView == null) {
                    moveTaskToBack(true);
                    return;
                }
                webView.evaluateJavascript(
                        "(window.shioyaHandleBack && window.shioyaHandleBack()) ? 'closed' : 'none'",
                        result -> {
                            if ("\"closed\"".equals(result)) return;
                            if (webView.canGoBack()) {
                                webView.goBack();
                            } else {
                                moveTaskToBack(true);
                            }
                        });
            }
        });
    }
}
