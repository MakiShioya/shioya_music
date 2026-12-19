package com.shioyasoft.music;

import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.browser.customtabs.CustomTabsIntent;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Apple でログイン（Android）。Android には Apple の部品がないので、Apple の Web のログイン画面を
 * Chrome のカスタムタブで開く。ログインが終わると Apple が
 * https://music.shioya-soft.com/apple-callback.html に結果（# の後ろ）を付けて戻し、
 * そのページが com.shioyasoft.music://apple-callback へ渡してアプリに戻ってくる。
 *
 * iPhone の AuthPlugin.swift と同じ名前・同じ返し方（idToken, rawNonce, authorizationCode）にして、
 * JS の処理を共通にしている。Android では clientId（Services ID）も返す（退会のときの連携解除に使う）。
 */
@CapacitorPlugin(name = "AuthPlugin")
public class AuthPlugin extends Plugin {

    /** Apple Developer の「Services ID」。Web のログイン画面ではこれがアプリの名札になる */
    static final String APPLE_SERVICES_ID = "com.shioyasoft.music.signin";
    static final String APPLE_REDIRECT_URI = "https://music.shioya-soft.com/apple-callback.html";

    private PluginCall pendingCall;
    private String pendingNonce;
    private String pendingState;
    private boolean returned;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @PluginMethod
    public void signInWithApple(PluginCall call) {
        if (pendingCall != null) {
            pendingCall.reject("cancel");
        }
        pendingCall = call;
        pendingNonce = randomString(32);
        pendingState = randomString(24);
        returned = false;

        // 何も頼まない（scope なし）ときだけ、結果を # の後ろで受け取れる（Apple の決まり）
        Uri url = Uri.parse("https://appleid.apple.com/auth/authorize").buildUpon()
                .appendQueryParameter("client_id", APPLE_SERVICES_ID)
                .appendQueryParameter("redirect_uri", APPLE_REDIRECT_URI)
                .appendQueryParameter("response_type", "code id_token")
                .appendQueryParameter("response_mode", "fragment")
                .appendQueryParameter("nonce", sha256(pendingNonce))
                .appendQueryParameter("state", pendingState)
                .build();

        getActivity().runOnUiThread(() -> {
            try {
                new CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(getActivity(), url);
            } catch (Exception e) {
                // Chrome などがない端末では、ふつうのブラウザで開く
                try {
                    getActivity().startActivity(new Intent(Intent.ACTION_VIEW, url));
                } catch (Exception e2) {
                    rejectPending("ログインの画面を開けませんでした");
                }
            }
        });
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        Uri data = intent.getData();
        if (data == null || !"com.shioyasoft.music".equals(data.getScheme()) || !"apple-callback".equals(data.getHost())) return;
        returned = true;
        if (pendingCall == null) return;

        // 結果は # の後ろ（fragment）に「code=...&id_token=...&state=...」の形で入っている
        Uri params = Uri.parse("x://x?" + (data.getEncodedFragment() != null ? data.getEncodedFragment() : ""));
        String error = params.getQueryParameter("error");
        String state = params.getQueryParameter("state");
        String idToken = params.getQueryParameter("id_token");
        String code = params.getQueryParameter("code");

        if (error != null) {
            rejectPending("user_cancelled_authorize".equals(error) ? "cancel" : "Apple のログインでエラー: " + error);
            return;
        }
        if (state == null || !state.equals(pendingState) || idToken == null) {
            rejectPending("Apple のログインの結果を確かめられませんでした");
            return;
        }
        JSObject ret = new JSObject();
        ret.put("status", "success");
        ret.put("idToken", idToken);
        ret.put("rawNonce", pendingNonce);
        ret.put("authorizationCode", code != null ? code : "");
        ret.put("clientId", APPLE_SERVICES_ID);
        PluginCall call = pendingCall;
        clearPending();
        call.resolve(ret);
    }

    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        // ログインせずにカスタムタブを閉じて戻ってきたときは、取り消しとして返す。
        // （ログインして戻ってきたときは、先に handleOnNewIntent が来る。念のため少し待つ）
        if (pendingCall == null) return;
        handler.postDelayed(() -> {
            if (pendingCall != null && !returned) rejectPending("cancel");
        }, 800);
    }

    private void rejectPending(String message) {
        if (pendingCall == null) return;
        PluginCall call = pendingCall;
        clearPending();
        call.reject(message);
    }

    private void clearPending() {
        pendingCall = null;
        pendingNonce = null;
        pendingState = null;
    }

    private static String randomString(int length) {
        final String chars = "0123456789ABCDEFGHIJKLMNOPQRSTUVXYZabcdefghijklmnopqrstuvwxyz-._";
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) sb.append(chars.charAt(random.nextInt(chars.length())));
        return sb.toString();
    }

    private static String sha256(String input) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
