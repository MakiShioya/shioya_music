// js/auth.js
console.log("🚀 auth.js が読み込まれました！");
const firebaseConfig = {
    apiKey: SHIOYA_CONFIG.FIREBASE_API_KEY, 
    authDomain: "shioya-shogi.firebaseapp.com",
    projectId: "shioya-shogi",
    storageBucket: "shioya-shogi.firebasestorage.app",
    messagingSenderId: "400460108408",
    appId: "1:400460108408:web:0d43db04b02cce5230538d",
    measurementId: "G-K9ZLW8L09J"
};

const capPlugins = (window.Capacitor && window.Capacitor.Plugins) ? window.Capacitor.Plugins : {};

if (!firebase.apps.length) {
    firebase.initializeApp(firebaseConfig);
}
const db = firebase.firestore();
db.settings({
    experimentalForceLongPolling: true
});
const auth = firebase.auth();

// RevenueCat（App Store・Google Play の購入）を使える状態にする。使えるようになったら true を返す。
// 鍵が空のまま configure を呼ぶと Android ではアプリが落ちるので、鍵が無いときは呼ばずに false を返す（2026-12-19〜）
async function initRevenueCat() {
    const isNative = window.Capacitor && window.Capacitor.isNativePlatform();
    if (!isNative) return false;
    // RevenueCat の鍵は App Store 用（appl_）と Google Play 用（goog_）で違う
    const isAndroid = window.Capacitor.getPlatform && window.Capacitor.getPlatform() === 'android';
    const apiKey = isAndroid ? SHIOYA_CONFIG.REVENUECAT_API_KEY_ANDROID : SHIOYA_CONFIG.REVENUECAT_API_KEY;
    if (!apiKey) {
        console.warn("RevenueCat の鍵が無いので、購入の機能を止めています");
        return false;
    }
    try {
        await window.Capacitor.Plugins.Purchases.configure({ apiKey: apiKey });
        console.log("RevenueCat 初期化完了");
        return true;
    } catch (e) {
        console.error("RevenueCat 初期化エラー:", e);
        return false;
    }
}
const revenueCatReady = initRevenueCat();
// RevenueCat の初期化とログイン（logIn）が終わるのを待つための約束。ログイン状態が変わるたびに作り直す
let revenueCatIdentityReady = revenueCatReady;

function safeAlert(msg, callback) {
    alert(msg);
    if (callback) callback();
}

function safeConfirm(msg, yesCallback) {
    if (confirm(msg)) {
        if (yesCallback) yesCallback();
    }
}

// ユーザー状態監視
auth.onAuthStateChanged(async (user) => {
    const authButtons = document.getElementById("authButtons");
    const loggedInStatusArea = document.getElementById("loggedInStatusArea");
    const userNameDisplay = document.getElementById("userNameDisplay");
    const loginProviderText = document.getElementById("loginProviderText");
    const userGoldDisplay = document.getElementById("userGoldDisplay");

    revenueCatIdentityReady = (async () => {
        if (!(await revenueCatReady)) return;
        const Purchases = window.Capacitor.Plugins.Purchases;
        try {
            if (user) {
                await Purchases.logIn({ appUserID: user.uid });
            } else {
                // ログアウトした時だけ RevenueCat も匿名の人に戻す。
                // 初めから匿名の人に logOut を呼ぶとエラーになるので、匿名かどうかを先に確かめる
                const { isAnonymous } = await Purchases.isAnonymous();
                if (!isAnonymous) await Purchases.logOut();
            }
        } catch (e) {
            console.error("RevenueCat logIn/logOut error:", e);
        }
    })();

    if (user) {
        await revenueCatIdentityReady;
        const userRef = db.collection("users").doc(user.uid);
        const userDoc = await userRef.get();
        let displayName = user.displayName;

        if (userDoc.exists) {
            const data = userDoc.data();
            if (!displayName && data.name) displayName = data.name;
            if (userGoldDisplay && data.gold !== undefined) {
                userGoldDisplay.innerText = data.gold;
            }
        }
        if (!displayName) displayName = (user.email || "").split("@")[0] || "ユーザー";

        if (authButtons) authButtons.style.display = "none";
        if (loggedInStatusArea) {
            loggedInStatusArea.style.display = "block";
            if (userNameDisplay) userNameDisplay.innerText = displayName;
        }

        if (loginProviderText) {
            let providerName = "しおやアカウント";
            if (user.providerData && user.providerData.length > 0) {
                const pid = user.providerData[0].providerId;
                if (pid === "google.com") providerName = "Google";
                else if (pid === "apple.com") providerName = "Apple";
            }
            loginProviderText.innerText = providerName;
        }
    } else {
        if (authButtons) authButtons.style.display = "flex";
        if (loggedInStatusArea) loggedInStatusArea.style.display = "none";
    }
});

