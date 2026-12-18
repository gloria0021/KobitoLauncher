# Research: ガラスのホーム画面（001-glass-launcher-core）

各項目は「決めたこと / 理由 / 比べた案」。実機で確かめるまで確定しないものは **要スパイク** と書き、tasks の最初に置く。

## R1. 壁紙の読み取りと描画（FR-011・016・017）

- **決めたこと**:
  - 読み取りは `WallpaperManager.getDrawable(FLAG_SYSTEM)`。`MANAGE_EXTERNAL_STORAGE`（全ファイルへのアクセス）があるときだけ呼ぶ。Android 13 は許可が無いと既定の壁紙が返り、14 以降は `SecurityException` になる（公式リファレンス）。許可の有無は `Environment.isExternalStorageManager()` で見る。
  - ライブ壁紙は `getWallpaperInfo(FLAG_SYSTEM) != null` で見分け、読まずに代わりの面にする（ライブ壁紙のときは既定の壁紙が返るため）。
  - 読んだ絵は、画面の高さに合わせて縮めた 1 枚だけを `ImageBitmap` で持つ（元の大きさを抱えない。憲章 V）。処理は `Dispatchers.Default` で行い、ホームの最初の表示を待たせない。
  - 変更の検知は `WallpaperManager.addOnColorsChangedListener` を合図にし、`getWallpaperId(FLAG_SYSTEM)` が前と違えば読み直す。ホームが前面に戻る `onStart` でも ID を比べる（合図を取りこぼしたときの保険）。
  - ウィンドウは `windowShowWallpaper=true` のままにする。アプリの起動と戻りのアニメーションの間はシステムの壁紙が見えるので、`setWallpaperOffsets` で両者の位置を合わせる。
- **理由**: 公開 API だけで、静止画の壁紙を本物どおりに透かせる唯一の方法。Pixel Launcher の「壁紙とスタイル」で変えても ID の比較で必ず追いつく。
- **比べた案**: ランチャーで画像を選んでシステムの壁紙にも設定する方式（許可は要らないが、壁紙を変える場所が 2 つになる）、`FLAG_BLUR_BEHIND`（画面全体しかぼかせない）。マスターの判断で案 A に確定。
- **要スパイク S1**: システムの壁紙の切り取り方（Android 15 以降の複数の切り取り）と、自前で描く絵の位置が 1px も違わないか。違うなら、起動と戻りのアニメーションの間だけ差が見える。その場合も SC-005（ガラスの下と外の絵の一致）は自前の絵どうしなので満たせる。

## R2. 壁紙の位置と視差（FR-012）

- **決めたこと**: システムの静止画の壁紙と同じ規則で位置を決める。絵が画面より横に広いときだけ、ページの位置（0〜1）に応じて横へ送る。狭いときは中央で止める。位置は 1 つの `State<Float>`（ページ送りの割合）から、壁紙・ガラスの下の絵・`setWallpaperOffsets` の 3 つへ同じ値を配る。
- **理由**: 位置を決める元を 1 つにすれば、ガラスの下と外の絵がずれる余地が無い（SC-005）。
- **比べた案**: 視差を独自の係数で付ける（システムの壁紙と動きが変わり、アニメーションの間にずれる）。

## R3. ガラスとぼかし（Haze）の組み立て（FR-013〜016・022）

- **決めたこと**:
  - Haze **2.1.0**（`haze` / `haze-blur` / `haze-glass` / `haze-glass-material3`）。SumahoClaw で同じ Compose・Material 3 の版と組んで動いている。2.2.0（2026-12-02）は版を揃えて確かめてから上げる。
  - 透かす元（`hazeSource`）は 2 層。1 層目は壁紙、2 層目はホームのページ（アイコン・ウィジェット）。面ごとに入力を選ぶ。

    | 面 | 透かすもの |
    |---|---|
    | ドック・検索のピル | 壁紙＋ページ |
    | ウィジェットの台 | 壁紙だけ（自分の上のウィジェットを透かさない） |
    | 検索欄（ホーム・アプリ一覧・ウィジェット） | 壁紙だけ（ページのアイコンが透けて文字とぶつかるため。2026-12-18） |
