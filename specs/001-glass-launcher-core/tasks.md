# Tasks: ガラスのホーム画面

**Input**: `/specs/001-glass-launcher-core/` の plan.md・spec.md・research.md・data-model.md・contracts/・quickstart.md

**Tests**: 決まり（格子・検索・件数・壁紙の状態・バックアップ・ロック・フォルダ）の単体テストは憲章の品質ゲートで必須。画面のテストは quickstart の実機の表で行う。

パスは `app/src/main/kotlin/jp/miyavi/android/genericlauncher/`（以下 `…/`）と `app/src/test/kotlin/jp/miyavi/android/genericlauncher/`（以下 `test/`）。

## Format: `[ID] [P?] [Story] Description`

---

## Phase 1: Setup

- [x] T001 Gradle の土台（`settings.gradle.kts`・`build.gradle.kts`・`gradle.properties`・wrapper）を SumahoClaw と同じ版で作る
- [x] T002 `gradle/libs.versions.toml` に R12 の版（Compose BOM・material3・Haze 2.1.0・DataStore・serialization・Robolectric）を書く
- [x] T003 `app/build.gradle.kts`（minSdk 33・compileSdk/targetSdk 37・JVM 21・Compose・serialization・debug は `.debug`）
- [x] T004 [P] `app/src/main/AndroidManifest.xml`（HOME の Activity・設定・ピン留めの確認・通知リスナー・ユーザー補助・権限・`<queries>`）
- [x] T005 [P] Hugeicons Stroke Rounded の必要なアイコンを `app/src/main/res/drawable/ic_huge_*.xml` に、MIT ライセンスを `app/src/main/assets/licenses/hugeicons-MIT.txt` に置く
- [x] T006 [P] 文字列 `app/src/main/res/values/strings.xml`、テーマ `values/themes.xml`（透明・壁紙を見せるウィンドウ）

## Phase 2: Foundational

- [x] T007 `…/core/designsystem/Theme.kt`（Dynamic Color・`MotionScheme.expressive()`）
- [x] T008 [P] `…/core/designsystem/Spacing.kt`・`Shapes.kt`（AGENTS.md 2.4・2.5 の初期値、アイコンの形 Circle/Square）
- [x] T009 [P] `…/core/designsystem/Motion.kt`（`DRAG_LIFT_SCALE`、標準のスキーム、アニメーション削除の判定）
- [x] T010 [P] `…/core/designsystem/Haptics.kt`（`LocalLauncherHaptics`、grab/drop/reject/threshold/detent/frequentDetent/toggle、種類ごとの設定）
- [x] T011 `…/core/designsystem/Glass.kt`（面の種類・強さ・角丸・不透明度、共通の面の固定値、色味、代わりの面、Haze の呼び出しをここだけに）
- [x] T012 [P] `…/core/model/`（HomeLayout・Page・HomeItem〈App/Widget/Shortcut/Folder〉・DockSlot・LauncherSettings・SurfaceStyle・ItemAppearance。data-model）
- [x] T013 `…/core/store/LauncherStore.kt`（配置・非表示・設定を 1 つの DataStore に JSON で。3 つを 1 回の書き込みで置き換えられるようにまとめた）
- [x] T014 `…/core/apps/AppRepository.kt`（LauncherApps の一覧・Callback・起動。R4）
- [x] T015 [P] `…/core/icons/IconRenderer.kt`・`IconCache.kt`（形の切り抜き・白い台・テーマアイコン・LRU とファイル。R5）
- [x] T016 `…/LauncherApplication.kt`（依存の組み立て）
- [x] T017 [P] test: `GridPlacementTest.kt` を先に書く（重なり・格子の外・ドック満杯・格子の縮小の移し替え）
- [x] T018 `…/feature/home/GridPlacement.kt`（置ける位置・移し替え FR-040 の純粋な関数）

