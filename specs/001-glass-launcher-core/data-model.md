# Data Model: ガラスのホーム画面（001-glass-launcher-core）

保存するもの（端末の中だけ。憲章 IV）と、毎回端末から作るものを分ける。保存の方式は research R10。

## 保存するもの

### HomeLayout（ホームの配置）

| 項目 | 型 | 決まり |
|---|---|---|
| `columns` / `rows` | Int | 既定 4 / 6。範囲 4〜6 / 6〜8（FR-002）。減らしたときは FR-040 の規則で要素を移す |
| `pages` | List<Page> | 1 枚以上。空になったページは、最後の 1 枚でなければ離したときに消す |
| `dock` | List<DockSlot> | 長さは `dockSize`（既定 4、範囲 4〜6）。空きは `null`。減らしてあふれたアイコンはホームの空きへ（FR-040） |
| `version` | Int | 保存の形の版。上げたら読み込みで変換する |

### Page

| 項目 | 型 | 決まり |
|---|---|---|
| `id` | Long | ページの識別子 |
| `items` | List<HomeItem> | 互いに重ならない。格子の外にはみ出さない |

### HomeItem（どちらか一方）

- **AppItem**: `component`（パッケージ名＋クラス名）、`user`（ユーザーの番号）、`cell`（列・行）。大きさは 1×1 固定。
- **WidgetItem**: `appWidgetId`、`provider`（コンポーネント名）、`cell`（列・行）、`span`（幅・高さ）、`glassPlate`（Boolean、既定 true。FR-022）。`span` は提供元の最小と最大の範囲に収める。

- **ShortcutItem**: `packageName`、`shortcutId`、`user`、`cell`。名前と絵は毎回 `LauncherApps` から取る（FR-048〜051）。ドックにも置ける

- **FolderItem**: `id`、`name`（空でよい）、`contents`（AppItem・ShortcutItem の並び。2 つ以上）、`cell`、`large`（Boolean、既定 false。true は 2×2。ドックでは false だけ。FR-059）。中が 1 つになったらその要素に置き換え、0 なら消す（FR-056〜060）。ドックにも置ける

### DockSlot

- AppItem・ShortcutItem・FolderItem のどれか（位置はドックの番号）。名前の表示は設定に従う（FR-038）。

### HiddenApps（非表示の一覧）

- `Set<component + user>`。アンインストールの通知で消す（FR-027）。更新では消さない。

### LauncherSettings（見た目の設定）

| 項目 | 値 | 既定 |
|---|---|---|
| `glassStyle` | `Glass` / `Blur`（共通。検索のピル・メニュー・シート・ウィジェットの台） | `Glass` |
| `glassStrength` / `blurKindStrength` | ガラス・ぼかしそれぞれの強さ 0〜10（0 は代わりの面。FR-014） | 8 / 5 |
| `glassKindOpacity` / `blurKindOpacity` | ガラス・ぼかしそれぞれの不透明度 0〜100%（メニューの値。FR-014） | 10 / 30 |
| `darkMode` | `Auto` / `Light` / `Dark`（FR-068a） | `Auto` |
| `fontFamily` | Google Fonts の名前、null は端末のフォント（FR-068b） | null |
| `iconStyle` | `Normal` / `Minimal` / `Glass`、null は古い保存（`themedIcons` から決める。FR-009） | null |
| `swipeApps` | 「パッケージ名/クラス名」→ 開く AppKey（FR-006b） | 空 |
| `iconShape` | `Circle` / `Square` | `Circle` |
| `themedIcons` | Boolean（古い保存を読むために残す。`iconStyle` が無いときだけ使う） | false |
| `badgeStyle` | `Count` / `Dot` / `None` | `Count` |
| `home` | ItemAppearance（下）＋ `columns` 4〜6・`rows` 6〜8 | アイコン 100%・名前 100%・名前あり・4 × 6 |
| `dock` | ItemAppearance ＋ `size` 4〜6 | アイコン 100%・名前 100%・名前なし・4 |
| `dockSurface` | SurfaceStyle（下。`kind` に `None` を許す） | ガラス・強さ 6・角丸 28dp・不透明度 20% |
| `wallpaperDim` / `wallpaperBlur` / `dimOnlyInDark` | 0〜60% / 0〜10 / Boolean（FR-061〜063。暗さの 2 つは使っていない。ぼかしは OS のウィンドウぼかしが使えるときだけ効く） | 0 / 0 / false |
| `gestureNotifications` / `gestureDoubleTapLock` | Boolean（FR-064〜067。ユーザー補助サービスの許可が要る） | false / false |
| `layoutLocked` | Boolean（FR-052） | false |
| `haptics` | 種類ごとの Boolean（つかむ・置く・境・目盛り・スイッチ。FR-046） | すべて true |
| `drawerSurface` | SurfaceStyle（`None` は許さない） | ぼかし・強さ 8・角丸 28dp・不透明度 60% |

値の既定は仮。`AGENTS.md` と実機で決め、コード（`core/designsystem`）を正とする。