| メニュー・ポップアップ | 壁紙＋ページ。ガラスは後ろを軽くぼかす（すりガラス、10dp）ので、映ったアイコン・ウィジェットは形と色だけ残る（壁紙だけにしたら後ろが透けず穴に見えたため戻した。2026-12-18） |
| アプリ一覧のシート | ぼかし: 壁紙＋ページ。開く割合に応じてぼかしを強める。ガラス: 壁紙だけ（ぼかさないので、ページのアイコンが一覧のアイコンと二重に見えるため。2026-12-18） |
    | メニュー・シート | すぐ下にあるもの全部 |

  - 共通部品は `core/designsystem/Glass.kt` に集める（SumahoClaw と同じ形）。画面から Haze の API を直接呼ばない。
  - 代わりの面（ぼかし無し）に切り替える条件は 3 つ。いずれかのときに切り替え、切り替えは次のフレームから効く（FR-016 の 1 秒以内）。
    - 壁紙が使えない（許可が無い・ライブ壁紙・読み取りの失敗）
    - 省電力モード（`PowerManager.isPowerSaveMode` と `ACTION_POWER_SAVE_MODE_CHANGED`）
    - 設定で強さが 0
- **理由**: Haze は同じウィンドウの中しか透かせないので、壁紙を自前で描いた上で面ごとに入力を選ぶのが本物の透け方（憲章 III）。
- **比べた案**: `Modifier.blur`（自分の中身しかぼかせない）、`RenderEffect` の直書き（SumahoClaw で積んだ部品を捨てることになる）。
- **要スパイク S2**: ウィジェット（Compose の `AndroidView` に入れた `AppWidgetHostView`）が、Haze の透かす元として描かれるか。描かれない場合は、アプリ一覧の後ろでウィジェットだけぼけずに残る。そのときはウィジェットを含まないぼかしにし、spec の US2-3 を直す。

## R4. アプリの一覧と変化の追従（FR-004・007）

- **決めたこと**: `LauncherApps.getActivityList(null, myUserHandle)` で一覧を作り、`LauncherApps.Callback`（追加・削除・変更・利用可否）で差分を反映する。起動は `LauncherApps.startMainActivity`。アイコンの位置から開く動きは `ActivityOptions.makeScaleUpAnimation`。
- **理由**: ランチャー用の公開 API で、`QUERY_ALL_PACKAGES` が要らない。
- **比べた案**: `PackageManager.queryIntentActivities`（パッケージの可視性で `<queries>` が要り、変化の通知も別に組む必要がある）。

## R5. アイコンの形とテーマアイコン（FR-009）

- **決めたこと**:
  - `AdaptiveIconDrawable` は前景・背景の層を取り出し、自前の形（サークル／スクエア）で切り抜いて描く。スクエアは Pixel の「シェイプ」の 2 番目に近い角丸の四角（超楕円。角の丸みは plan の AGENTS.md で数値を決める）。
  - 形を持たない古いアイコンは、同じ形の白い台に 70% の大きさで載せる（今の Pixel Launcher の見た目）。
  - テーマアイコンは `AdaptiveIconDrawable.getMonochrome()`（API 33）があるアプリだけ。色は `primaryContainer` の台に `onPrimaryContainer` の線。オン/オフはランチャーの設定で持つ。
  - 描いたアイコンは、パッケージ・版・形・テーマ・大きさをキーにして、メモリ（LRU）とキャッシュのフォルダ（PNG）に置く。プロセスの再起動後はキャッシュから先に出す（憲章 I）。
- **理由**: 形を自前で持てば、システムの形の設定に左右されずに 2 つを切り替えられる。Pixel Launcher のテーマアイコンの設定は他のランチャーから読めない。
- **比べた案**: 毎回 `getBadgedIcon` で描く（形を揃えられず、起動が遅い）。

## R6. 検索（FR-005・025・036）

- **決めたこと**:
  - 名前と入力の両方を同じ規則で揃えてから比べる。
    - NFKC（全角と半角）
    - ひらがなをカタカナへ
    - 英字を小文字へ
  - 並び順は次のとおり。同じ組の中は 50 音順。
    1. 前方一致
    2. 語の頭での一致（空白や記号の後）
    3. 途中での一致
  - 非表示のアプリは 1（前方一致）の組にだけ入れる。
  - 一覧の 50 音順は `Collator.getInstance(Locale.JAPANESE)` を使う。
  - 「Google アプリで検索」は `Intent.ACTION_WEB_SEARCH`（`SearchManager.QUERY`、パッケージは `com.google.android.googlequicksearchbox`）。解決できるかを確かめるため、マニフェストの `<queries>` にこの Intent を書く。
