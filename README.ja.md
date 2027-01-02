# KobitoLauncher

[English](README.md) | 日本語

KobitoLauncher は Pixel Launcher をモチーフに、Material 3 Expressive と透過効果をふんだんに使い、エレガントさを意識したホームアプリです。通知ドット・ジェスチャー・カレンダー・フィード・非表示のアプリ・バックアップにも対応しています。

<table align="left">
<tr>
<td>

https://github.com/user-attachments/assets/fbd3969a-c5bd-4ace-9df3-52eaf9515fdb

</td>
</tr>
</table>

<table align="left">
<tr>
<td>

## インストール

### Play ストア

<a href="https://play.google.com/store/apps/details?id=jp.miyavi.android.kobitolauncher"><img src="docs/store/play-card.ja.png" width="440" alt="KobitoLauncher｜最新デザインのホームアプリ（Google Play）"></a>

### GitHub

[最新リリースをダウンロード](https://github.com/gloria0021/KobitoLauncher/releases/latest)

</td>
</tr>
</table>

<br clear="all">

## 対応バージョン

- Android 13 以上

## 特徴

### 透過効果

透過効果はガラスとぼかしの 2 種が選択できます。ウィジェットにも適用されます。フォルダもエレガントにしました。

<p>
  <img src="docs/media/home.jpg" width="220" alt="天気と時計のウィジェット・フォルダ・ドックのあるホーム画面">
  <img src="docs/media/home-theme-warm.jpg" width="220" alt="壁紙とテーマの色を変えたホーム画面">
  <img src="docs/media/folder-open.jpg" width="220" alt="開いたフォルダ">
    <img src="docs/media/settings-translucency.jpg" width="220" alt="見本つきの透過効果の設定">
</p>

### フォルダをなぞって開く

フォルダを長押しするとそのままジェスチャーでアプリが選択できます。

https://github.com/user-attachments/assets/9d43f3fe-e24c-4bf4-964a-eaba4a35d67d

### ウィジェットのスタック

同じ大きさのウィジェットは重ねるとスタックできます。上下にスワイプして切り替えが可能。長押しの「スタックを編集」でカードに広げて、並べ替え・削除・ホームへ戻すができます。

<p>
  <img src="docs/media/widget-stack.jpg" width="220" alt="スクロール中のウィジェットのスタック。中のウィジェットがカードになって並ぶ">
  <img src="docs/media/widget-stack-edit.jpg" width="220" alt="スタックの編集。ウィジェットを消すボタンとホームへ戻すボタン">
</p>

### カレンダー

ホームで右へスワイプすると今日の予定をタイムラインや日ビューで表示。ビューは複数登録できるので個人、仕事、家族など使い分けることができます。

<p>
  <img src="docs/media/calendar.jpg" width="220" alt="今日の予定と空き時間が並ぶカレンダーのタイムライン">
  <img src="docs/media/calendar-day.jpg" width="220" alt="予定が時間の帯で並ぶカレンダーの日ビュー">
</p>

### フィード
RSSフィードを表示できます。記事保存もOK。
MLKitに対応した端末はローカル翻訳を使って海外記事をご自身の言語に自動翻訳もできます。

| フィード | ローカル翻訳 |
| --- | --- |
| https://github.com/user-attachments/assets/31f2e182-20fc-4fe2-875c-0f94394eef45 | https://github.com/user-attachments/assets/a7794c14-852b-4e73-acd9-d4d3a56bb8a3 |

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

### バブルと画面分割

アプリを長押しして「バブル」を押すと、そのアプリを小窓で開けます。ほかのアプリを使いながら、画面の上に浮かべておけます。

「画面分割」を押すと、もう半分に並べるアプリを選べます（分割に対応していないアプリもあります）。ホームでもアプリ一覧でも同じ操作です。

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
| インターネット | フィード（はじめての起動の画面か設定で、使うと選んだときだけ） |

## ライセンス

KobitoLauncher は [MIT ライセンス](LICENSE) で公開しています。アイコンは [Hugeicons](https://hugeicons.com/)（MIT）です。同梱したライブラリのライセンスは、アプリの中（設定 → オープンソースのライセンス）で読めます。

## プライバシー

KobitoLauncher は情報を集めません。通信するのは、使うと選んだフィードのためだけです。詳しくは [プライバシーポリシー](docs/privacy-policy.md) を見てください。
