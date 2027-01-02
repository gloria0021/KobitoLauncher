# Implementation Plan: ガラスのホーム画面

**Branch**: `001-glass-launcher-core` | **Date**: 2026-12-17 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/001-glass-launcher-core/spec.md`

## Summary

Pixel Launcher の代わりに使うホームアプリを、Kotlin ＋ Jetpack Compose ＋ Material 3 Expressive で新しく作る（Launcher3 は使わない）。中身は次のとおり。

- ホーム（ページ・格子・ドック・検索のピル）、アプリ一覧のシート、ウィジェット、非表示、通知の件数
- アプリのショートカット（ホーム画面への追加・長押しのアプリ別の項目）、配置のロック、バックアップと復元
- ガラスのフォルダ、ホームの壁紙の調整（暗さ・ぼかし）、ジェスチャー（下へのスワイプで通知・ダブルタップで画面ロック）
- M3 Expressive のばねで指に付いて動く、120Hz で落ちない動きと、場面を決めた触感（憲章 1.1.0 の I）
- ガラスとぼかしは Haze で作る。ランチャーで選んだ壁紙は自分のウィンドウに描いて透かす元にし（案 A）、ほかの壁紙は OS のウィンドウぼかしでぼかす。省電力モードのときは、テーマ色の半透明の面に切り替える（2026-12-18 改訂。以前は全ファイルへのアクセスで壁紙を読んでいた）

技術の判断は [research.md](research.md)（R1〜R22）。

## Technical Context

**Language/Version**: Kotlin 2.4.21（JVM 21）

**Primary Dependencies**: SumahoClaw と同じ版の組み合わせ（R12）

- UI: Compose BOM 2026.09.00、material3 1.5.0-alpha22（Expressive）
- 素材表現: Haze 2.1.0（haze / haze-blur / haze-glass / haze-glass-material3）
- 保存と状態: DataStore 1.3.0、kotlinx.serialization 1.13.0、lifecycle 2.11.0
- 折り目の向きと半開き: Jetpack WindowManager 1.5.1（specs/005-foldable）
- 計測: Macrobenchmark

**Storage**: Preferences DataStore（ホームの配置・非表示・見た目の設定を、それぞれ JSON の 1 つの値で持つ）。アイコンの絵はキャッシュのフォルダ（R5・R10）

**Testing**: JUnit 4 ＋ Robolectric 4.18（決まりの単体テストと、画面を組み立てて指で触る試験。`ScreenDriver`）、Macrobenchmark（SC-001・002）

**Target Platform**: Android 13（API 33）以上。compileSdk / targetSdk 37。確かめる端末はマスターの Pixel 11

**Project Type**: mobile-app（Android のホームアプリ。`app` ＋ `benchmark`）

**Performance Goals**: ホームへ戻ってから操作できるまで中央値 150ms 以内（SC-001）。ガラスの強さ 10 で遅れたフレーム 1% 未満（SC-002）

**Constraints**:

- 公開 API だけを使い、リフレクションは使わない（憲章 III）
- `INTERNET` はフィードのためだけに使う（憲章 IV 3.0.0。specs/002-original-feed。2026-12-23 改訂。以前は使わなかった）
- 壁紙は画面の大きさで 1 枚だけ持つ（憲章 V）
- スマホの大きさでは縦向き固定。広い画面では端末の向きに従う（specs/005-foldable。2026-12-25 改訂。以前は縦向き固定だけ）

**Scale/Scope**:

- アプリ数百、ホームのページ数枚
- 画面はホーム（シートを含む）と設定の 2 つの Activity

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 原則 | 判定 | 根拠 |
|---|---|---|
| I. 即応・バターのような動き・触感（NON-NEGOTIABLE） | ✅ | 速さを引き継ぐばね・120Hz の守り方・Baseline Profile（R14）、触感の部品（R15）。アイコンはキャッシュから先に出す（R5）。壁紙の読み込みは裏で行い、終わるまでは代わりの面で表示を止めない（R1）。ドラッグとページ送りの値は `graphicsLayer` のラムダで読む（R11）。SC-001・002 は Macrobenchmark で測る（R13） |
| II. M3 Expressive ＋ AI Era | ✅ | 細則は本プロジェクトの `AGENTS.md`（この plan で作成）。UI のアイコンは Hugeicons Stroke Rounded。アプリのアイコンはアプリのまま（spec の Clarifications） |
| III. 本物の透け方 | ✅ | システムの壁紙の絵は読まず、ランチャーで選んだ壁紙だけを描いて透かす。それ以外は OS のウィンドウぼかし（R1〜R3、憲章 2.1.0）。代わりの面への切り替え条件を決めた（R3・data-model の GlassMode）。リフレクションは使わない |
| IV. 端末の中で完結 | ✅（許可は下の表で説明） | 保存は端末の中だけ。通知は件数だけを持つ（R8）。通信は許可されたフィードだけ（002）。Google での検索は既定のブラウザに言葉を渡すだけ（R6） |
| V. 電池とメモリ | ✅ | ポーリング無し。変化は `LauncherApps.Callback`・壁紙の色の通知・通知の接続で受ける。壁紙はランチャーで選んだ 1 枚だけを画面の大きさで持つ。ぼかしは見えている面だけ |
| VI. 簡潔さ | ✅ | Room・Navigation 3・ネットワークは入れない。範囲外は spec の Assumptions に列挙済み |

### 利用者に許可を求めるもの（憲章 IV）

| 許可 | 使う機能 | 無いとき |
|---|---|---|
| 通知へのアクセス（通知リスナー） | 件数（FR-029）。件数だけを数え、中身は持たない | 件数を出さない。ほかの機能はすべて使える（FR-033） |
| ユーザー補助サービス | ジェスチャー（FR-064）。2 つの操作をシステムに頼むだけで、画面の中身を読まない設定にする（R20） | ジェスチャーが効かない。ほかの機能はすべて使える（FR-067） |
| カレンダーの読み取り（`READ_CALENDAR`） | ホームの隣のカレンダー（specs/003-calendar-pane）。読むだけで、書かない・保存しない・外へ送らない | カレンダーを出さない。設定の項目は触れない。ほかの機能はすべて使える |
| ウィジェットを置く許可（`ACTION_APPWIDGET_BIND`） | ウィジェット（FR-020）。システムの標準の確認 | そのウィジェットを置かない |

フォント: 取得は Google Play 開発者サービスのフォントの提供元（ランチャーは通信しない。憲章 IV 2.2.0 の例外）。

確認なしで与えられる権限: `SET_WALLPAPER`（ランチャーで選んだ壁紙をシステムの壁紙にする。R1）。`SET_WALLPAPER_HINTS` は使わない。`REQUEST_DELETE_PACKAGES`（アンインストールの画面を開く。FR-006）、`EXPAND_STATUS_BAR` は使わない。

**再確認（Phase 1 の後）**: data-model・contracts に原則と衝突する所は無い。S1（壁紙の切り取りの一致）と S2（ウィジェットが透かす元に入るか）の結果によっては、spec の US2-3 と、アニメーションの間の見え方の記述を直す。

## Project Structure

### Documentation (this feature)

```text
specs/001-glass-launcher-core/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── ui.md
│   └── rules.md
├── checklists/requirements.md
└── tasks.md             # /speckit-tasks で作る
```

### Source Code (repository root)

```text
AGENTS.md                         # 見た目と書き方の細則（この plan で作成）
settings.gradle.kts
build.gradle.kts
gradle/libs.versions.toml
app/
├── build.gradle.kts
└── src/
    ├── main/
    │   ├── AndroidManifest.xml   # HOME の Activity、通知リスナー、<queries>
    │   ├── kotlin/jp/miyavi/android/kobitolauncher/
    │   │   ├── LauncherApplication.kt
    │   │   ├── LauncherActivity.kt          # HOME。ホームとアプリ一覧のシート
    │   │   ├── core/
    │   │   │   ├── designsystem/            # Theme.kt・Glass.kt・Spacing.kt・Shapes.kt・Badge.kt・Motion.kt・Haptics.kt
    │   │   │   ├── apps/                    # AppRepository（LauncherApps）・AppEntry
    │   │   │   ├── icons/                   # IconRenderer（形・テーマ）・IconCache
    │   │   │   ├── wallpaper/               # WallpaperSource・WallpaperState・壁紙の位置
    │   │   │   ├── search/                  # SearchMatcher（R6）
    │   │   │   ├── badges/                  # BadgeListenerService・BadgeCounter（R8）
    │   │   │   ├── widgets/                 # LauncherWidgetHost（R7）
    │   │   │   ├── gestures/                # LauncherGestureService（R20）
    │   │   │   ├── shortcuts/               # ShortcutRepository・PinRequestActivity（R16）
    │   │   │   ├── feed/・ai/               # フィードの通信・記事・翻訳（specs/002-original-feed）
    │   │   │   ├── calendar/                # 予定の読み取りと 1 日の並びの計算（specs/003-calendar-pane）
    │   │   │   └── store/                   # LauncherStore（配置・非表示・設定）・BackupCodec（R10・R17）
    │   │   └── feature/
    │   │       ├── home/                    # Workspace・GridLayout・Dock・SearchPill・DragController・GridPlacement。広い画面の 2 面は Faces・Tabletop（specs/005-foldable）
    │   │       ├── drawer/                  # AppDrawerSheet・検索結果
    │   │       ├── folders/                 # FolderSheet・フォルダ設定（R18）。小のフォルダの長押しは home/ の SlideRow・FolderSlide（specs/004-smart-folder）
    │   │       ├── feed/                    # フィード（002）と、隣から引き出す面の土台 SidePanel（002・003 で共通）
    │   │       ├── calendar/                # カレンダー（003）
    │   │       ├── widgets/                 # WidgetPicker・WidgetFrame（台とリサイズ）
    │   │       └── settings/                # SettingsActivity・設定の各画面・非表示の管理
    │   ├── res/drawable/ic_huge_*.xml       # Hugeicons Stroke Rounded（必要なものだけ）
    │   └── assets/licenses/hugeicons-MIT.txt
    └── test/kotlin/jp/miyavi/android/kobitolauncher/
        ├── GridPlacementTest.kt
        ├── SearchMatcherTest.kt
        ├── BadgeCounterTest.kt
        ├── WallpaperStateTest.kt
        ├── BackupCodecTest.kt
        ├── LayoutLockTest.kt
        ├── FolderRulesTest.kt
        └── ScreenDriver.kt                  # 画面を組み立てて触る・絵を撮る