- **理由**: システムは名前の読み仮名を持たないので、文字を揃える範囲で探す（spec FR-005 に明記済み）。
- **比べた案**: あいまい検索のライブラリ（依存が増え、日本語の名前の並びの予測がつきにくい）。

## R7. ウィジェット（FR-020〜023）

- **決めたこと**:
  - 置くとき:
    - `AppWidgetHost`（ホストの ID は 1 つ）で `allocateAppWidgetId` を取り、`bindAppWidgetIdIfAllowed` で結び付ける。許されないときは `ACTION_APPWIDGET_BIND` で利用者に許可を求める。
    - ウィジェット側の設定画面は `startAppWidgetConfigureActivityForResult` で開き、取り消されたら ID を返す。
  - 描くとき: Compose の `AndroidView` に `AppWidgetHostView` を入れ、大きさは `updateAppWidgetSize(Bundle, List<SizeF>)`（API 31）で伝える。
  - 選ぶとき: ウィジェットの一覧は `AppWidgetManager.getInstalledProvidersForProfile` を使い、アプリごとにまとめる。
  - 消すとき: 提供元のアプリが消えたら `LauncherApps.Callback.onPackageRemoved` で取り除き、ID を `deleteAppWidgetId` で返す。
  - 聞くとき: `startListening` は `onStart`、`stopListening` は `onStop` で呼ぶ。
- **理由**: 公開 API の標準の流れ。`BIND_APPWIDGET` はシステムだけの権限なので、許可を求める画面を通す。
- **比べた案**: なし（公開の手段はこれだけ）。

## R8. 通知の件数（FR-029〜034）

- **決めたこと**:
  - `NotificationListenerService` を同じプロセスで動かす。
  - 数え方:
    - パッケージごとに、残った通知の `number`（0 より大きければその値、そうでなければ 1）を足す。
    - 数えない通知（いずれか 1 つでも当てはまれば除く）:
      - `Ranking.canShowBadge()` が false（端末の設定でバッジがオフ）
      - まとめ用の通知（`FLAG_GROUP_SUMMARY`）
      - 常駐の通知（`FLAG_ONGOING_EVENT`・`FLAG_FOREGROUND_SERVICE`）
      - タイトルも本文も無い通知
  - 件数だけを `StateFlow<Map<パッケージ, Int>>` に流し、通知の中身は持たない（FR-034）。
  - 接続のたびに `activeNotifications` から数え直す（FR-031）。
  - 許可の画面は `Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS`（API 30）で、本ランチャーの項目を直接開く。
- **理由**: ランチャーが通知を知る公開の方法はこれだけ。Launcher3 も同じ数え方の考え方。
- **比べた案**: アプリの「未読数」の非公式な仕組み（各社独自で、Pixel では使えない）。

## R9. 既定のホームアプリの案内（FR-001）

- **決めたこと**: `RoleManager.createRequestRoleIntent(ROLE_HOME)` でシステムの選択の画面を出す。断られたら `Settings.ACTION_HOME_SETTINGS` へのボタンを出す。
- **理由**: Android 10 以降の標準の手段。

## R10. 保存（FR-008・024・026・027）

- **決めたこと**:
  - ホームの配置（ページ・項目・ドック・ウィジェット）と非表示の一覧は、kotlinx.serialization の JSON を DataStore（型付き）に 1 つずつ置く。
  - 見た目の設定は Preferences DataStore に置く。
  - 書き込みは操作を離したときにまとめて 1 回だけ行う。
- **理由**: 項目は数百まで。表の結合も検索も要らないので、Room（SQL のデータベース）は過剰（憲章 VI）。
- **比べた案**: Room（SumahoClaw は会話の履歴のために使うが、ここでは要らない）。

## R11. ホームの格子とドラッグ（FR-002・006）

- **決めたこと**:
  - ページは `HorizontalPager`、格子は自前の `Layout`（セルの大きさから位置を決める）。
  - ドラッグは `pointerInput` の長押しから始め、動かしている項目だけを最上の層に浮かせ、`graphicsLayer { translationX/Y }` で動かす（毎フレームの再構成をしない。憲章 I）。
  - 端に寄せて 600ms 止めると隣のページへ送る。
  - 置ける位置の判定は純粋な関数にし、単体テストする。
