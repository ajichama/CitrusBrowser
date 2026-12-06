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
fi
exit "$failed"
