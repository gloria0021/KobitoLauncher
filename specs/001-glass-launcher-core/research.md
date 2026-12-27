# Research: ガラスのホーム画面（001-glass-launcher-core）

各項目は「決めたこと / 理由 / 比べた案」。実機で確かめるまで確定しないものは **要スパイク** と書き、tasks の最初に置く。

## R1. 壁紙を見せる方法（FR-011・016・017）

- **決めたこと（2026-12-18。案 A、マスター選択）**:
  - システムの壁紙の絵は読まない。Android 14 から `getDrawable()` は「すべてのファイルへのアクセス」（`MANAGE_EXTERNAL_STORAGE`）か、システムアプリだけの `READ_WALLPAPER_INTERNAL` が無いと `SecurityException`（SDK 37 の `WallpaperManager` で確認）。前者があると決済アプリ（PayPay）が開かなかった。
  - ふだん画面に見せるのは端末の壁紙そのもので、手元の絵は透過効果に映す元としてだけ描く（層の濃さ 0。2026-12-26 改訂。以前は手元の絵を画面にも描いた）。端末はアプリから戻る間に壁紙を広げ、その倍率は端末ごとに違って公開されていないので、入れ替えると大きさが変わって見えた。試し・「壁紙をぼかす」・はじめての準備・広い画面では手元の絵を見せ、見せたらホームを離れるまで戻さない
  - 選ぶのは付属の 3 枚か写真で、決めるまでは絵だけを試しに見せる（`WallpaperSource.preview` → `commit`。specs/006-first-run）。付属の絵は、暗い所に縞が出ないよう劣化しない形で保存し、横は画面の 1.1 倍までに切る
  - ランチャーで壁紙を選ぶ。写真の選択画面（`PickVisualMedia`。許可は要らない）で画像を選び、設定する場所（ホーム画面／ホーム画面とロック画面）を聞いて、画面の高さに縮め横は画面の 1.5 倍まで（折りたたみでは、内側の画面でも足りるよう画面の高さと同じ幅まで。2026-12-25）に切った絵を `filesDir/wallpaper/home.jpg` に保存し、同じ絵を `WallpaperManager.setBitmap`（`SET_WALLPAPER`。インストール時に自動で与えられる）でシステムの壁紙にもする。そのときのシステムの壁紙の ID を一緒に保存する。
  - 手元の絵を使うのは、保存した ID がシステムの今の壁紙の ID と同じで、ライブ壁紙でないときだけ（`WallpaperRules.decide`）。ID は `addOnColorsChangedListener` と、ホームが前面に戻る `onStart` で見る。違えば「ランチャーの外で変わった」として描くのをやめ、設定で選び直しを勧める。
  - 手元の絵を使えないときは、ウィンドウは `windowShowWallpaper=true` のままシステムの壁紙を透かし、ぼかしは OS のウィンドウぼかし（窓の背景のぼかし `setBackgroundBlurRadius`）で作る（`core/designsystem/WindowBlur.kt`。2026-12-20 改訂。以前は `FLAG_BLUR_BEHIND` で、アプリの切り替えのときに角のとがった四角のぼかしが残った）。OS がぼかしを描けるかは `isCrossWindowBlurEnabled` で見て、切れていれば暗くする。
  - 設定の見本の背景は、手元の絵があればそれ、無ければ `getWallpaperColors`（許可は要らない）の色で描いた代わり。
- **理由**: 許可なしで壁紙の絵を持てるのは、ランチャー自身が選ばせた画像だけ。ダイナミックカラーはシステムが新しい壁紙から普段どおり作る。
- **比べた案**:
  - 全ファイルへのアクセスで読む（旧案。決済アプリが開かない）。許可を一時的に付けて読む（壁紙を変えるたびに付け外しが要る）。
  - OS のウィンドウぼかしだけ（2026-12-18 に試した。面の下の壁紙がぼけず、ガラスにならなかった。マスター評価「めっちゃ微妙」）。
  - 面ごとに窓の後ろをぼかす（窓の背景のぼかしは窓に 1 つで、面ごとには掛けられない）。Launcher3 の方式（`SurfaceControl.Transaction.setBackgroundBlurRadius` などは `@hide`。憲章 III）。
