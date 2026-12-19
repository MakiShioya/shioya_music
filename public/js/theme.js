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

// 塩谷さんの手書きのボタンの絵（image/*.png。2026-12-19 に戻した）。
// どの絵も、クリーム色（暗い地用）と焦げ茶の「2」（明るい地用）の2つがある（like・note・play・stop は1つだけ）。
// テーマごとに覚えさせず、ボタンの字の色（currentColor）が明るければクリーム色、暗ければ焦げ茶を選ぶ。
// こうすると、ライト・ダーク・8つのテーマ・プレミアム（前のデザイン）のどれでも、地に合った方になる。
(function () {
    var HAS_DARK = { download: 1, hart: 1, help: 1, info: 1, loop: 1, mute: 1, mypage: 1, setting: 1, shuffle: 1, volume: 1 };
    function isLight(color) {
        var m = color && color.match(/[\d.]+/g);
        if (!m || m.length < 3) return true;
        var lum = (0.299 * m[0] + 0.587 * m[1] + 0.114 * m[2]) / 255;
        return lum > 0.55;
    }
    function refresh() {
        var imgs = document.querySelectorAll("img.hand-ico");
        for (var i = 0; i < imgs.length; i++) {
            var img = imgs[i];
            var name = img.getAttribute("data-icon");
            var host = img.parentElement || img;
            var dark = HAS_DARK[name] && !isLight(getComputedStyle(host).color);
            var src = "image/" + name + (dark ? "2" : "") + ".png";
            if (img.getAttribute("src") !== src) img.setAttribute("src", src);
        }
    }
    window.shioyaRefreshHandIcons = refresh;
    // 画面の色・テーマが変わったとき（theme.js が html の data-* を書き換える）に選び直す
    if (window.MutationObserver) {
        new MutationObserver(function () { requestAnimationFrame(refresh); })
            .observe(document.documentElement, { attributes: true, attributeFilter: ["data-mode", "data-theme", "data-design"] });
    }
    document.addEventListener("DOMContentLoaded", refresh);
    window.addEventListener("load", refresh);
})();
