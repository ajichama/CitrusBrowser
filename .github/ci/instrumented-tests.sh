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

# 組の名前と、カンマ区切りのテストのクラス（パッケージ名は省く）。
TEST_GROUPS=(
  "起動とタブと設定:BrowserTabSmokeTest,SettingsScreensSmokeTest,WebViewEngineNavigationIntegrationTest,PerTabSettingsAfterPreferencesTest"
  "スクリーンショット:ScreenshotSettingTest"
  "全画面とスピードダイヤルとタブの色:FullscreenCutoutInsetsTest,SpeedDialScreenLinkTest,TabColorsAfterRestartTest"
  "アイコンの色と公開の API:ImageTintLayoutsTest,PublicApiReplacementTest"
)

failed=0
index=0
for group in "${TEST_GROUPS[@]}"; do
  index=$((index + 1))
  name=${group%%:*}
  IFS=, read -ra names <<< "${group#*:}"
  classes=$(printf "$PKG.%s," "${names[@]}")
  classes=${classes%,}
  log="$OUT/group-$index.txt"
  echo "::group::$name"
  adb shell am instrument -w -e class "$classes" "$RUNNER" 2>&1 | tee "$log"
  echo "::endgroup::"
  if grep -q '^OK (' "$log" && ! grep -q 'FAILURES!!!' "$log"; then
    echo "通過: $name ($(grep '^OK (' "$log"))"
  else
    echo "::error::計測テストの失敗: $name"
    failed=1
  fi
done

# 失敗したときの調べ物のために、端末のログを残す。
if [ "$failed" -ne 0 ]; then
  adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  # 調べ物用（一時）: 全画面と切り欠きのテストが保存した画面を取り出す。
  adb pull /data/local/tmp/ "$OUT/tmp" > /dev/null 2>&1 || true
  for f in $(adb shell run-as "$PKG.debug" ls files/diagnostics 2>/dev/null); do
    adb exec-out run-as "$PKG.debug" cat "files/diagnostics/$f" > "$OUT/$f" || true
  done
fi
exit "$failed"