- **要スパイク S1**: `setBitmap` した絵の、システムの切り取り方（Android 15 以降の複数の切り取り）と自前で描く位置が一致するか。違っても見えるのはアプリの起動と戻りの間だけ。

## R2. 壁紙の位置と視差（FR-012）

- **決めたこと**: システムの壁紙の位置を `setWallpaperOffsets` でページ送りの割合（0〜1）に合わせる。「ページに合わせて壁紙を動かす」（FR-069）がオフなら中央で止める。
  端から端までは、少なくても 4 ページあるとみなして割る（`wallpaperSpan`。Launcher3 と同じ。2026-12-26）。ページの数が変わる・1 面と 2 面が替わるときは、見えていた位置との差だけを 0 へ寄せる（`WallpaperTravel`）。分母だけを動かすと、最後のページが消えたときに一度逆へ飛んだ。
- **理由**: 壁紙を描くのはシステムなので、位置を送るだけでずれは起きない。
- **比べた案**: 視差を独自の係数で付ける（システムの規則と変わる）。

## R3. ガラスとぼかし（Haze）の組み立て（FR-013〜016・022）

- **決めたこと**:
  - Haze **2.1.0**（`haze` / `haze-blur` / `haze-glass` / `haze-glass-material3`）。SumahoClaw で同じ Compose・Material 3 の版と組んで動いている。
  - 透かす元（`hazeSource`）は 2 層。1 層目はランチャーで選んだ壁紙（描けるときだけ）、2 層目はホームのページ（アイコン・ウィジェット）。壁紙の層が無いときは、面の下に直接見える壁紙を覆うため、面の後ろの色（Haze の `backgroundColor`）を色味の 50%（`WALLPAPER_VEIL`）にする。

    | 面 | 透かすもの |
    |---|---|
    | ドック | 壁紙＋ページ |
    | 検索欄（ホーム・アプリ一覧・ウィジェット）・ウィジェットの背景 | 壁紙だけ（`GlassSource.WallpaperOnly`。後ろのアイコンが文字とぶつかるため。壁紙の層が無ければ色味だけ） |
    | メニュー・ポップアップ | 壁紙＋ページ。ガラスは後ろを軽くぼかす（すりガラス、10dp）ので、映ったアイコン・ウィジェットは形と色だけ残る |
    | アプリ一覧 | 壁紙の層があれば、ガラスは壁紙だけ・ぼかしはぼかし済みの壁紙を開く割合で重ねる。無ければ面は描かず OS のぼかし |
    | フォルダ・ウィジェットの一覧の後ろ | 壁紙＋ページを Haze で。壁紙の層が無ければ壁紙は OS のぼかしで（開く割合に合わせる） |

  - 共通部品は `core/designsystem/Glass.kt` に集める。画面から Haze の API を直接呼ばない。
  - 代わりの面（ぼかし無し）に切り替える条件は 2 つ。省電力モード（`PowerManager.isPowerSaveMode` と `ACTION_POWER_SAVE_MODE_CHANGED`）と、設定で強さが 0。
- **理由**: Haze は同じウィンドウの中しか透かせない。壁紙まで透かすには、ランチャーが壁紙を描く必要がある（憲章 III 2.1.0）。
- **比べた案**: `Modifier.blur`（自分の中身しかぼかせない）、`RenderEffect` の直書き（SumahoClaw で積んだ部品を捨てることになる）。

## R4. アプリの一覧と変化の追従（FR-004・007）

- **決めたこと**: `LauncherApps.getActivityList(null, myUserHandle)` で一覧を作り、`LauncherApps.Callback`（追加・削除・変更・利用可否）で差分を反映する。起動は `LauncherApps.startMainActivity`。アイコンの位置から開く動きは `ActivityOptions.makeScaleUpAnimation`。
- **理由**: ランチャー用の公開 API で、`QUERY_ALL_PACKAGES` が要らない。
- **比べた案**: `PackageManager.queryIntentActivities`（パッケージの可視性で `<queries>` が要り、変化の通知も別に組む必要がある）。

## R5. アイコンの形とテーマアイコン（FR-009）

