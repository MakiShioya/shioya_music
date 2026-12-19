#!/bin/zsh
# Google Play に上げるファイル（AAB）を作る。
# 鍵：~/.android/shioya-music-upload.jks、パスワード：キーチェーンの「shioya-music-upload-key」（アカウント upload）
# 出来上がり：android/app/build/outputs/bundle/release/app-release.aab
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=$HOME/Library/Android/sdk
export SHIOYA_UPLOAD_KEYSTORE=$HOME/.android/shioya-music-upload.jks
export SHIOYA_UPLOAD_PASSWORD="$(security find-generic-password -s shioya-music-upload-key -a upload -w)"
npx cap copy android
cd android
./gradlew bundleRelease --console=plain
ls -la app/build/outputs/bundle/release/app-release.aab
