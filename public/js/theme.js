// しおやミュージック：画面の色（ライト／ダーク）・着せ替えテーマ・文字の大きさを決める（2026-12-19〜）
// 全ページの head で、css/style.css より前に読む（描く前に色を決めて、ちらつかないように）。
//
// localStorage
//   shioyaMusic_mode  : "auto"（端末の設定に合わせる・初め）／"light"／"dark"
//   shioyaMusic_theme : 着せ替えテーマの ID（"theme-default" ＝いつもの色。ほかを着ている間はそちらが優先）
//   shioyaMusic_text  : "m"（標準・初め）／"l"（大）／"xl"（特大）
// <html> の data-mode・data-theme・data-text・data-design に入れ、style.css が色と大きさを変える。
(function () {
    var root = document.documentElement;
    var mq = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;

    function get(key, def) {
        try { return localStorage.getItem(key) || def; } catch (e) { return def; }
    }
    function set(key, val) {
        try { localStorage.setItem(key, val); } catch (e) {}
    }

    function apply() {
        var mode = get("shioyaMusic_mode", "auto");
        var dark = mode === "dark" || (mode === "auto" && mq && mq.matches);
        root.setAttribute("data-mode", dark ? "dark" : "light");
        root.setAttribute("data-theme", get("shioyaMusic_theme", "theme-default"));
        root.setAttribute("data-text", get("shioyaMusic_text", "m"));
        // プレミアムのテーマ（¥300）だけは前のデザイン（2026-12-19 より前の見た目）で表示する（塩谷さんの決定）
        var theme = get("shioyaMusic_theme", "theme-default");
        root.setAttribute("data-design", theme.indexOf("theme-premium-") === 0 ? "classic" : "new");
        // ブラウザの上の帯の色（上の帯と同じ色）
        var meta = document.querySelector('meta[name="theme-color"]');
        if (meta) {
            var c = getComputedStyle(root).getPropertyValue("--band-bg").trim();
            if (c) meta.setAttribute("content", c.indexOf("var(") === 0 ? (dark ? "#202020" : "#290F0E") : c);
        }
    }

    window.ShioyaTheme = {
        apply: apply,
        getMode: function () { return get("shioyaMusic_mode", "auto"); },
        getTheme: function () { return get("shioyaMusic_theme", "theme-default"); },
        getText: function () { return get("shioyaMusic_text", "m"); },
        setMode: function (m) { set("shioyaMusic_mode", m); apply(); },
        setTheme: function (t) { set("shioyaMusic_theme", t || "theme-default"); apply(); },
        setText: function (t) { set("shioyaMusic_text", t); apply(); }
    };

    apply();
    if (mq) {
        if (mq.addEventListener) mq.addEventListener("change", apply);
        else if (mq.addListener) mq.addListener(apply);
    }
    document.addEventListener("DOMContentLoaded", apply);
})();

// Android の「戻る」（MainActivity.java が呼ぶ）：開いている画面（.modal-overlay.show）があれば、
// 一番上のものの背景を押したのと同じにして閉じ、true を返す。画面ごとの閉じる処理（お知らせの「今日はもう表示しない」など）がそのまま動く。
// 何も開いていなければ false（ページを戻る・アプリを裏へ回すのは Android 側）（2026-12-19〜）
window.shioyaHandleBack = function () {
    var open = document.querySelectorAll(".modal-overlay.show");
    if (!open.length) return false;
    open[open.length - 1].click();
    return true;
};