- **決めたこと**:
  - `AdaptiveIconDrawable` は前景・背景の層を取り出し、自前の形（サークル／スクエア）で切り抜いて描く。「通常」は端末の形（`getIconMask`）で切り抜く（2026-12-20）。スクエアは Pixel の「シェイプ」の 2 番目に近い角丸の四角（超楕円。角の丸みは plan の AGENTS.md で数値を決める）。
  - 形を持たない古いアイコンは、同じ形の白い台に 70% の大きさで載せる（今の Pixel Launcher の見た目）。
  - ミニマル（旧称テーマアイコン）は `AdaptiveIconDrawable.getMonochrome()`（API 33）があればそれを、無ければ明るさから作った 2 色で描く。色は `surfaceContainerHighest` の台に `onSurfaceVariant`（ダークは `primary`）（2026-12-18 改訂。以前は単色の層があるアプリだけ）。見た目はほかに AI Era と透過効果がある（AGENTS.md 2.5）。
  - 絵の出どころは、1 つずつの差し替え → 全体のアイコンパック → アプリのアイコンの順（`AppIconSource`。2026-12-20）。
  - 描いたアイコンは、パッケージ・版・形・見た目・出どころ・大きさをキーにして、メモリ（LRU）とキャッシュのフォルダ（PNG）に置く。プロセスの再起動後はキャッシュから先に出す（憲章 I）。
- **理由**: 形を自前で持てば、システムの形の設定に左右されずに切り替えられる。Pixel Launcher のテーマアイコンの設定は他のランチャーから読めない。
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
  - 「ブラウザで検索」は `Intent.ACTION_VIEW` で `https://www.google.com/search?q=…` を `CATEGORY_BROWSABLE` 付きで開く（既定のブラウザ）。解決できるかを確かめるため、マニフェストの `<queries>` に https の VIEW を書く（2026-12-19 改訂。以前は `ACTION_WEB_SEARCH` で Google アプリへ）。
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
  - ホームの配置（ページ・項目・ドック・ウィジェット）と非表示の一覧と見た目の設定は、kotlinx.serialization の JSON にして、1 つの Preferences DataStore に 1 つずつの値で置く。知らない項目は無視し、無い項目は既定で読む。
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
  - テスト: Robolectric 4.18（画面の絵もこれで撮る）
  - Navigation 3・Room・OkHttp は入れない（画面はホームと設定だけ、保存は R10、通信はフィードだけで `HttpURLConnection`）。
  - `minSdk 33`、`targetSdk`・`compileSdk` は SumahoClaw に合わせる。
  - モジュールは `app` 1 つと、計測用の `benchmark`（Macrobenchmark）の 2 つ。
- **理由**: この PC で動作実績のある組み合わせで、ビルドの不安を減らす。
- **パッケージ名**: `jp.miyavi.android.kobitolauncher`、表示名「KobitoLauncher」（マスター決定 2026-12-18。仮の名前 GenericLauncher から改名）。改名前に書き出したバックアップ（形式 `jp.miyavi.genericlauncher.backup`）も読める。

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
    - 位置・大きさ・形は spatial（`fast` / `default`）。アプリ一覧の開閉とセルへの吸い込みは `defaultSpatialSpec()`、持ち上げと、フィード・カレンダーの開閉は `fastSpatialSpec()`（フィード・カレンダーは 2026-12-27 改訂。以前は `default`）。
    - 色・不透明度は effects（弾ませない）。
    - 画面全体が動くもの（ページ送りの止まり方）は弾ませない。
  - 指で動かすもの（シート・ページ・ドラッグ）は `Animatable` を指に `snapTo` で付け、離したら `VelocityTracker` の速さを `animateTo(initialVelocity = …)` に渡す。動いている途中でつかんだら `stop()` してその位置から続ける（FR-042）。
  - 開くか戻るかの境は、つかんだ所と、そのとき向かっていた側から決める（`paneBorder`。FR-042a）。途中でつかんでそのまま離せば、元の行き先へ続く。
  - 速さは、動いた量の積み上げで測る。つかんだ物そのものが動くので、その中の位置で測ると逆向きの速さになる（アプリ一覧の持ち手を素早く下へ払うと、閉じずに開き直していた。2026-12-27）。止めてから離したときは 0 にする（`FlingSpeed`。FR-042a）。
  - 続けて払ったときは、指をホームの一番外で受け、動いている面・ページは行き先まで進めて、指だけを次の面へ渡す（`pullPanel`・`swipePagesOutside`・`landOnFirstPage`。FR-042b）。ページの行き先は、途中の位置ではなく、向かっていたページから 1 つと数える。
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
  - フィードで保存した記事も入れる（1,000 件・12MB まで、新しい順。読めるファイルの上限は 16MB で、書いたファイルは必ず読み戻せる）。読み込みでは今ある記事に足す（2026-12-26）。
  - ロックは `LauncherSettings.layoutLocked`。ドラッグの開始の判定と、メニューの項目の出し分けの 2 か所で見る。