function showAuthModal() {
    console.log("🛠 showAuthModal がクリックされました！");
    const modal = document.getElementById("authModal");
    
    if (modal) {
        // 直接 style をいじるのではなく、クラスを追加する
        modal.classList.add('show');
        console.log("✅ モーダルに .show クラスを追加しました");
    } else {
        console.error("❌ 'authModal' という ID の要素が見つかりません！");
    }
}
function closeAuthModal() {
    const modal = document.getElementById("authModal");
    if (modal) {
        // クラスを削除する
        modal.classList.remove('show');
        console.log("✅ モーダルから .show クラスを削除しました");
    }
}

// registerUser 関数の中身を以下のように更新
function registerUser() {
    const email = document.getElementById("authEmail").value;
    const pass = document.getElementById("authPass").value;
    const tempName = "新規ユーザー"; 

    if (!email || !pass) { 
        safeAlert("メールとパスワードを入力してください"); 
        return; 
    }

    auth.createUserWithEmailAndPassword(email, pass).then((cred) => {
        const user = cred.user;
        user.updateProfile({ displayName: tempName }).then(() => {
            return db.collection("users").doc(user.uid).set({
                name: tempName, 
                createdAt: firebase.firestore.FieldValue.serverTimestamp(),
                gold: 100, // 共通ポイント
                // ▼ ミュージック用の初期設定を追加
                ownedMusicIcons: ['icon-default'],
                ownedMusicThemes: ['theme-default'],
                currentMusicIcon: 'icon-default',
                currentMusicTheme: 'theme-default'
            }, { merge: true });
        }).then(() => {
            // ... (以下、名前入力モーダルの処理などはそのまま)
            safeAlert("登録ありがとうございます！\nあなたのお名前を教えてください！", () => {
                closeAuthModal();
                setTimeout(() => {
                    showNameEditModal();
                }, 300);
            });
        });
    }).catch((error) => { 
        let msg = "登録失敗: " + error.message;
        if (error.code === "auth/email-already-in-use") msg = "そのメールアドレスは既に使用されています。";
        if (error.code === "auth/weak-password") msg = "パスワードは6文字以上にしてください。";
        safeAlert(msg); 
    });
}

function loginUser() {
    const email = document.getElementById("authEmail").value;
    const pass = document.getElementById("authPass").value;
    if (!email || !pass) { safeAlert("メールとパスワードを入力してください"); return; }
    
    auth.signInWithEmailAndPassword(email, pass).then(async (cred) => {
        const doc = await db.collection("users").doc(cred.user.uid).get();
        const userName = doc.exists ? (doc.data().name || "ユーザー") : "ユーザー";
        safeAlert(`${userName} さんとしてログインしました！`, () => {
            closeAuthModal();
        });
    }).catch((error) => { 
        safeAlert("ログインに失敗しました。\nメールアドレスかパスワードが間違っています。"); 
    });
}

function logoutUser() {
    safeConfirm("ログアウトしますか？", () => {
        auth.signOut().then(() => { 
            safeAlert("ログアウトしました。", () => {
                closeAuthModal();
            });
        });
    });
}

function showNameEditModal() {
    const user = auth.currentUser;
    if (!user) return;
    
    const currentName = document.getElementById("userNameDisplay") ? document.getElementById("userNameDisplay").textContent : "";
    document.getElementById("newNameInput").value = currentName;
    
    const modal = document.getElementById("nameEditModal");
    if (modal) {
        // .style.display ではなく .classList.add を使う
        modal.classList.add('show');
        console.log("✅ 名前変更モーダルを表示しました");
    }
}

function closeNameEditModal() { 
    const modal = document.getElementById("nameEditModal");
    if (modal) {
        // .style.display ではなく .classList.remove を使う
        modal.classList.remove('show');
    }
}

