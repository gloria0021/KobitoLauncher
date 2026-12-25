#!/usr/bin/env bash
# リリースを 1 回で行う: 版を上げる → 確認一式 → コミットとタグ → 署名した APK と App Bundle → Push と GitHub Release。
# レポジトリはそのまま公開（OSS、MIT）する。プライバシーポリシーはこのレポジトリの docs/privacy-policy.md を指す。
# APK は GitHub Release に載せる（Play を使わない人向け）。AAB は手元に残し、Play Console でアップロードして公開する。
# SumahoClaw の scripts/release.sh と同じ流れ。
#
#   scripts/release.sh 1.0.0              # 外に出す前（Push の前）に一度確かめる
#   scripts/release.sh 1.0.0 --yes        # 確かめずに最後まで進める
#   scripts/release.sh 1.0.0 --no-tests    # 試験を省き、lint だけにする（マスターが認めた版だけ）
#   scripts/release.sh 1.0.0 --skip=FeedScreenTest,FolderSlideScreenTest   # 直前に済ませた重い試験を除く（マスターが認めた版だけ）
#
# 署名の鍵（アップロード鍵）は ~/.gradle/gradle.properties の KOBITO_* から読む（レポジトリには置かない）:
#   KOBITO_STORE_FILE=/path/to/kobito-upload.jks
#   KOBITO_STORE_PASSWORD=...  KOBITO_KEY_ALIAS=...  KOBITO_KEY_PASSWORD=...
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

VERSION=${1:?版を指定してください（例: scripts/release.sh 1.0.0）}
shift
YES=false
SKIP=
TESTS=true
for arg in "$@"; do
  case $arg in
    --yes) YES=true ;;
    --no-tests) TESTS=false ;;
    --skip=*) SKIP=${arg#--skip=} ;;
    *) echo "知らない指定です: $arg" >&2; exit 1 ;;
  esac
done

OUT=${KOBITO_RELEASE_DIR:-$HOME/Dev/Android/Release/kobitolauncher}
GRADLE_FILE=app/build.gradle.kts

step() { printf '\n== %s\n' "$1"; }
fail() { echo "止めました: $1" >&2; exit 1; }

# --- 始める前の確認（ここで止まれば何も変わらない）
[[ $VERSION =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail "版は 1.0.0 の形で指定してください"
[ "$(git branch --show-current)" = main ] || fail "main ブランチで実行してください"
[ -z "$(git status --porcelain)" ] || fail "未コミットの変更があります"
git rev-parse -q --verify "refs/tags/v$VERSION" >/dev/null && fail "タグ v$VERSION はもうあります"
grep -q '^KOBITO_STORE_FILE=' "$HOME/.gradle/gradle.properties" 2>/dev/null || fail "署名の設定（~/.gradle/gradle.properties の KOBITO_*）がありません"
command -v gh >/dev/null && gh auth status >/dev/null 2>&1 || fail "GitHub Release に使う gh がないか、ログインしていません（gh auth login）"
gh release view "v$VERSION" >/dev/null 2>&1 && fail "GitHub Release v$VERSION はもうあります"
SDK=$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null)
APKSIGNER=$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)apksigner
[ -x "$APKSIGNER" ] || fail "APK の署名を確かめる apksigner がありません（local.properties の sdk.dir を確かめてください）"
# Release のビルドを重ねると出力を取り合うので、ほかに動いていたら始めない
pgrep -f '^java .*gradle-wrapper\.jar .*(assemble|bundle)Release' >/dev/null && fail "ほかの Release ビルドが動いています"

step "版を $VERSION にする"
CODE=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$GRADLE_FILE")
sed -i "s/versionCode = $CODE/versionCode = $((CODE + 1))/; s/versionName = \"[^\"]*\"/versionName = \"$VERSION\"/" "$GRADLE_FILE"
grep -E 'versionCode|versionName' "$GRADLE_FILE"

step "確認一式（Release の lint・テスト）"
[ -z "$SKIP" ] || echo "除く試験: $SKIP"
$TESTS || echo "試験は省く（--no-tests）"
./gradlew :app:lintRelease $($TESTS && echo :app:testDebugUnitTest) ${SKIP:+-PskipTests="$SKIP"} -q \
  || { git checkout -- "$GRADLE_FILE"; fail "確認一式が通りませんでした（版は元に戻しました）"; }