- **理由**: Zen のバックアップと同じ形で、許可が要らない。

## R18. フォルダ（FR-056〜060）

- **決めたこと**: フォルダはホームの格子の 1×1（小）か 2×2（大）の要素。開いた面は `Glass.kt` の共通の面で、フォルダのセルの位置と大きさから `Animatable` の割合 0→1 で広げる（形と位置は同じ値から補間し、後ろのぼかしもこの割合に比例）。中の格子は 3 列（中が 10 個以上なら 4 列）で、1 ページ 12 個、横へめくる。ドラッグで外へ出したら面を閉じてホームのドラッグへ引き継ぐ。表紙は中の先頭 4 つの `ImageBitmap` を縮めて並べる（キャッシュ済みの絵を描くだけ）。
- **理由**: ホームの部品（格子・ドラッグ・ガラス・動き）の使い回しで済む。

## R19. 壁紙の調整（FR-061〜063）

- **決めたこと**: ランチャーで選んだ壁紙は、縮めた絵に設定を変えたとき 1 回だけ `RenderEffect` を掛けて持ち（ガラスの下の絵にも同じだけ効く）、それ以外は OS のウィンドウぼかしで 1 段 3dp（`WALLPAPER_BLUR_STEP`）。ダークのときの暗さは `scrim` の 30% を重ねる。
- **理由**: どちらも許可なしでできる。

## R20. ジェスチャー（FR-064〜067）

- **決めたこと**: `AccessibilityService` を 1 つ宣言し、設定の XML ではイベントを何も購読しない（`accessibilityEventTypes` を空、`canRetrieveWindowContent=false`）。ランチャーが下へのスワイプ（何も無い所で縦に一定以上、アプリ一覧・フォルダ・メニューが閉じているとき）とダブルタップ（何も無い所）を判定し、同じプロセスのサービスに `performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS / GLOBAL_ACTION_LOCK_SCREEN)` を頼む。サービスが動いていない（許可が無い）ときは何もしない。許可を求める直前に、用途・読まない情報の説明と「同意する」「今はしない」を出す（`GestureConsent.kt`。Google Play が、`AccessibilityService` を使うアプリに、アプリの中での説明と同意を求めるため。2026-12-26）。
- **理由**: 公開の方法はこれだけ。画面の中身を読まない設定にして、FR-066 を作りで守る。
- **比べた案**: `StatusBarManager` のリフレクション（憲章 III に反する）、`DevicePolicyManager.lockNow`（端末管理者の有効化が要り、解除に生体認証が使えなくなる）。

## R21. アプリを開く動き（FR-043）