## Phase 3: US1 ＋ US6 ホームとアプリ一覧、動きと触感（P1・MVP）

**Independent Test**: quickstart の 1〜3、13e、15

- [x] T019 [P] [US1] test: `SearchMatcherTest.kt`（contracts/rules.md の表）
- [x] T020 [US1] `…/core/search/SearchMatcher.kt`（NFKC・ひらがな→カタカナ・小文字、組の順位、非表示は前方一致だけ。R6）
- [x] T021 [US1] `…/feature/home/HomeViewModel.kt`（配置・アプリ・設定・件数を束ねた不変の UI 状態）
- [x] T022 [US1] `…/LauncherActivity.kt`（HOME、edge-to-edge、縦固定、ホームボタンで閉じて 1 ページ目、予測型「戻る」）
- [x] T023 [US1] `…/feature/home/Workspace.kt`（HorizontalPager・自前の格子 Layout・ページの点）
- [x] T024 [US1] `…/feature/home/AppIcon.kt`（キャッシュ済みの絵・名前と影・件数・押す／長押し）
- [x] T025 [US1] `…/feature/home/Dock.kt`・`SearchPill.kt`（個別の面・数・大きさ）
- [x] T026 [US6] `…/feature/home/DragController.kt`（長押しで持ち上げ・`graphicsLayer` で追従・場所を空ける・端でページ送り・離して 1 回だけ確定・吸い込み／戻り）
- [x] T027 [US1] `…/feature/home/IconMenu.kt`（アプリ別の項目の枠・外す・情報・非表示・アンインストール、ガラスのメニュー）
- [x] T028 [US1] [US6] `…/feature/drawer/AppDrawerSheet.kt`（指に付くシート・速さの引き継ぎ・境の触感・後ろのぼけ・持ち手・検索欄・50 音順・スクロールバー）
- [x] T029 [US1] `…/feature/drawer/SearchResults.kt`（結果・確定で先頭・「Google アプリで検索」）
- [x] T030 [US1] `…/feature/home/DefaultHomePrompt.kt`（RoleManager の案内。R9）
- [x] T031 [US1] アプリの起動を押したアイコンから広げる（`makeScaleUpAnimation`。FR-043）

## Phase 4: US2 ガラスとぼかしの面（P2）

**Independent Test**: quickstart の 4〜9

- [x] T032 [P] [US2] test: `WallpaperStateTest.kt`（contracts/rules.md の壁紙の表）
- [x] T033 [US2] `…/core/wallpaper/WallpaperSource.kt`（許可・ライブ壁紙・ID の比較・縮めた 1 枚・色の変化の通知。R1）
- [x] T034 [US2] `…/core/wallpaper/WallpaperLayer.kt`（ページの割合から視差の位置を配り、`setWallpaperOffsets` も同じ値。R2）
- [x] T035 [US2] `…/core/designsystem/GlassMode.kt`（Real/Fallback、省電力モードの監視）
- [x] T036 [US2] ホームに壁紙とページの 2 層の透かす元を付け、ドック・ピル・シート・メニューを本物の面にする
- [x] T037 [US2] `…/feature/settings/`（SettingsActivity、見た目・ホーム・ドック・アプリ一覧の背景の見本つき調整・許可の案内）

## Phase 5: US7 ショートカット（P2）

- [x] T038 [US7] `…/core/shortcuts/ShortcutRepository.kt`（getShortcuts・startShortcut・pinShortcuts・onShortcutsChanged。R16）
- [x] T039 [US7] `…/core/shortcuts/PinRequestActivity.kt`（ピン留めの確認シート・空きへ置く）
- [x] T040 [US7] 長押しのメニューにアプリ別の項目、ホームの ShortcutItem の描画・起動・無効表示

## Phase 6: US9 ガラスのフォルダ（P2）

