# Implementation Plan: オリジナルのフィード

**Branch**: `002-original-feed` | **Date**: 2026-12-23 | **Spec**: [spec.md](./spec.md)

## 方針

ランチャーの中に作る。ライブラリは足さない（XML は端末の読み取り、通信は `HttpURLConnection`、画像は `ImageDecoder`、形の変化は Material 3）。

## Constitution Check（3.0.0）

| 原則 | 適合 |
|---|---|
| I 即応 | フィードの用意はホームが落ち着いてから。手元の記事を先に出し、更新は後ろで行う。毎フレームの値は `graphicsLayer` で読む |
| IV 秘密 | 許可するまで接続を作らない。接続を作る所は `FeedNet` の 1 つ。Cookie・番号・読んだ記事を送らない。許可はバックアップに入れない |
| V 電池 | 開いたとき・引いたときだけ通信。裏の定期更新なし。画像は 1080px までに縮めて持つ |
| VI 簡潔 | 依存を足さない。好みの推測・通知・アカウントは作らない |

権限: `INTERNET`（登録したサイトの記事）、`ACCESS_NETWORK_STATE`（圏外と「画像は Wi-Fi のときだけ」）。

## 構成

| 場所 | 役割 |
|---|---|
| `core/feed/FeedNet.kt` | 通信の門。許可・https・転送・大きさの上限 |
| `core/feed/FeedParser.kt`・`FeedText.kt`・`Opml.kt` | RSS 2.0・1.0・Atom、ページの頭、日時・場所・文、サイトの一覧 |
| `core/feed/FeedPictures.kt` | 画像の縮小・保存・見出しだけの画像と 1 色の画像の見分け |
| `core/feed/FeedOrder.kt` | 7 日分・重複・ミュート・混ぜ方・カードの形 |
| `core/feed/FeedRepository.kt` | 更新・画像の用意・保存（`files/feed.json`）・サイト探し・許可 |
| `core/feed/FeedCatalog.kt` | おすすめ（25 サイト。2026-12-23 に全部読めることを確かめた） |
| `feature/feed/*` | 面・カード・記事・始め方。`OriginalFeed` は開き具合 |
| `feature/settings/FeedSettings.kt` | サイト・追加・ミュート・取り込み |

`FeedSurface` を、オリジナルと Neo Feed の共通の口にする。設定は `LauncherSettings`（`feedSites` など）、許可は `LauncherStore.feedConsent`。

## 決めたこと

- **画像の用意が済んでから一覧に出す**: 読んでいる途中でカードの形が変わらない。10 件ずつ、6 秒で打ち切って文字のカードにする
- **見出しだけの画像**: 同じサイトの画像 3 枚以上で、縁の差が 12 未満・中身は違う・縁が 1 色でない、が過半なら使わない
- **フィードは初めの 60 件で読むのをやめる**: OpenAI は 1,490 件（0.9MB）を配る