- **分かったこと**: Android 17（AOSP main の `Transition.overrideAnimationOptionsToInfoIfNecessary`、`moveAnimationOptionsToChange`）では、`ActivityOptions` のアイコンから広がる指定（`makeThumbnailScaleUpAnimation`・`makeScaleUpAnimation`）は、アクティビティの変化にだけ付き、新しいタスクの変化には付かない。タスクに付くのは `getOverrideTaskTransition` のとき（`makeCustomTaskAnimation`。`@hide` で `START_TASKS_FROM_RECENTS` が要る）だけ。そのためホームからアプリを開くと、OS の既定の動き（中央から四角）になる（マスターの実機で確認 2026-12-18）。Pixel Launcher はシステムだけが使える遠隔の動き（remote transition）で作っている。
- **決めたこと（案 A、マスター選択）**: ランチャーの画面の中で、押したアイコンを膨らませながら画面の中央（窓が出始める大きさ＝画面の 86%）へ飛ばし、アイコンの地の色の角丸の四角（真ん中にアイコン。起動画面と同じ並び）に変え、進み具合 75% から消して OS の窓に引き継ぐ（`feature/home/LaunchFlight.kt`）。動きは `defaultSpatialSpec()`（Expressive のばね）。アプリは押した瞬間に開く（待たせない）。飛び込む間は、置いた側のアイコンを隠す。ホームの奥行き（`LAUNCH_DEPTH_SCALE`）はそのまま。
- このときは OS にアイコンから広がる指定を渡さない（古い Android で効くと動きが二重になるため）。押した所（`sourceBounds`）は渡す。
- **比べた案**: 案 B（その場で膨らんで消える。つながりが弱い）。アイコンの動きを終えてから開く（待たせる。憲章 I に反する）。
- **要実機**: OS の窓が出始める時刻と大きさに、飛び込む動きの重なりを合わせる（`LAUNCH_FLIGHT_TARGET`・`LAUNCH_FLIGHT_FADE_FROM`）。
- **変更（2026-12-18、試し）**: 飛び先は画面いっぱい、消え始めは 90% にした（86% のうちに窓に覆われ、中央から四角が出るだけに見えた）。速いばねでは心地よさが無かった（マスター指摘）。アイコンはゆったりしたばね（減衰 0.82、硬さ 260。約 400ms）で広げ、アプリは 150ms 遅らせて開く（`LAUNCH_FLIGHT_LEAD_MS`。待たせない決まりの例外、マスター承認）。

## R22. Neo Feed を左端に出す（FR-072。使っていない）

**2026-12-24**: ランチャー自身のフィード（specs/002-original-feed）に置き換え、Neo Feed は選べなくした。つなぐコードと試験だけを残してあるので、下は戻すときの資料。

- **決めたこと**: Neo Feed（`com.saulhdev.neofeed`）の `com.android.launcher3.WINDOW_OVERLAY` のサービスにつなぐ。相手が自分の窓をホームの窓の上に出し、ランチャーは指の位置だけを送る。返事を待つ呼び出しは使わない。
- **理由**: 記事の取得を相手に任せるので `INTERNET` が要らない（憲章 IV）。
- **番号**（Neo Feed 1.9.0・2.0.0 のソースで確認）: 1 始め・2 位置・3 終わり・14 窓の結び付け・16 閉じる。Google の AIDL では 6 が閉じる・16 が状態の知らせなので、閉じるときは 16 と 6 の両方を送る。7・8（onPause・onResume）は今の Neo Feed では閉じる動きになるので送らない。
- **つなぎ**: 切ると相手は窓を片付けないので、オンの間は優先度を上げないつなぎを保ち、ホームが見えている間だけ前面のつなぎを足す。記事を開けるよう `BIND_ALLOW_ACTIVITY_STARTS`（Android 14 以降）を付ける。
- **比べた案**: Google Discover（Google アプリ 17.82 以降、システムアプリか開発用の OS でないとつながらない。2026-12）。右スワイプで選んだアプリを開くだけ（左のページにならない。マスター判断で見送り）。
- **公開の API ではない**: Launcher3 のソースにある取り決めで、リフレクションは使わない。相手の更新でつながらなくなっても、ホームのほかの機能には響かない。
- **要実機**: 引き出す動きの滑らかさ、記事が開くか（Neo Feed に「重ねて表示」の許可が要ることがある）。
- **白い面が出る件**（2026-12-23、マスターの実機とソースで確認）: Neo Feed は `OverlayView.onCreate` で窓の背景を、`overlayTransparency`（初期値 1.0）の濃さで塗る。引き出し始めに窓の濃さを 0 → 1 に切り替えるので、動く板の外まで無地になる。渡す `layout_params` では変えられない（濃さ・大きさは上書きされる）。0% なら透ける。直すなら Neo Feed 側で窓の背景を透明にする（板には別に背景がある）。
