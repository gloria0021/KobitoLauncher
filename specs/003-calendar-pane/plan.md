# Implementation Plan: ホームの隣のカレンダー

**Spec**: [spec.md](spec.md) | **Date**: 2026-12-24

## 作り

| 所 | 中身 |
|---|---|
| `core/calendar/` | 1 日の並び・空き・重なり・縮め方・色の計算（Zen カレンダーの `core/` から移した。試験も）。`CalendarReader` が CalendarContract を読む窓口、`CalendarRepository` がビューごとに 1 日分を組む |
| `feature/feed/SidePanel.kt` | ホームの隣から引き出す面の土台（元は `OriginalFeed`）。フィードとカレンダーで共通。`SideOrder` が並ぶ順番 |
| `feature/calendar/` | `CalendarPanel`（見出し・ビューの切り替え・読み込み）、`CalendarDial`（下の操作。ビューの名前と日付のダイヤル）、`TimelineView`、`DayGridView`、`CalendarPulse`（今の印の動きと、クッキー・太陽・月の描き方）、`EmptyDay`（予定が無い日のめくりの子の置き方。絵は `core/designsystem/PageKid.kt`、時刻ごとの様子は `core/calendar/EmptyDays.kt`） |
| `feature/settings/CalendarSettings.kt` | 許可のカード・ビューの一覧・カレンダーの色 |
| `core/designsystem/CalendarLook.kt` | 寸法と色 |

## 決めたこと

- **描き方**: 行と帯は部品（押せる・読み上げられる）、線と印は 1 枚の `drawBehind`。引いた割合と今の時刻は描く所で読み、再構成しない
- **カレンダーの名前の場所**: 右下 → 左下 → 重なる予定のすぐ上、の順に、題・時刻・上に重なる予定とぶつからない所を探す（`OwnerSpot`）。置く前に文字の大きさを測る
- **行の高さ**: 文字を大きくする設定では、小さい文字ほど大きく伸びる。行の高さは描画と同じ計算（`lineOf`）で求め、空きのピルと前後の文字が入る高さより縮めない
- **めくりの子**: 画像ではなく図形で描き、日付だけが文字。文字は絵の一部なので、端末の文字の大きさに合わせて伸ばさない
- **権限**: 増えるのは `READ_CALENDAR` だけ。端末の予定を出すのに欠かせない。書き込みの許可は求めない
- **移さなかったもの**: Glance・WorkManager・アラーム（面が見えている間に自分で描けるので要らない）、設定の保存（ランチャーの `LauncherSettings` に入れる）

## Constitution Check

- I: 引き出しはフィードと同じ土台で、先に組んでおく。実機の Macrobenchmark は未実施
- III: 面に直接載せる文字は、後ろに見える色で明暗を決める
- IV・V: FR-030〜033。`scripts/release.sh` の許可の一覧に `READ_CALENDAR` を足した
- VI: 3.3.0 で例外を足した

## 残り（実機）

- 引き出し・切り替えの滑らかさと触感、ライト/ダーク × 壁紙 × 文字の大きさ、省電力モード
- 許可の 2 回断りと、端末の設定での取り消し
- 公開するとき: Play の「データ セーフティ」と権限の申告の見直し