- **理由**: ドラッグ＆ドロップの部品は既存のライブラリでは格子とページをまたげない。判定を関数に分ければ確かめられる。
- **比べた案**: `Modifier.dragAndDropSource`（システムのドラッグ。ページ送りと組み合わせると動きの制御が難しい）。

## R12. 版と構成

- **決めたこと**: SumahoClaw の `gradle/libs.versions.toml` と同じ組み合わせを土台にする。
  - ビルド: AGP 9.5.1、Kotlin 2.4.21
  - UI: Compose BOM 2026.09.00、material3 1.5.0-alpha22
  - 保存と非同期: DataStore 1.3.0、coroutines 1.11.0、serialization 1.13.0
  - 素材表現: Haze 2.1.0
  - テスト: Robolectric 4.18、Roborazzi 1.79.0
  - Navigation 3・Room・OkHttp は入れない（画面はホームと設定だけ、保存は R10、通信しない）。
  - `minSdk 33`、`targetSdk`・`compileSdk` は SumahoClaw に合わせる。
  - モジュールは `app` 1 つと、計測用の `benchmark`（Macrobenchmark）の 2 つ。
- **理由**: この PC で動作実績のある組み合わせで、ビルドの不安を減らす。
- **パッケージ名（仮）**: `jp.miyavi.android.genericlauncher`、表示名（仮）「GenericLauncher」。正式な名前が決まったら変える。

## R13. 性能の測り方（SC-001・002・006）

- **決めたこと**:
  - `benchmark` モジュールの Macrobenchmark で 2 つを測る。
    - ホームへ戻る時間（`StartupMode.WARM` 相当の、アプリから HOME の Intent を送る筋書き）
    - フレームの遅れ（`FrameTimingMetric`。ページ送り・アプリ一覧の開閉・スクロール）
  - 電池は 1 日の実機運用で、Pixel の電池の画面で比べる。
- **理由**: SC を数字で確かめるための最小の道具。

## R14. 動きと触感（FR-041〜047、憲章 I）

- **決めたこと**:
  - 動きは `MotionScheme.expressive()` のトークンだけを使う。
    - 位置・大きさ・形は spatial（`fast` / `default`）。シートの開閉とセルへの吸い込みは `defaultSpatialSpec()`、持ち上げは `fastSpatialSpec()`。
    - 色・不透明度は effects（弾ませない）。
    - 画面全体が動くもの（ページ送りの止まり方）は弾ませない。
  - 指で動かすもの（シート・ページ・ドラッグ）は `Animatable` を指に `snapTo` で付け、離したら `VelocityTracker` の速さを `animateTo(initialVelocity = …)` に渡す。動いている途中でつかんだら `stop()` してその位置から続ける（FR-042）。
  - ホームのアイコンは、開くアプリの起点として `ActivityOptions.makeScaleUpAnimation`（押したアイコンの位置と大きさ）を渡す（FR-043）。
  - 120Hz に乗せるため、次のことを守る。
    - 毎フレームの値は `graphicsLayer {}` / `Modifier.offset {}` のラムダで読む。
    - ドラッグ中はほかのアイコンの移動も `graphicsLayer` で行い、格子の配置そのものは離したときに 1 回だけ確定する。
    - ガラスの面はぼかしの計算の解像度を落とせる設定を Haze に渡し、強さ 10 で計測して決める（R13）。
    - アイコンの絵はキャッシュ済みの `ImageBitmap` を描くだけにし、動きの間に作らない。
  - 「アニメーションを削除」は `Settings.Global.ANIMATOR_DURATION_SCALE` が 0 かどうかで見て、移動の動きを省く（FR-047）。
  - Baseline Profile を `benchmark` モジュールで作り、最初の動きのコンパイル待ちでフレームを落とさないようにする。
- **理由**: SumahoClaw の AGENTS.md 2.8 で積んだ作法をそのまま使える。速さの引き継ぎは `Animatable` で公開 API の範囲で完結する。
- **比べた案**: `tween` の固定時間（途中で向きを変えると速さが途切れる）、`AnchoredDraggable` のシート（使えるが、ぼかしの割合を同じ値から配るため自前の `Animatable` にする。実装時に `AnchoredDraggable` で足りるなら置き換えてよい）。

## R15. 触感（FR-045・046）