### ItemAppearance（アイコンと名前の大きさ。ホームとドックで別）

| 項目 | 値 |
|---|---|
| `iconScale` | 70〜130%（5% 刻み）。基準は `AGENTS.md` のアイコンの大きさ。セルに入る大きさを上限にする |
| `labelScale` | 80〜130%（5% 刻み）。端末の文字の大きさに掛け合わせる |
| `showLabel` | Boolean |

### SurfaceStyle（ドックとアプリ一覧の背景。FR-039）

| 項目 | 値 |
|---|---|
| `kind` | 使わない（種類と強さは見た目の共通の設定に従う。FR-039。2026-12-18 改訂。以前は `None`（ドックだけ）/ `Blur` / `Glass` を面ごとに選べた） |
| `strength` | 0〜10（`None` のときは使わない） |
| `cornerRadius` | 0〜48dp（2dp 刻み）。アプリ一覧は上の 2 つの角だけ |
| `opacity` | 0〜100%（5% 刻み）。アプリ一覧は名前が AA を割る値を選ばせないか、名前に影を付ける（FR-039） |

代わりの面（FR-016）のときは `kind` によらず半透明の面にし、角丸だけを使う。`None` は代わりの面のときも面を出さない。

### Backup（書き出すファイル。FR-054・055）

- `format`（固定の識別子）、`version`、`exportedAt`、`layout`（HomeLayout。ウィジェットは提供元・位置・大きさだけで `appWidgetId` は含めない）、`hidden`、`settings`。
- アプリはパッケージ名とクラス名で当て直す。無ければ飛ばす。読めない・`format` が違うファイルは何も変えずに断る（改名前の `jp.miyavi.genericlauncher.backup` も受け付ける）。ウィジェットは提供元があれば未接続（`appWidgetId` が -1）で置き、ホームで結び直す（FR-055）。

## 毎回作るもの（保存しない）

### AppEntry（アプリ）

- `component`・`user`・`label`（表示名）・`searchKey`（R6 の規則で揃えた名前）・`sortKey`（50 音順のキー）・`isHidden`。
- 作るもとは `LauncherApps`。変化は `LauncherApps.Callback` で差分を当てる（FR-007）。

### IconBitmap

- `AppEntry` ＋ `iconShape` ＋ アイコンの見た目（`iconStyle`）＋ 印の色 ＋ 大きさ ＋ アプリの版から作る絵。メモリとキャッシュのフォルダに置く（R5）。キャッシュは消えても作り直せる。

### BadgeCounts

- `Map<パッケージ名, Int>`。通知の接続のたびに作り直す（FR-031）。通知の中身は持たない（FR-034）。
- 表示: 0 は出さない、1〜99 は数字、100 以上は「99+」。`badgeStyle` が `Dot` なら点、`None` なら出さない。

### WallpaperState（透過効果に使う壁紙）

- `Ready(bitmap, id)`: ランチャーで選んだ壁紙の絵（`filesDir/wallpaper/home.jpg`）が、システムの今の壁紙（ID が一致）。
- `Unavailable(reason)`: `NotChosen`（選んでいない）/ `ChangedOutside`（ランチャーの外で変わった）/ `LiveWallpaper` / `ReadFailed`。
- 決め方は `WallpaperRules.decide`（単体テスト）。ライブ壁紙が先、次に選んだか、次に ID。

### WallpaperLook（壁紙の色）

- `WallpaperManager.getWallpaperColors(FLAG_SYSTEM)` の主・副・第 3 の色（許可は要らない）。`Ready` でないときの、設定の見本の背景に使う。

### GlassMode（面の描き方）

- `Real(style, strength)`: 省電力モードがオフ、強さが 1 以上
- 壁紙の層は `WallpaperState` が `Ready` のときだけ。無いときの壁紙のぼかし（OS のウィンドウぼかし）は、`WindowManager.isCrossWindowBlurEnabled` が true のときだけ掛ける
- `Fallback`: 上のどれかが外れたとき（FR-016）

### 検証の決まり（単体テストの対象）

- 格子: 置く・動かす・大きさを変えるとき、重なりと格子の外を拒む。拒んだら元の位置に戻す
- 格子の数の変更: あふれた要素を同じページの空き → 新しいページの順で移し、消さない（FR-040）
- 大きさ: アイコン＋名前がセルに入らないときはアイコンを縮める
- ドック: いっぱいなら置けない
- 非表示: 非表示のアプリは一覧・ホーム・ドックに出ない。検索では前方一致の組だけに出る
- 検索: R6 の順位と文字の揃え方
- 件数: R8 の数え方と「99+」。フォルダは中のアプリの合計
- フォルダ: 重ねて作る・入れる・取り出す。1 つになったら戻す、0 なら消す。ロック中は作れない
- ロック: ロック中は移動・追加・削除・大きさの変更を拒む（他のアプリからの「ホーム画面に追加」は除く）
- バックアップ: 書き出して読み込むと同じ配置と設定に戻る。無いアプリは飛ばして数える。壊れたファイルは拒む