function saveNewName() {
    const user = auth.currentUser;
    const inputEl = document.getElementById("newNameInput");
    const newName = inputEl ? inputEl.value.trim() : "";
    
    if (!newName) {
        safeAlert("名前を入力してください"); 
        return;
    }
    if (newName.length > 8) {
        safeAlert("名前は8文字以内で入力してください"); 
        return;
    }

    user.updateProfile({ displayName: newName }).then(() => {
        return db.collection("users").doc(user.uid).set({ name: newName }, { merge: true });
    }).then(() => {
        const nameDisplay = document.getElementById("userNameDisplay");
        if(nameDisplay) nameDisplay.textContent = newName;
        closeNameEditModal();
        safeAlert("「" + newName + "」さん、\nよろしくお願いいたします！");
    });
}

// setupSocialUser 関数の中身を以下のように更新
async function setupSocialUser(user) {
    const userRef = db.collection("users").doc(user.uid);
    const doc = await userRef.get();

    if (!doc.exists) {
        const tempName = user.displayName || "新規ユーザー";
        await userRef.set({
            name: tempName,
            createdAt: firebase.firestore.FieldValue.serverTimestamp(),
            gold: 100,
            // ▼ ミュージック用の初期設定を追加
            ownedMusicIcons: ['icon-default'],
            ownedMusicThemes: ['theme-default'],
            currentMusicIcon: 'icon-default',
            currentMusicTheme: 'theme-default'
        }, { merge: true });
        
        // ... (以下、アラート処理などはそのまま)
        
        safeAlert("登録ありがとうございます！\nまずはお名前を教えてください！", () => {
            closeAuthModal();
            setTimeout(() => {
                showNameEditModal();
            }, 300);
        });
    } else {
        safeAlert(`${doc.data().name || "ユーザー"} さんとしてログインしました！`, () => {
            closeAuthModal();
        });
    }
}

async function loginWithApple() {
    const isNative = window.Capacitor && window.Capacitor.isNativePlatform();
    try {
        if (isNative && capPlugins.AuthPlugin) {
            const result = await capPlugins.AuthPlugin.signInWithApple();
            const provider = new firebase.auth.OAuthProvider('apple.com');
            const credential = provider.credential({
                idToken: result.idToken,
                rawNonce: result.rawNonce
            });
            const resultAuth = await auth.signInWithCredential(credential);
            await setupSocialUser(resultAuth.user);
        } else {
            const provider = new firebase.auth.OAuthProvider('apple.com');
            const resultAuth = await auth.signInWithPopup(provider);
            await setupSocialUser(resultAuth.user);
        }
    } catch (error) {
        if (error.message && error.message.includes("cancel")) return;
        safeAlert("Appleログインに失敗しました。");
    }
}

async function loginWithGoogle() {
    const isNative = window.Capacitor && window.Capacitor.isNativePlatform();
    try {
        if (isNative && capPlugins.GoogleAuthPlugin) {
            const result = await capPlugins.GoogleAuthPlugin.signIn();
            const credential = firebase.auth.GoogleAuthProvider.credential(result.idToken, result.accessToken);
            const resultAuth = await auth.signInWithCredential(credential);
            await setupSocialUser(resultAuth.user);
        } else {
            const provider = new firebase.auth.GoogleAuthProvider();
            const resultAuth = await auth.signInWithPopup(provider);
            await setupSocialUser(resultAuth.user);
        }
    } catch (error) {
        if (error.message && error.message.includes("cancel")) return;
        safeAlert("Googleログインに失敗しました。");
    }
}