step "コミットとタグ v$VERSION"
git commit -q -am "Release $VERSION"
git tag "v$VERSION"

step "署名した APK と App Bundle を作る"
# 同じビルドで両方を作る（難読化の対応表も共通）
./gradlew :app:assembleRelease :app:bundleRelease -q
# Baseline Profile にランチャー自身のコードが入っていること。1.0.5 まではライブラリの分だけで、入れた直後の引っかかりに効いていなかった
# （作り方: ./gradlew :app:generateBaselineProfile。端末が要る）
PROFILE=app/build/intermediates/merged_art_profile/release/mergeReleaseArtProfile/baseline-prof.txt
OWN=$(grep -c 'jp/miyavi/android/kobitolauncher' "$PROFILE" 2>/dev/null || true)
[ "${OWN:-0}" -gt 0 ] || fail "Baseline Profile にランチャーのコードが入っていません（./gradlew :app:generateBaselineProfile で作ってコミットしてください）"
mkdir -p "$OUT"
APK=$OUT/kobitolauncher-$VERSION.apk
AAB=$OUT/kobitolauncher-$VERSION.aab
cp app/build/outputs/apk/release/app-release.apk "$APK"
cp app/build/outputs/bundle/release/app-release.aab "$AAB"
# 難読化の対応表は Play Console に登録する（異常終了の解析用）
cp app/build/outputs/mapping/release/mapping.txt "$OUT/mapping-$VERSION.txt"
# 権限が、決めたものだけであることを確かめる（憲章 IV。INTERNET はフィードのため。知らない権限が依存関係から混ざったら止める）
# （grep -q は途中で読むのをやめ、pipefail で見落とすので、出力を受け取ってから数える）
PERMS=$("$(dirname "$APKSIGNER")/aapt2" dump permissions "$APK")
ALLOWED='SET_WALLPAPER|POST_NOTIFICATIONS|REQUEST_DELETE_PACKAGES|INTERNET|ACCESS_NETWORK_STATE|READ_CALENDAR'
EXTRA=$(grep "uses-permission" <<<"$PERMS" | grep -vE "android\.permission\.($ALLOWED)'|com\.google\.android\.apps\.aicore\.service\.BIND_SERVICE'|DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" || true)
[ -z "$EXTRA" ] || fail "APK に決めていない権限が入っています: $EXTRA"
# 接続を作る所は 1 つだけ（core/feed/FeedNet.kt）
OTHERS=$(grep -rlE 'openConnection|java\.net\.Socket|OkHttp|HttpClient' app/src/main/kotlin | grep -v 'core/feed/FeedNet.kt' || true)
[ -z "$OTHERS" ] || fail "FeedNet.kt のほかで通信しています: $OTHERS"
# デバッグ用の鍵で署名していないこと（アップロード鍵で署名した）
CERTS=$("$APKSIGNER" verify --print-certs "$APK") || fail "APK が署名されていません"
[ "$(grep -ci 'CN=Android Debug' <<<"$CERTS")" = 0 ] || fail "APK がデバッグ用の鍵で署名されています"
keytool -J-Duser.language=en -J-Duser.country=US -printcert -jarfile "$AAB" | grep -m1 'Owner:' || fail "AAB が署名されていません"
echo "APK（GitHub Release 用）: $APK"
echo "AAB（Google Play 用）: $AAB"
echo "難読化の対応表: $OUT/mapping-$VERSION.txt"

if ! $YES; then
  printf '\nここから外に出します（レポジトリへ Push し、GitHub Release に APK を載せる）。続けますか？ [y/N] '
  read -r answer
  [ "$answer" = y ] || { echo "ここで止めました。コミットとタグは手元に残っています。"; exit 0; }
fi

step "Push"
git push origin main "v$VERSION"

step "GitHub Release に APK を載せる"
gh release create "v$VERSION" "$APK" --title "KobitoLauncher $VERSION" --generate-notes --verify-tag \
  || fail "GitHub Release を作れませんでした（Push は済んでいます。gh release create v$VERSION $APK --generate-notes で作り直せます）"

step "完了: KobitoLauncher $VERSION"
echo "次: Play Console で $AAB をアップロードし、mapping-$VERSION.txt を登録して、新機能の文を添える"