benchmark/
└── src/main/kotlin/…/HomeBenchmark.kt       # ホームへ戻る時間・フレームの遅れ
```

**Structure Decision**: 1 つの `app` モジュールに `core/`（データと部品）と `feature/`（画面）を分けて置く。SumahoClaw と同じ分け方。計測は別モジュール `benchmark`。

## 実装の順番（tasks の土台）

1. **スパイク**: S1（壁紙の切り取りの一致）、S2（ウィジェットが Haze の透かす元に入るか）。結果で research と spec を直す
2. **土台**: Gradle、テーマ、`Glass.kt`、保存、`AppRepository`
3. **US1 ＋ US6**（MVP）: ホーム・ドック・検索のピル・アプリ一覧・ドラッグ・既定のホームを、最初から動きと触感の決まりで作る（後から足さない）
4. **US2**: 壁紙の描画とガラス、代わりの面、設定
5. **US5**: 件数
6. **US3**: ウィジェット
7. **US4**: 非表示
8. **US7**: ピン留めとアプリ別の項目
9. **US8**: ロックとバックアップ
10. **US9**: フォルダ
11. **US10**: 壁紙の調整
12. **US11**: ジェスチャー
13. **仕上げ**: 計測（SC-001・002）と Baseline Profile、quickstart の表

## Complexity Tracking

憲章からの逸脱は無い。許可を求める 4 つ（通知へのアクセス・ユーザー補助サービス・バブル用の通知の送信・カレンダーの読み取り）は、憲章 IV の「機能に欠かせないものだけ、plan に理由を書く」に従う（2026-12-18 改訂。以前は全ファイルへのアクセスも求めていたが、決済アプリが開かなかったので外した）。

### アプリのバブル（2026-12-18）
アプリ長押しの「バブル」は通知バブルの明示的な PendingIntent で同一ユーザーのアプリを直接開く。試作で直接・中継とも実機成功の報告があり、直接方式を採用。通知の保持に POST_NOTIFICATIONS が必要なため初回利用時のみ案内し、通知へのアクセスは不要。OS のバブル許可も確認する。通常通知になった場合は取り消す。対象によっては全画面で開く。通知用ショートカットは本ランチャーのメニューから除外する。

### 画面分割（2027-01-02）
分割に入る公開の方法は `FLAG_ACTIVITY_LAUNCH_ADJACENT`（と `NEW_TASK`）だけで、追加の許可は要らない。ユーザー補助の `GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN` は使わない（端末によって無い）。ホームは分割の片側になれないので、①選んだアプリを全画面で開く → ②前に出たら、ホームから `SplitPickerActivity` を「隣に開く」→ ③もう 1 つのアプリもホームから「隣に開く」と頼むと、`SplitPickerActivity` と同じ側に入る、の順にする。③を `SplitPickerActivity` から指定なしで開くと、裏で開いたままのアプリは元の全画面のタスクのまま前に出て分割が解けた（実機 Pixel 11 Pro・Android 17 の記録で `bringingFoundTaskToFront`。公開のソースでは同じ側に入るはずで、端末のどの分岐かは未特定。「隣に開く」は、既存のタスクの扱いより先に側が決まる。開いたままのアプリが分割の側へ移ることを、同じ実機の記録で確認）。②で並ばなければ、全画面で出た `SplitPickerActivity` から先のアプリをもう一度「隣に開く」（このときは上下が逆になり、③はホームから頼むと先のアプリを置き換えるので、`SplitPickerActivity` から新しいタスクで開く）。それでも並ばなければ、お知らせを出して閉じる。端末は「できるだけ」応じるだけで、必ず分割になるとは限らない。
