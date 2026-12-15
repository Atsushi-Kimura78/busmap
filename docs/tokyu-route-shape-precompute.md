# 東急バス路線形状の事前生成設計

## 目的

東急バスは ODPT に道路形状（`ug:region`）がないため、現在はバス停を順番に直線で結んでいる。
この設計では、バス停列を OpenStreetMap の道路ネットワークへ事前にマップマッチングし、
道路沿いの推測経路をアプリへ同梱する。

実行時にルーティング API へ問い合わせないため、サーバー費用、API キー、通信失敗、
公開デモサーバーの利用制限を避けられる。

## 結論

- 生成エンジン: ローカル Docker 上の Valhalla
- 道路データ: OpenStreetMap（関東抽出）
- 生成単位: 路線パターン全体ではなく、隣り合うバス停間の有向区間
- 同梱形式: 区間ごとの polyline6 を並べたテキストアセット
- アプリ側: 選択パターンのバス停列から区間を引き、つないで `RouteShape` を作る
- 生成できない、または品質が低い区間: 現在の直線へフォールバック
- 更新: 月1回程度、またはリリース前に再生成して差分を確認

区間単位にすることで、748 パターンで重複するバス停間を共有できる。
また、選択バス停の前後で線の濃淡を分ける現在の表示にも、そのまま使える。

## 全体構成

```text
ODPT 東急
  BusstopPole / BusroutePattern
          |
          v
生成スクリプト (Python)
  - パターンから有向区間を抽出・重複排除
  - Valhalla trace_route (costing=bus, shape_match=map_snap)
  - 区間ごとに品質判定
  - 手動オーバーライド適用
  - polyline6 化・簡略化
          |
          +--> app/src/main/assets/route-shapes/tokyu-segments-v1.txt
          +--> app/src/main/assets/route-shapes/tokyu-segments-v1.meta.json
          +--> tools/route-shapes/reports/latest.md
          |
          v
Android アプリ
  BundledRouteShapeStore
    - アセットを遅延読み込み
    - 選択パターンの区間だけ復号
    - RouteShape(points, stopPointIndices) を返す
```

## 生成パイプライン

### 1. 入力スナップショット

生成スクリプトは ODPT から東急の以下を取得する。

- `odpt:BusstopPole`
- `odpt:BusroutePattern`

トークンは環境変数 `ODPT_CONSUMER_KEY` から読む。
実トークンと生レスポンスはコミットしない。生データは
`tools/route-shapes/.cache/` に置き、`.gitignore` 対象にする。

メタデータには以下を記録する。

- 生成日時
- ODPT のバス停数、パターン数
- 入力スナップショットの SHA-256
- OSM 抽出ファイル名と取得日
- Valhalla のバージョン
- 生成パラメータ
- 区間総数、成功数、直線フォールバック数

### 2. 区間抽出

各パターンの `poleIdsInOrder` から、隣り合う組を有向区間として抽出する。

```text
(fromPoleId, toPoleId)
```

同じ区間が複数パターンに出ても生成は1回だけにする。
逆向きは一方通行や車線位置が違うため、別区間として扱う。

以下の区間はルーティングせず直線にする。

- 始点と終点が同じバス停
- 直線距離が 10m 未満
- 座標が欠けている

### 3. マップマッチング

単独の2点だけでは、交差点での曲がり方や反対車線への吸着を判断しにくい。
そのため、まずパターン全体のバス停列を Valhalla `trace_route` へ渡す。

- `costing`: `bus`
- `shape_match`: `map_snap`
- 各バス停: `type: "break"` として leg を分ける
- `trace_options.search_radius`: 初期値 50m
- `trace_options.gps_accuracy`: 初期値 15m
- 方向案内は不要なので最小化する

leg ごとに道路形状を取り出し、区間形状として保存する。
同じ区間が複数パターンから得られた場合は、品質スコアが高いものを採用する。

パターン全体で失敗した区間は、区間単体の `route` で再試行する。
その際は、前後のバス停から求めた進行方向を heading ヒントとして渡し、
反対車線や逆向き道路への吸着を減らす。

### 4. 品質判定

区間ごとに以下を計算する。

- バス停座標から吸着先道路までの距離
- 推測経路長
- バス停間の直線距離
- 迂回率 = 推測経路長 / 直線距離
- 形状点数
- 道路クラス（取得できる場合）

初期の判定案は以下とする。実データで分布を見て調整する。

| 条件 | 扱い |
|---|---|
| 吸着距離 60m 超 | 直線フォールバック |
| 迂回率 2.5 超 | 直線フォールバック候補としてレポート |
| 経路長が直線距離の 0.8 倍未満 | 異常としてレポート |
| 形状が取得できない | 直線フォールバック |
| 駐車場・敷地内道路が大半 | 手動確認対象 |

循環路線やターミナルでは正しくても迂回率が高くなるため、
閾値だけで全て捨てず、レポートで上位の異常区間を目視確認できるようにする。

### 5. 手動オーバーライド

自動推測が合わない区間用に、公開リポジトリへ以下を置く。

```text
tools/route-shapes/overrides.json
```

指定できる内容:

