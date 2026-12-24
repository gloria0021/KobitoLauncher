# KobitoLauncher

[English](README.md) | 日本語

KobitoLauncher は Pixel Launcher をモチーフに、Material 3 Expressive と透過効果をふんだんに使い、エレガントさを意識したホームアプリです。通知ドット・ジェスチャー・カレンダー・フィード・非表示のアプリ・バックアップにも対応しています。

https://github.com/user-attachments/assets/fbd3969a-c5bd-4ace-9df3-52eaf9515fdb

## 対応バージョン

- Android 13 以上

## 特徴

### 透過効果

透過効果はガラスとぼかしの 2 種が選択できます。ウィジェットにも適用されます。フォルダもエレガントにしました。

<p>
  <img src="docs/media/settings-translucency.jpg" width="220" alt="見本つきの透過効果の設定">
  <img src="docs/media/widgets.jpg" width="220" alt="時計・天気・ニュースのウィジェットを置いたページ">
  <img src="docs/media/folder-open.jpg" width="220" alt="開いたフォルダ">
</p>

### フォルダをなぞって開く

小さいフォルダは、長押しすると中のアプリが広がります。指はフォルダの上に置いたまま、タッチパッドのように小さく動かして選び、離すとそのアプリが開きます。

### ウィジェットのスタック

同じ大きさのウィジェットは重ねるとスタックできます。上下にスワイプして切り替えが可能。長押しの「スタックを編集」でカードに広げて、並べ替え・削除・ホームへ戻すができます。

<p>
  <img src="docs/media/widget-stack.jpg" width="220" alt="スクロール中のウィジェットのスタック。中のウィジェットがカードになって並ぶ">
  <img src="docs/media/widget-stack-edit.jpg" width="220" alt="スタックの編集。ウィジェットを消すボタンとホームへ戻すボタン">
</p>

### カレンダー

ホームで右へスワイプすると、今日の予定をタイムラインや日ビューで見られます。上下のスワイプでビューを切り替えられ、出すカレンダーはビューごとに選べます。端末に入っている予定を読むだけで、書き換えません。

### フィード
RSSフィードを表示できます。記事保存もOK。
MLKitに対応した端末はローカル翻訳を使って海外記事をご自身の言語に自動翻訳もできます。

https://github.com/user-attachments/assets/31f2e182-20fc-4fe2-875c-0f94394eef45





### アプリのカスタム設定

ラベル名、アイコン画像、スワイプによるアプリ呼び出し、アプリ非表示を個別に編集できます。

<p>
  <img src="docs/media/app-settings.jpg" width="220" alt="アプリ設定。アイコンと名前、上へスワイプで開く、アプリ一覧に表示、アプリ情報">
  <img src="docs/media/app-settings-swipe.jpg" width="220" alt="アイコンを上へスワイプしたときに開くアプリを選ぶ画面">
</p>

### アプリ一覧のピン留め

よく使うアプリをアプリ一覧の先頭に固定できます。

<p>
  <img src="docs/media/drawer-pins.jpg" width="220" alt="アプリ一覧。ピン留めしたアプリが先頭の棚に並ぶ">
</p>

### バブル

アプリを長押しして「バブル」を押すと、そのアプリを小窓で開けます。ほかのアプリを使いながら、画面の上に浮かべておけます。

<p>
  <img src="docs/media/app-menu.jpg" width="220" alt="ショートカット・バブル・アプリ設定のあるアプリの長押しのメニュー">
  <img src="docs/media/bubble.jpg" width="220" alt="小窓で開いた地図アプリと、上に並んだバブル">
</p>

## 権限

権限が要るのは使う機能の分だけです。通知の中身は読みません。

| 権限 | 使う機能 |
| --- | --- |
| 通知へのアクセス | 通知ドット |
| ユーザー補助 | ジェスチャー |
| 通知 | バブル |
| カレンダー（読み取りだけ） | カレンダー |
| インターネット | フィード（設定で接続を許可したときだけ） |

## ライセンス

KobitoLauncher は [MIT ライセンス](LICENSE) で公開しています。アイコンは [Hugeicons](https://hugeicons.com/)（MIT）です。同梱したライブラリのライセンスは、アプリの中（設定 → オープンソースのライセンス）で読めます。

## プライバシー

KobitoLauncher は情報を集めません。通信するのは、設定で許可したフィードのためだけです。詳しくは [プライバシーポリシー](docs/privacy-policy.md) を見てください。
