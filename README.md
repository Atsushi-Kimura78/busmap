# busmap

## 概要

busmap は、東京都交通局(都営バス)と東急バスの運行中バスを地図上に表示する Android アプリです。
公共交通オープンデータセンター(ODPT)のオープンデータを利用し、バスの現在位置と、指定した停留所へ接近中のバスを確認できます。
UI はフラットな Material 3 デザインです。

## 機能

- 地図タブ: 運行中のバスを地図上に表示(30秒ごとに自動更新)。バスをタップすると路線情報と現在の停留所を表示
- 現在地ボタン: 位置情報の権限を許可すると現在地へ移動(拒否した場合は東京周辺のまま)
- バス停タブ: 停留所名・よみがなで検索、お気に入り登録、選択した停留所へ接近中のバス(「あと○停・約○分」)を表示
- 事業者切り替え: 都営バス / 東急バス
- 設定: 東急バス用 ODPT コンシューマキーの入力・削除、データ出典の表示

## 技術スタック

- Kotlin 2.0.21 / Jetpack Compose (BOM 2024.12.01) / Material 3
- MapLibre Native Android 13.8.0(地図表示)
- Google Play Services Location(現在地取得)
- HttpURLConnection + Kotlin Coroutines(ネットワーク)、org.json(JSON 解析)
- Android Gradle Plugin 8.7.3 / Gradle 8.9 / JDK 17
- minSdk 26 / targetSdk・compileSdk 35

## ビルド手順

1. リポジトリをクローンします。

   ```
   git clone <このリポジトリのURL>
   cd busmap
   ```

2. Gradle Wrapper を生成します(wrapper の jar はリポジトリに含まれていません)。

   ```
   gradle wrapper --gradle-version 8.9
   ```

3. Android Studio でプロジェクトを開き、Gradle Sync を実行します(JDK 17 を使用)。
4. エミュレータまたは実機を選択して Run します。

ユニットテストは次のコマンドで実行できます。

```
./gradlew testDebugUnitTest
```

## データ出典

- バス位置・停留所・路線データ: [公共交通オープンデータセンター (ODPT)](https://www.odpt.org/)
  - 東京都交通局(都営バス)
  - 東急バス
- 地図データ: © OpenStreetMap contributors
- 地図タイル配信・スタイル: [OpenFreeMap](https://openfreemap.org/)

## 東急バス用 ODPT トークンの設定方法

東急バスのデータ取得には ODPT のコンシューマキー(アクセストークン)が必要です。都営バスはキーなしで利用できます。

1. ODPT の開発者サイトでアカウント登録を行い、コンシューマキーを取得します。
2. アプリ右上の設定(歯車)アイコンを開き、「コンシューマキー」欄にキーを入力して「保存」を押します。
3. 事業者を「東急バス」に切り替えると、データが取得されます。

キーはこの端末内(SharedPreferences)にのみ保存され、ODPT の API へのリクエスト以外には送信されません。「クリア」で削除できます。

## 位置情報について

ODPT が提供するバス位置は GPS 座標ではなく停留所単位の情報(直前に通過した停留所と次の停留所)です。
そのため、地図上のバスは停留所の位置に表示され、接近までの時間も停留所数からの概算(1停あたり約2分)です。実際の運行状況とは異なる場合があります。

## 実装について

このアプリは Claude Sonnet 5.5 が Anthropic API 経由で実装しました。

## ライセンス

MIT License

Copyright (c) 2026 busmap contributors

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