- `straight`: 常に直線にする
- `via`: 経由座標を追加して再ルーティングする
- `polyline6`: 手作業で作った形状を直接使う
- `note`: 理由

これにより、再生成しても修正が消えない。

### 6. 簡略化と同梱形式

道路形状は Douglas-Peucker 法で 3〜5m 程度まで簡略化し、
polyline6 で符号化する。

アセットは JSON より小さい行指向形式にする。

```text
# busmap route segments v1
fromPoleId<TAB>toPoleId<TAB>quality<TAB>polyline6
```

`quality` は `matched` または `override` とする。
直線フォールバック区間はアセットへ入れず、アプリ側でバス停同士を結ぶ。

想定サイズは、固有区間数と形状点数による。
まず実測し、圧縮後 3MB を超える場合は以下を検討する。

- 簡略化許容誤差を大きくする
- 座標を delta + varint のバイナリ形式にする
- パターン単位ではなく区間単位のまま、不要な中間点を削る

## Android 側の変更

### RouteShape の拡張

選択バス停で正確に分割できるよう、形状点列の中で各バス停に対応する位置を持つ。

```kotlin
enum class RouteShapeSource {
    ODPT,
    PRECOMPUTED,
    STRAIGHT
}

data class RouteShape(
    val patternId: String,
    val operator: Operator,
    val title: String,
    val originName: String?,
    val destinationName: String?,
    val points: List<LatLon>,
    val stopPointIndices: List<Int> = emptyList(),
    val source: RouteShapeSource = RouteShapeSource.ODPT
)
```

`stopPointIndices[i]` は、パターンの i 番目のバス停に対応する `points` の添字とする。
これにより、道路形状でも最寄り点推測ではなく、バス停位置で前後を分割できる。

### BundledRouteShapeStore

新規クラスを追加する。

```kotlin
class BundledRouteShapeStore(context: Context) {
    suspend fun tokyuShape(pattern: RoutePattern, polesById: Map<String, BusStopPole>): RouteShape?
}
```

責務:

- アセットを初回だけ読み、区間マップを作る
- 選択パターンの区間だけ polyline6 を復号する
- 区間形状をつなぐ際、重複する接続点を除く
- 区間が欠けている場合は、その区間だけ直線でつなぐ
- `stopPointIndices` を組み立てる
- 復号結果をパターンIDでキャッシュする

アセット読み込みは IO ディスパッチャで行い、地図表示を止めない。

### 取得順序

東急:

1. 同梱した事前生成形状
2. バス停直線

都営:

1. ODPT の道路形状
2. バス停直線

東急では、形状取得のために ODPT のパターン詳細を毎回取りに行く必要がなくなる。
ただし、バス停とパターンの一覧取得には引き続き ODPT を使う。

## 鮮度と不整合への対応

同梱形状は生成時点のスナップショットである。
ODPT 側でバス停やパターンが変わった場合:

- 新しい区間がアセットにない: その区間だけ直線
- バス停座標が大きく変わった: 区間形状とバス停位置がずれる可能性がある
- パターンが削除された: 使われない区間が残るだけ

生成レポートには、前回との差分として以下を出す。

- 追加・削除されたパターン
- 追加・削除された区間
- 直線フォールバックへ変わった区間
- 形状が大きく変わった区間

月1回程度、または東急のダイヤ改正・リリース前に再生成する。

## ライセンスと出典

道路形状は OpenStreetMap 由来のため、アプリ内とストア掲載文に
OpenStreetMap contributors の出典を明記する。

生成アセットと生成スクリプトは公開リポジトリに置き、
派生データの生成方法を追跡できるようにする。
ODbL の扱いは公開前に最終確認する。

## 検証

### 自動チェック

- 全パターンで区間が欠けても例外にならない
- `stopPointIndices` が単調増加し、バス停数と一致する
- 形状の始点・終点が始発・終着バス停から大きく離れていない
- polyline6 の符号化・復号が往復一致する
- アセットサイズをレポートする

### 目視チェック

生成結果を HTML 地図で確認できるレポートを作る。
優先して見る路線:

- ハチ公バス夕やけこやけルート（8の字循環）
- 渋82系統（OSM 路線リレーションと比較可能）
- 駅前ターミナルを発着する路線
- 一方通行が多い市街地路線
- バス専用路や敷地内を通る路線

## 段階的な進め方

1. Valhalla をローカルで起動し、代表20パターンで生成を試す
2. HTML レポートで形状と品質判定を確認する
3. 全パターンを生成し、固有区間数とアセットサイズを実測する
4. 異常区間へオーバーライドを入れる
5. Android 側へ `BundledRouteShapeStore` を組み込む
6. ハチ公バスと通常路線で実機確認する
7. 月次再生成手順を README に残す

## 未決事項

- Valhalla の bus コストで、バス専用路や停留所付近の吸着が十分か
- `search_radius` と `gps_accuracy` の最適値
- 迂回率の閾値
- アセットの最終サイズ
- OSM 路線リレーションを優先利用するか
  - 一部路線には存在するが、ODPT パターンとの対応付けと網羅率の確認が必要
  - 初期版では使わず、検証時の比較材料にする
