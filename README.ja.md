# KobitoLauncher

[English](README.md) | 日本語

KobitoLauncher は Pixel Launcher をモチーフに、Material 3 Expressive と透過効果をふんだんに使い、エレガントさを意識したホームアプリです。通知ドット・ジェスチャー・非表示のアプリ・バックアップにも対応しています。

<p>
  <img src="docs/media/home.jpg" width="220" alt="フォルダ・ドック・検索欄のあるホーム画面">
  <img src="docs/media/home-theme-warm.jpg" width="220" alt="別の壁紙とテーマの色にしたホーム画面">
  <img src="docs/media/settings.jpg" width="220" alt="ランチャーの設定">
</p>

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

### ウィジェットのスタック

同じ大きさのウィジェットは重ねるとスタックできます。上下にスワイプして切り替えが可能。長押しの「スタックを編集」でカードに広げて、並べ替え・削除・ホームへ戻すができます。

<p>
  <img src="docs/media/widget-stack.jpg" width="220" alt="スクロール中のウィジェットのスタック。中のウィジェットがカードになって並ぶ">
  <img src="docs/media/widget-stack-edit.jpg" width="220" alt="スタックの編集。ウィジェットを消すボタンとホームへ戻すボタン">
</p>

### アプリのカスタム設定

ラベル名、アイコン画像、スワイプによるアプリ呼び出し、アプリ非表示を個別に編集できます。

<p>
  <img src="docs/media/app-settings.jpg" width="220" alt="アプリ設定。アイコンと名前、上へスワイプで開く、アプリ一覧に表示、アプリ情報">
  <img src="docs/media/app-settings-swipe.jpg" width="220" alt="アイコンを上へスワイプしたときに開くアプリを選ぶ画面">
</p>

### バブル

アプリを長押しして「バブル」を押すと、そのアプリを小窓で開けます。ほかのアプリを使いながら、画面の上に浮かべておけます。

<p>
  <img src="docs/media/app-menu.jpg" width="220" alt="ショートカット・バブル・アプリ設定のあるアプリの長押しのメニュー">
  <img src="docs/media/bubble.jpg" width="220" alt="小窓で開いた地図アプリと、上に並んだバブル">
</p>

## 権限

権限が要るのは使う機能の分だけです。インターネットの権限は持たず、通知の中身も読みません。

| 権限 | 使う機能 |
| --- | --- |
| 通知へのアクセス | 通知ドット |
| ユーザー補助 | ジェスチャー |
| 通知 | バブル |

## ライセンス

KobitoLauncher は [MIT ライセンス](LICENSE) で公開しています。アイコンは [Hugeicons](https://hugeicons.com/)（MIT）です。同梱したライブラリのライセンスは、アプリの中（設定 → オープンソースのライセンス）で読めます。

## プライバシー

KobitoLauncher は情報を集めず、通信もしません。詳しくは [プライバシーポリシー](docs/privacy-policy.md) を見てください。