- **決めたこと**: SumahoClaw の `core/designsystem/Haptics.kt` と同じ形で、`LocalLauncherHaptics` の意味の名前（`grab()`・`drop()`・`reject()`・`threshold()`・`detent()`・`toggle()`）から `HapticFeedbackType`（`LongPress`・`GestureEnd`・`Reject`・`GestureThresholdActivate`・`SegmentTick`・`ToggleOn/Off`）を鳴らす。画面から `LocalHapticFeedback` を直接呼ばない。種類ごとの設定で切る。波形は作らない。
- **理由**: 端末の定義に任せれば Pixel の他の画面と同じ手触りになり、「タッチ時のバイブレーション」の設定にも自動で従う。
- **比べた案**: `Vibrator` で波形を作る（端末ごとに手触りが変わり、設定にも従わない）。

## R16. ピン留めとアプリ別の項目（FR-048〜051）

- **決めたこと**:
  - `LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT` と `ACTION_CONFIRM_PIN_APPWIDGET` を受ける透明な Activity を置く。`LauncherApps.getPinItemRequest(intent)` で中身を取り、確認の後に `accept()` して空きに置く。
  - アプリ別の項目は `LauncherApps.getShortcuts(ShortcutQuery)`（動的・マニフェスト・ピン留め）で取り、`startShortcut` で開く。ホームのピン留めの一覧は `pinShortcuts` で保つ。
  - 変化は `LauncherApps.Callback.onShortcutsChanged` で受ける。
  - これらは既定のホームアプリ（`ROLE_HOME`）であるときだけ使える。既定でないときは項目を出さない。
- **理由**: Launcher3 と同じ公開 API。受け付けないと Chrome などの `requestPinShortcut` が失敗する。

## R17. バックアップと配置のロック（FR-052〜055）

- **決めたこと**:
  - 書き出しと読み込みは Storage Access Framework（`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`、`application/json`）。中身は data-model の Backup。通信しない。
  - 読み込みは、先に全体を解析して検証し、成功したときだけ 3 つの保存先を順に置き換える（途中で失敗したら置き換え前の写しへ戻す）。
  - ロックは `LauncherSettings.layoutLocked`。ドラッグの開始の判定と、メニューの項目の出し分けの 2 か所で見る。
- **理由**: Zen のバックアップと同じ形で、許可が要らない。

## R18. フォルダ（FR-056〜060）

- **決めたこと**: フォルダはホームの格子の 1×1 の要素。開いた面は `Glass.kt` の共通の面で、フォルダのセルの位置と大きさから `Animatable` の割合 0→1 で広げる（形と位置は同じ値から補間し、後ろのぼかしもこの割合に比例）。中の格子は 3 列（中が 10 個以上なら 4 列）で、ページ送りは縦のスクロール。ドラッグで外へ出したら面を閉じてホームのドラッグへ引き継ぐ。表紙は中の先頭 4 つの `ImageBitmap` を縮めて並べる（キャッシュ済みの絵を描くだけ）。
- **理由**: ホームの部品（格子・ドラッグ・ガラス・動き）の使い回しで済む。

## R19. 壁紙の調整（FR-061〜063）

- **決めたこと**: 暗さは壁紙の上に `scrim` の色を不透明度で重ねる。ぼかしは縮めた壁紙に、壁紙を読んだとき・設定を変えたときに 1 回だけ `RenderEffect` を掛けた絵を作り直して持つ（毎フレーム計算しない）。ガラスの面は、この調整済みの絵を透かす元にするので、面の下と外は同じだけ暗く・ぼける。
- **理由**: 自前で描く壁紙に足すだけで、システムの壁紙には触れない。

## R20. ジェスチャー（FR-064〜067）

- **決めたこと**: `AccessibilityService` を 1 つ宣言し、設定の XML ではイベントを何も購読しない（`accessibilityEventTypes` を空、`canRetrieveWindowContent=false`）。ランチャーが下へのスワイプ（何も無い所で縦に一定以上、アプリ一覧・フォルダ・メニューが閉じているとき）とダブルタップ（何も無い所）を判定し、同じプロセスのサービスに `performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS / GLOBAL_ACTION_LOCK_SCREEN)` を頼む。サービスが動いていない（許可が無い）ときは何もしない。
- **理由**: 公開の方法はこれだけ。画面の中身を読まない設定にして、FR-066 を作りで守る。
- **比べた案**: `StatusBarManager` のリフレクション（憲章 III に反する）、`DevicePolicyManager.lockNow`（端末管理者の有効化が要り、解除に生体認証が使えなくなる）。
