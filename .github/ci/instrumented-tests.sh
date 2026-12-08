#!/usr/bin/env bash
# エミュレーターに debug 版と計測テストの APK を入れ、計測テストを組に分けて動かす。
# 1回にまとめるとテストのプロセスのメモリが足りなくなるので、組ごとに別のプロセスで動かす。
# am instrument は失敗しても終了コードが 0 なので、出力の「OK (n tests)」で判定する。
set -uo pipefail

PKG=io.github.ajichama.citrusbrowser
RUNNER=$PKG.debug.test/androidx.test.runner.AndroidJUnitRunner
OUT=build/instrumented
mkdir -p "$OUT"

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# 入れた直後の初回の起動は設定を書くので、テストの前に一度起動して済ませておく（設定が変わらないことを確かめるテストがある）。
# force-stop は「利用者が止めた」扱いになるので、ホームへ戻してから止める。
adb shell monkey -p "$PKG.debug" -c android.intent.category.LAUNCHER 1 > /dev/null
sleep 20
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell am kill "$PKG.debug"

# 初めて全画面にしたときに OS が出す操作の案内（画面の上を覆う）を、確認済みにしておく。
adb shell settings put secure immersive_mode_confirmations confirmed

# 組の名前と、カンマ区切りのテストのクラス（パッケージ名は省く）。
TEST_GROUPS=(
  "起動とタブと設定:BrowserTabSmokeTest,SettingsScreensSmokeTest,WebViewEngineNavigationIntegrationTest,PerTabSettingsAfterPreferencesTest,PageInitiatedNavigationTest"
  "スクリーンショット:ScreenshotSettingTest"
  "全画面とスピードダイヤルとタブの色:FullscreenCutoutInsetsTest,SpeedDialScreenLinkTest,TabColorsAfterRestartTest"
  "アイコンの色と公開の API:ImageTintLayoutsTest,PublicApiReplacementTest"
  # ほかのテストの残りものを数えないよう、新しいプロセスで単独に動かす。
  "画面の作り直しでのメモリ:ActivityLeakAfterRecreateTest"
  "広告ブロックの除外ページ:AllowedPageElementHideTest"
  # 共有の DB の部品を最初に作る操作を確かめるので、ほかのテストが先に作らないよう単独で動かす。
  "除外ページの追加でのメモリ:AdBlockListDialogLeakTest"
  "プライベートタブの痕跡:PrivateTabTracesTest"
)

failed=0
index=0

# 1つの組を動かし、出力の「OK (n tests)」で判定する。引数は、組の名前、ランナー、am instrument に渡す追加の引数。
run_group() {
  local name=$1 runner=$2
  shift 2
  index=$((index + 1))
  local log="$OUT/group-$index.txt"
  echo "::group::$name"
  adb shell am instrument -w "$@" "$runner" 2>&1 | tee "$log"
  echo "::endgroup::"
  if grep -q '^OK (' "$log" && ! grep -q 'FAILURES!!!' "$log"; then
    echo "通過: $name ($(grep '^OK (' "$log"))"
  else
    echo "::error::計測テストの失敗: $name"
    failed=1
  fi
}

for group in "${TEST_GROUPS[@]}"; do
  IFS=, read -ra names <<< "${group#*:}"
  classes=$(printf "$PKG.%s," "${names[@]}")
  run_group "${group%%:*}" "$RUNNER" -e class "${classes%,}"
done

# ツールバーの設定の組み合わせの試験。画面を何度も作り直してメモリを使うので、
# 端末の状態（切り欠きの有無×ナビゲーションの種類）と画面の向きの組（0〜7）ごとに、別のプロセスで動かす。
for part in 0 1 2 3 4 5 6 7; do
  run_group "ツールバーの設定の組み合わせ（組 $part）" "$RUNNER" -e class "$PKG.ToolbarLayoutMatrixTest" -e matrixPart "$part"
done

# 広告ブロックのモジュールの計測テスト。モジュールだけのテストの APK で、そのモジュールのテストを全部動かす。
adb install -r module/adblock/build/outputs/apk/androidTest/debug/adblock-debug-androidTest.apk
run_group "広告ブロック（モジュール）" "$PKG.adblock.test/androidx.test.runner.AndroidJUnitRunner"

# 失敗したときの調べ物のために、端末のログを残す。
# 組み合わせの試験が残した、成り立たなかった組み合わせの画面も取り出す。
if [ "$failed" -ne 0 ]; then
  adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  adb pull "/sdcard/Android/data/$PKG.debug/files/toolbar-matrix" "$OUT/" > /dev/null 2>&1 || true
fi
exit "$failed"
