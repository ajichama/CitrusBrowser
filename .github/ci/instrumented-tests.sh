#!/usr/bin/env bash
# エミュレーターに debug 版と計測テストの APK を入れ、計測テストを組に分けて動かす。
# 1回にまとめるとテストのプロセスのメモリが足りなくなるので、組ごとに別のプロセスで動かす。
# am instrument は失敗しても終了コードが 0 なので、テストごとの結果（-r の出力）と、最後の「OK (n tests)」で判定する。
set -uo pipefail

PKG=io.github.ajichama.citrusbrowser
RUNNER=$PKG.debug.test/androidx.test.runner.AndroidJUnitRunner
OUT=build/instrumented
mkdir -p "$OUT"

# APK を入れられなければ、前に入っていたものや何も無い状態で動かさないよう、ここで止める。
install_apk() {
  if ! adb install -r "$1"; then
    echo "::error::APK を入れられませんでした: $1"
    exit 1
  fi
}

install_apk app/build/outputs/apk/debug/app-debug.apk
install_apk app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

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
  "起動とタブと設定:BrowserTabSmokeTest,SettingsScreensSmokeTest,WebViewEngineNavigationIntegrationTest,PerTabSettingsAfterPreferencesTest,ActionTogglesAfterSettingsTest,PageInitiatedNavigationTest,BrowsingRecordsTest,BackForwardStateTest"
  "ページの開き方とユーザースクリプトと「戻る」のキー:UserScriptOpeningTest,RestoredTabRequestTest,BackKeyTest"
  "スクリーンショット:ScreenshotSettingTest"
  # 終わりに画面の切り欠きの模擬を外すと、その反映（アプリの資源の更新と画面の作り直し）が遅れて届き、
  # 同じプロセスで次に動くテストの最中に画面が作り直されることがあるので、FullscreenCutoutInsetsTest は組の最後に置く。
  "「Webバー」と引っ張って更新と全画面と画面の切り欠き:WebToolbarScrollTest,PullToRefreshSwipeTest,FullscreenBarsTest,FullscreenCutoutInsetsTest"
  "スピードダイヤルとタブの色と更新の後のタブと固定したタブと検索と選んだ文字の検索と操作を選ぶ画面:SpeedDialScreenLinkTest,TabColorsAfterRestartTest,TabSwitchesAfterRestartTest,ReplayedIntentTest,PinnedTabsAfterExitTest,SearchFromSearchBoxTest,SelectionWebSearchTest,ActionActivityDuplicateTest"
  "アイコンの色と公開の API とライセンスの画面と文字の処理のアプリと URL 欄の枠とタブの題とページの背景とダウンロードの再開と名前:ImageTintLayoutsTest,BookmarkFolderListColorsTest,DownloadListScreenTest,PublicApiReplacementTest,LicensesInsetsTest,TextProcessingAppsVisibleTest,UrlBoxSettingTest,TabTitleEllipsisTest,PrivateTabMarkTest,PageBackgroundContrastTest,DownloadResumeTest,DownloadNameTest"
  "ページの開き方と広告ブロックとリソース割り込み:AdBlockOpeningTest,ResourceBlockTest"
  "広告ブロックの購読と設定の画面:AbpHttpSubscriptionIntegrationTest,AbpUpdateIntegrationTest,AbpUpdateProgressScreenTest,AdBlockSettingsRoutingTest,AdBlockImportScreenTest"
  # ほかのテストの残りものを数えないよう、新しいプロセスで単独に動かす。
  "画面の作り直しでのメモリ:ActivityLeakAfterRecreateTest"
  "広告ブロックの除外ページとフィルタの読み直しと設定の画面と一覧のボタン:AllowedPageElementHideTest,AdBlockFilterReloadTest,AdBlockReloadOrderTest,AdBlockScreenTest,ListFabOverlapTest"
  # 共有の DB の部品を最初に作る操作を確かめるので、ほかのテストが先に作らないよう単独で動かす。
  "除外ページの追加でのメモリ:AdBlockListDialogLeakTest"
  "プライベートタブの痕跡とプライベートモード:PrivateTabTracesTest,PrivateModeStateTest"
  # 起動して最初のページを確かめるので、ほかのテストが先にプロキシを当てないよう単独で動かす。
  "プロキシ:ProxyTest"
  "他のアプリで開く:OpenWithOtherAppTest"
)

failed=0
index=0

# 1つの組を動かして判定する。引数は、組の名前、ランナー、am instrument に渡す追加の引数。
# -r でテストごとの結果の番号（0 は通過、-2 は失敗、-3 は @Ignore、-4 は assume で飛ばした）を出し、
# 「OK (n tests)」があっても、1件も動いていない組と、飛ばしたテストのある組は失敗にする
# （CI のエミュレーターの条件は決まっているので、飛ばしたテストは確かめていないのと同じになる）。
run_group() {
  local name=$1 runner=$2
  shift 2
  index=$((index + 1))
  local log="$OUT/group-$index.txt"
  echo "::group::$name"
  adb shell am instrument -w -r "$@" "$runner" 2>&1 | tr -d '\r' | tee "$log"
  echo "::endgroup::"
  local passed failures skipped
  passed=$(grep -c '^INSTRUMENTATION_STATUS_CODE: 0$' "$log")
  failures=$(grep -cE '^INSTRUMENTATION_STATUS_CODE: -(1|2)$' "$log")
  skipped=$(grep -cE '^INSTRUMENTATION_STATUS_CODE: -(3|4)$' "$log")
  if ! grep -q '^OK (' "$log" || grep -q 'FAILURES!!!' "$log" || [ "$failures" -ne 0 ]; then
    echo "::error::計測テストの失敗: $name（通過 $passed 件、失敗 $failures 件）"
    failed=1
  elif [ "$skipped" -ne 0 ]; then
    echo "::error::飛ばした計測テストがあります: $name（通過 $passed 件、飛ばした $skipped 件）"
    awk '/^INSTRUMENTATION_STATUS: class=/ { c = substr($0, 31) } /^INSTRUMENTATION_STATUS: test=/ { t = substr($0, 30) } /^INSTRUMENTATION_STATUS_CODE: -[34]$/ { print "  飛ばした: " c "#" t }' "$log"
    failed=1
  elif [ "$passed" -eq 0 ]; then
    echo "::error::計測テストが1件も動いていません: $name"
    failed=1
  else
    echo "通過: $name（$passed 件）"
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
install_apk module/adblock/build/outputs/apk/androidTest/debug/adblock-debug-androidTest.apk
run_group "広告ブロック（モジュール）" "$PKG.adblock.test/androidx.test.runner.AndroidJUnitRunner"

# 旧来の構成のモジュール（legacy）の計測テスト。データの取り込みと、バックアップの往復（書き出し → 取り込み）を、
# 本体のデータとは分けた場所で確かめる。
install_apk legacy/build/outputs/apk/androidTest/debug/legacy-debug-androidTest.apk
run_group "データの取り込みとバックアップ（legacy モジュール）" "$PKG.legacy.test/androidx.test.runner.AndroidJUnitRunner"

# 失敗したときの調べ物のために、端末のログを残す。
# 組み合わせの試験が残した、成り立たなかった組み合わせの画面も取り出す。
if [ "$failed" -ne 0 ]; then
  adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  adb pull "/sdcard/Android/data/$PKG.debug/files/toolbar-matrix" "$OUT/" > /dev/null 2>&1 || true
fi
exit "$failed"