- [x] T041 [P] [US9] test: `FolderRulesTest.kt`（作る・入れる・取り出す・1 つで戻る・0 で消える・合計件数）
- [x] T042 [US9] `…/feature/home/FolderRules.kt`（純粋な関数）
- [x] T043 [US9] `…/feature/folders/FolderIcon.kt`・`FolderSheet.kt`（表紙、位置から広がるガラス、名前の変更、取り出し。R18）
- [x] T044 [US9] ドラッグで重ねてフォルダを作る・入れる（DragController に統合）

## Phase 7: US3 ウィジェット（P3）

- [x] T045 [US3] `…/core/widgets/LauncherWidgetHost.kt`（allocate・bind・許可・設定画面・listening・削除。R7）
- [x] T046 [US3] `…/feature/widgets/WidgetPicker.kt`（アプリごとの一覧）
- [x] T047 [US3] `…/feature/widgets/WidgetFrame.kt`（AppWidgetHostView・大きさの変更の枠と目盛りの触感・ガラスの台）

## Phase 8: US5 通知の件数（P3）

- [x] T048 [P] [US5] test: `BadgeCounterTest.kt`（contracts/rules.md の件数の表）
- [x] T049 [US5] `…/core/badges/BadgeCounter.kt`・`BadgeListenerService.kt`（R8）
- [x] T050 [US5] `…/core/designsystem/Badge.kt`（数字・99+・ドット、出る／消える動き）と設定

## Phase 9: US8 ロックとバックアップ（P3）

- [x] T051 [P] [US8] test: `BackupCodecTest.kt`・`LayoutLockTest.kt`
- [x] T052 [US8] `…/core/store/BackupCodec.kt`（書き出し・検証・当て直し。R17）
- [x] T053 [US8] 設定に書き出し／読み込み（SAF）、ロックの切り替え（設定・ホームのメニュー）

## Phase 10: US10 壁紙の調整（P3）

- [x] T054 [US10] 壁紙の暗さ・ぼかし・ダークのときだけ（WallpaperLayer と設定。R19）

## Phase 11: US4 非表示（P4）

- [x] T055 [US4] 非表示にする・管理画面で戻す・アンインストールで解除・検索の前方一致

## Phase 12: US11 ジェスチャー（P4）

- [x] T056 [US11] `…/core/gestures/LauncherGestureService.kt`（イベントを購読しないユーザー補助。R20）
- [x] T057 [US11] ホームの下へのスワイプ・ダブルタップの判定と設定の説明・許可

## Phase 13: Polish

- [x] T058 `./gradlew testDebugUnitTest` と `assembleDebug` を通す
- [ ] T059 実機の Pixel 11 Pro に入れて起動を確かめる（S1・S2 の確認を含む）
- [x] T060 `benchmark` モジュール（Macrobenchmark：ホームへ戻る・ページ送り・シート）と Baseline Profile
- [ ] T061 quickstart の表で実機確認し、結果を spec・research に反映

## Dependencies

- Phase 1 → Phase 2 → Phase 3（MVP）。Phase 4 以降は Phase 3 の上に独立して足せる
- US9（フォルダ）は US1 のドラッグ、US10 は US2 の壁紙に依存

## Implementation Strategy

MVP は Phase 3（ホーム・一覧・動き・触感）。そこで実機に入れて手触りを確かめ、Phase 4 のガラスへ進む。以降は優先度の順に 1 ストーリーずつ足す。

## 実装の記録（2026-12-17）

- T001〜T058・T060 完了。単体テスト 36 件（格子・ドロップ・フォルダ・検索・件数・壁紙の状態・バックアップ・ロック）が通過。debug / release（R8、3.3MB）と `benchmark` モジュールのビルドが通過
- 実機（Pixel 11 Pro）に debug・release を入れ、直接起動して落ちないことをログで確認（例外なし）
- 残り: T059 の見た目と S1・S2、T060 の Baseline Profile の生成と計測、T061 の quickstart の表は、端末のロックを解除した状態で行う（画面操作が要る）
