# Implementation Plan: オリジナルのフィード

**Branch**: `002-original-feed` | **Date**: 2026-12-23（2026-12-24 改訂） | **Spec**: [spec.md](./spec.md)

## 方針

ランチャーの中に作る。XML は端末の読み取り、通信は `HttpURLConnection`、画像は `ImageDecoder`、形の変化は Material 3 で、ライブラリを足さない。
例外は翻訳だけで、端末の中の AI を呼ぶ公開の手段が ML Kit の Prompt API（`genai-prompt`）しか無いため足す（2026-12-24）。

## Constitution Check（3.2.0）

| 原則 | 適合 |
|---|---|
| I 即応 | フィードの用意はホームが落ち着いてから。手元の記事を先に出し、更新は後ろで行う。毎フレームの値は `graphicsLayer` で読む |
| IV 秘密 | 許可するまで接続を作らない。接続を作る所は `FeedNet` の 1 つ。Cookie・番号・読んだ記事を送らない。許可はバックアップに入れない。翻訳は端末の中の AI で行い、文を外へ出さない。ML Kit が統計を送る部品はマニフェストで外す |
| V 電池 | 開いたとき・引いたときだけ通信。裏の定期更新なし。画像は 1080px までに縮めて持つ。翻訳はフィードが開ききっている間だけ |
| VI 簡潔 | 依存は翻訳の 1 つだけ。好みの推測・通知・アカウントは作らない |

権限: `INTERNET`（登録したサイトの記事）、`ACCESS_NETWORK_STATE`（圏外の見分け）、AICore につなぐ権限（翻訳。ML Kit が足す）。

## 構成

| 場所 | 役割 |
|---|---|
| `core/feed/FeedNet.kt` | 通信の門。許可・https・転送・大きさの上限 |
| `core/feed/FeedParser.kt`・`FeedText.kt`・`Opml.kt` | RSS 2.0・1.0・Atom、ページの頭、日時・場所・文、サイトの一覧 |
| `core/feed/FeedPictures.kt` | 画像の縮小・保存・見出しだけの画像と 1 色の画像の見分け。置き場所は `cache/feed`、保存した記事の画像だけ `files/feed-saved`（`arrange`） |
| `core/feed/KeptFile.kt` | 記事と訳のファイルの読み書き（1 つずつ書き、書けなければ前の中身を残す） |
| `feature/feed/FeedWork.kt` | 通信と翻訳を、面が開いていてホームが前にある間だけ動かす |
| `core/feed/FeedOrder.kt` | 7 日分・重複・ミュート・混ぜ方・カードの形 |
| `core/feed/FeedTranslator.kt`・`core/ai/LocalModel.kt` | 翻訳（言語の見分け・訳の保存 `files/feed-words.json`・モデルの取得）と、端末の中の AI の口 |
| `core/feed/FeedRepository.kt` | 更新・画像の用意・保存（`files/feed.json`）・サイト探し・許可 |
| `core/feed/FeedCatalog.kt` | おすすめ（29 サイト。2026-12-24 に全部読めることを確かめた）と、「フィードを表示」をオンにしたときに登録する、はじめのサイト |
| `feature/feed/*` | 面・カード・記事・始め方。`OriginalFeed` は開き具合、`FeedStage`・`FeedWave` は演出、`FeedSources` は下のピル、`FeedFold` は読んだ記事が消える・戻る動き、`FeedDone` は読みきったときの絵（星の子は `core/designsystem/StarKid.kt`）、`TranslatingText` は訳の演出 |
| `feature/settings/FeedSettings.kt` | サイト・追加・ミュート・取り込み・モデルの取得のカード |

`FeedSurface` を、オリジナルと Neo Feed の共通の口にする（Neo Feed は `LauncherSettings.neoFeedOffered` で止めてあり、設定からは選べない。2026-12-24）。設定は `LauncherSettings`（`feedSites` など）、許可は `LauncherStore.feedConsent`。

## 決めたこと

- **文字を先に出し、画像は届いた順に**（2026-12-24 改訂。以前は用意が済むまで記事ごと出さず、6 秒で打ち切った）: 1 件 25 秒で打ち切る。続きの 10 件は画像を待たずに足し、画像は見えている所とその少し先だけを取る（待ち列は 1 つで、枠が空くたびに今見えている所から選ぶ）。カードの形は出したときに決めて覚え（`FeedOrder.kinds` の `kept`）、画像の結果で変えない。見出しだけの画像かは同じサイトの 3 枚で見分けるので、3 枚そろうか、そのサイトの分が全部済むまでは待つ
- **演出は 1 つの値から**: 引いた割合と指の高さだけで形を決める。標準は高さごとの遅れをばねで追いかけ（`FeedWave`）、カードもホームの物も同じ高さなら同じ値を読む
- **サイトごとの並びは先に全部作る**: なぞると次々に切り替わるので、切り替えの瞬間に計算しない
- **読んだ記事は、並びを作った後に抜く**: 並び（混ぜ方・重複の見分け）は読んだかで変えない。消える途中の記事は縮みきるまで一覧に残し（`FeedFolds.ids`）、場所の高さとカードの大きさを別々のばねで動かす。行き過ぎた分は、下の記事をずらして見せる。動かすのは見えている記事だけで、画面の外のものはそのまま抜く
- **並びと画像を分ける**: 並びは記事の id だけで作り、画像が届いても作り直さない（`FeedOrder.sameOrder`）
- **モデルの選び方**: 試験版 → 安定版 → 版を指定しない既定の順に、すぐ使えるものを取る（Gerbil と同じ）
- **見出しだけの画像**: 同じサイトの画像 3 枚以上で、縁の差が 12 未満・中身は違う・縁が 1 色でない、が過半なら使わない
- **フィードは初めの 60 件で読むのをやめる**: OpenAI は 1,490 件（0.9MB）を配る
