# Tasks: はじめての起動

**Input**: [spec.md](spec.md)・[plan.md](plan.md)

## Phase 1: 土台

- [x] T001 付属の壁紙 3 枚と記事の写真 5 枚を WebP にして `res/drawable-nodpi/` に入れる。重さと縞を確かめる（FR-006a・021d）
- [x] T002 `SetupProgress`: 進みの保存と、初めての起動の決め方。単体試験（FR-011・031・032）
- [x] T003 `WallpaperSource` の試し・決定・取り消し。`HomeViewModel` を `shown` に。単体試験（FR-006d・007）
- [x] T004 ステータスバーの印の明暗（FR-006b）
- [x] T005 `FRESH_INSTALL` の種類をぼかしに（FR-006g）

## Phase 2: 壁紙を選ぶ部品

- [x] T006 `WallpaperChoices` と `WallpaperPickerSheet`。ホームの長押し・設定から開く（FR-006c〜e）
- [x] T007 設定の種類の並び（FR-006f）

## Phase 3: US1 壁紙と透過効果で始まる

- [x] T008 `SetupStage`（縮める・終わると大きくなる）と `LauncherActivity` への組み込み（FR-003）
- [x] T009 `SetupScreen` の 1 画面目・戻る・スキップ・進みの保存（FR-001・001a・004〜007）

## Phase 4: 動く見本

- [x] T010 `DemoStage`（入れ子の画面・台本・指・止める）（FR-021）
- [x] T011 カレンダーの見本（FR-021b・d）
- [x] T012 `FeedLibrary` の抜き出しとフィードの見本（FR-021c・d）
- [x] T013 フォルダの見本（FR-021a）
- [x] T014 スタックの見本（FR-021a）

## Phase 5: US2・US3・US4

- [x] T015 カレンダーとフィードの画面・許可（FR-008・009）
- [x] T016 便利な機能の画面・既定のホーム（FR-010・020・023）
- [x] T017 設定の「できること」（FR-030）

## Phase 6: 仕上げ

- [ ] T018 画面の試験（準備の通し・スキップ・戻る・断る・途中・前の版・アニメーション削除・2 面・文字 200%）
- [ ] T019 `AGENTS.md`・`docs/privacy-policy.md`・README・ライセンスの要否
- [ ] T020 リリース版を作り、実機で確かめる（見え方・滑らかさ・縞・印の明暗）
