# 刻帖（kokucho）

ワンタップで時刻と作業時間を記録する Android アプリ（WebView 版）。

## ビルド
main に push すると GitHub Actions が APK を作り、Releases に `kokucho.apk` を置きます。

## 構成
- `app/src/main/assets/index.html` … アプリ本体（HTML/JS 1ファイル）
- `MainActivity.java` … WebView ラッパー。コピー・ファイル保存（SAF）・バックアップ読込・戻るボタンを橋渡し
- `app/kokucho.keystore` … 固定署名鍵。更新インストールでデータが消えないよう毎回同じ鍵で署名