function deleteUserAccount() {
    safeConfirm("本当に退会（アカウント削除）しますか？\n※すべてのデータ・所持アイテムが消去され、復元できなくなります。", async () => {
        const confirmText = prompt("退会処理を続行する場合は「わかりました」と入力してOKを押してください。");
        if (confirmText !== "わかりました") {
            safeAlert("入力が一致しませんでした。\n退会処理をキャンセルしました。");
            return;
        }
        const user = auth.currentUser;
        if (!user) return;

        const isNative = window.Capacitor && window.Capacitor.isNativePlatform();
        const usesApple = (user.providerData || []).some(p => p.providerId === 'apple.com');
        let appleRevokeFailed = false;

        if (usesApple && isNative && capPlugins.AuthPlugin) {
            // Apple でサインインしている人（アプリ）：もう一度 Apple で確かめてもらい（これで「最近のログイン」にもなる）、
            // その時の確認コードで Apple の連携を解除（revoke。Apple の審査の決まり）してから消す
            let appleResult;
            try {
                appleResult = await capPlugins.AuthPlugin.signInWithApple();
                const provider = new firebase.auth.OAuthProvider('apple.com');
                const credential = provider.credential({ idToken: appleResult.idToken, rawNonce: appleResult.rawNonce });
                await user.reauthenticateWithCredential(credential);
            } catch (e) {
                safeAlert("Apple での確認ができなかったため、退会を中止しました。\n（データは消えていません）");
                return;
            }
            try {
                const revoke = firebase.app().functions("asia-northeast1").httpsCallable('revokeAppleToken');
                // iPhone はアプリのバンドル ID、Android は Web のログインの Services ID（AuthPlugin.java が返す）
                await revoke({ authorizationCode: appleResult.authorizationCode, clientId: appleResult.clientId || 'com.shioyasoft.music' });
            } catch (e) {
                // 連携の解除に失敗しても、退会（アカウントとデータの削除）は続ける。最後の案内で手動の外し方を伝える
                console.error("Apple の連携解除に失敗しました:", e);
                appleRevokeFailed = true;
            }
        } else {
            // Firebase は「最近（約5分以内に）ログインした人」しかアカウントを消せない。
            // 先に確かめて、古ければ何も消さずにログインし直してもらう（データだけ消えてアカウントが残るのを防ぐ）
            const lastSignIn = Date.parse(user.metadata && user.metadata.lastSignInTime);
            if (!lastSignIn || Date.now() - lastSignIn > 4 * 60 * 1000) {
                safeConfirm("安全のため、退会の前にもう一度ログインしてください。\n今ログアウトしますか？\n（ログインし直したら、すぐに退会の手続きをしてください）", () => {
                    auth.signOut();
                    if (typeof closeModal === 'function') closeModal('accountSettingsModal');
                });
                return;
            }
        }

        const userRef = db.collection("users").doc(user.uid);
        let backup = null;
        try {
            const snap = await userRef.get();
            backup = snap.exists ? snap.data() : null;
            await userRef.delete();
        } catch (error) {
            safeAlert("アカウントの削除に失敗しました。\n通信の良い所でもう一度お試しください。");
            return;
        }

        try {
            await user.delete();
            if (typeof closeModal === 'function') closeModal('accountSettingsModal');
            const isAndroid = window.Capacitor && window.Capacitor.getPlatform && window.Capacitor.getPlatform() === 'android';
            const appleNote = !appleRevokeFailed ? "" : (isAndroid
                ? "\n\n※ Apple との連携は自動で外せませんでした。account.apple.com の「サインインとセキュリティ」→「Apple でサインイン」から「Shioya Music」を外せます。"
                : "\n\n※ Apple との連携は自動で外せませんでした。iPhone の「設定」→ 自分の名前 →「Apple でサインイン」から「Shioya Music」を外せます。");
            safeAlert("アカウントを削除しました。\nご利用ありがとうございました。" + appleNote, () => {
                closeAuthModal();
            });
        } catch (error) {
            // アカウントを消せなかったので、消したデータを元に戻す
            if (backup) {
                try {
                    await userRef.set(backup);
                } catch (e) {
                    console.error("データの復元に失敗しました:", e);
                }
            }
            if (error.code === 'auth/requires-recent-login') {
                safeAlert("セキュリティ保護のため、一度ログアウトし、再度ログインし直してから実行してください。\n（データは消えていません）");
            } else {
                safeAlert("アカウントの削除に失敗しました。\n（データは消えていません）");
            }
        }
    });
}

// App Store で買ったプレミアムテーマのうち、今有効なものの ID を返す
// （ログインしていない時に買った分も、ログイン後は RevenueCat が引き継ぐ）
const PREMIUM_THEME_IDS = ['theme-premium-komiya', 'theme-premium-shioya', 'theme-premium-happa', 'theme-premium-machida'];

async function getActivePremiumThemeIds() {
    const isNative = window.Capacitor && window.Capacitor.isNativePlatform();
    if (!isNative) return [];

    try {
        if (!(await revenueCatReady)) return [];
        await revenueCatIdentityReady;
        const Purchases = window.Capacitor.Plugins.Purchases;
        const { customerInfo } = await Purchases.getCustomerInfo();
        return PREMIUM_THEME_IDS.filter(itemId => {
            const entitlementId = itemId.replace('theme-premium-', 'entitlement_');
            return typeof customerInfo.entitlements.active[entitlementId] !== "undefined";
        });
    } catch (e) {
        console.error("Entitlement sync error:", e);
        return [];
    }
}
