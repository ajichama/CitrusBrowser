# 機能の一覧と、テストが触れているか

> このファイルは `node .github/ci/feature-inventory.mjs` で作る。手で直さない。
> 「テストが触れている」は、テストのソースがその設定のキー・操作の名前・画面のクラス・メニューの ID を名前で参照していることだけを示す。
> 効くことまで確かめているかは [TESTING.md](../TESTING.md) を見る。

## 集計

| 種類 | 件数 | テストが触れている | 割合 |
|---|---|---|---|
| 設定の項目（値を持つもの） | 171 | 59 | 35% |
| 設定の入口（別の画面や処理を開く項目） | 71 | 2 | 3% |
| 操作（ボタン・ジェスチャーなどに割り当てるもの） | 113 | 51 | 45% |
| 画面 | 46 | 15 | 33% |
| メニューの項目 | 61 | 0 | 0% |

全件をまとめて確かめるテストは、上の数に入れていない: 操作の名前・番号・アイコンの対応（`ActionArraysConsistencyTest`、全操作）、設定の全画面が落ちずに開くこと（`SettingsScreensSmokeTest`）。

## 設定の項目（242）

| 画面 | 項目 | 種類 | キー | テスト |
|---|---|---|---|---|
| このアプリについて | バージョン | 入口 | `version` | — |
| このアプリについて | ビルド | 入口 | `build` | — |
| このアプリについて | ビルド日時 | 入口 | `build_time` | — |
| このアプリについて | オープンソースライセンス | 入口 | `osl` | — |
| このアプリについて | 翻訳 | 入口 | `translation` | — |
| このアプリについて | プライバシーポリシー | 入口 | `privacy_policy` | — |
| 操作設定 | ハードボタン設定 | 入口 | `ps_hardware_button` | — |
| 操作設定 › ハードボタン設定 | 動画再生中は音量を変更する | 設定 | `volume_default_playing` | — |
| 操作設定 › ハードボタン設定 | メニューボタン | 設定 | `menu_btn_list_mode` | — |
| 操作設定 | ツールバーボタン設定 | 入口 | `ps_software_button` | — |
| 操作設定 › ツールバーボタン設定 › 基本設定 | 感度 (距離) | 設定 | `swipebtn_sensitivity` | — |
| 操作設定 | タブアクション | 入口 | `ps_tab_action` | — |
| 操作設定 › タブアクション | 感度 (距離) | 設定 | `tab_action_sensitivity` | — |
| 操作設定 | ブックマーク設定 | 入口 | `ps_bookmark` | — |
| 操作設定 › ブックマーク設定 | ブックマークフォルダの位置を記憶 | 設定 | `save_bookmark_folder` | `BackKeyTest` |
| 操作設定 › ブックマーク設定 | ブックマークアイコンアクション | 設定 | `open_bookmark_new_tab` | — |
| 操作設定 › ブックマーク設定 | アイコンアクション | 設定 | `open_bookmark_icon_action` | — |
| 操作設定 › ブックマーク設定 › アイテムオプション設定 | サイト | 入口 | `bookmark_option_site` | — |
| 操作設定 › ブックマーク設定 › アイテムオプション設定 | フォルダ | 入口 | `bookmark_option_folder` | — |
| 操作設定 | Webジェスチャー設定 | 入口 | `ps_web_gesture` | — |
| 操作設定 › Webジェスチャー設定 | ジェスチャーを有効にする | 設定 | `gesture_enable_web` | — |
| 操作設定 › Webジェスチャー設定 | ジェスチャーの線を表示する | 設定 | `gesture_line_web` | — |
| 操作設定 › Webジェスチャー設定 | 感度 | 設定 | `gesture_score_web` | — |
| 操作設定 | サブジェスチャー設定 | 入口 | `ps_sub_gesture` | — |
| 操作設定 › サブジェスチャー設定 | 感度 | 設定 | `gesture_score_sub` | — |
| 操作設定 | マルチタッチジェスチャ設定 | 入口 | `mf_gesture` | — |
| 操作設定 | フリック設定 | 入口 | `ps_flick` | — |
| 操作設定 › フリック設定 › 基本設定 | フリックアクションを有効にする | 設定 | `flick_enable` | — |
| 操作設定 › フリック設定 › 基本設定 | 画面端判定 | 設定 | `flick_edge` | — |
| 操作設定 › フリック設定 › 基本設定 | 感度 (速度) | 設定 | `flick_sensitivity_speed` | — |
| 操作設定 › フリック設定 › 基本設定 | 感度 (距離) | 設定 | `flick_sensitivity_distance` | — |
| 操作設定 › フリック設定 › 基本設定 | 横スクロール中はフリックを無効にする | 設定 | `flick_disable_scroll` | — |
| 操作設定 | 二本指スワイプ設定 | 入口 | `ps_two_finger_swipe` | — |
| 操作設定 › 二本指スワイプ設定 › 基本設定 | 二本指スワイプアクションを有効にする | 設定 | `webswipe_enable` | — |
| 操作設定 › 二本指スワイプ設定 › 基本設定 | 感度 (速度) | 設定 | `webswipe_sensitivity_speed` | — |
| 操作設定 › 二本指スワイプ設定 › 基本設定 | 感度 (距離) | 設定 | `webswipe_sensitivity_distance` | — |
| 操作設定 | ダブルタップフリック設定 | 入口 | `ps_double_tap_flick` | — |
| 操作設定 › ダブルタップフリック設定 › 基本設定 | ダブルタップフリックを有効にする | 設定 | `double_tap_flick_enable` | — |
| 操作設定 › ダブルタップフリック設定 › 基本設定 | 感度 (速度) | 設定 | `double_tap_flick_sensitivity_speed` | — |
| 操作設定 › ダブルタップフリック設定 › 基本設定 | 感度 (距離) | 設定 | `double_tap_flick_sensitivity_distance` | — |
| 操作設定 | クイックコントロール設定 | 入口 | `ps_qc` | — |
| 操作設定 › クイックコントロール設定 | クイックコントロールを有効にする | 設定 | `qc_enable` | — |
| 操作設定 › クイックコントロール設定 | 選んでいる項目の名前を表示 | 設定 | `qc_show_label` | — |
| 操作設定 › クイックコントロール設定 | 半径 | 設定 | `qc_rad_start` | — |
| 操作設定 › クイックコントロール設定 | 半径増加量 | 設定 | `qc_rad_inc` | — |
| 操作設定 › クイックコントロール設定 | 感度 | 設定 | `qc_slop` | — |
| 操作設定 › クイックコントロール設定 | 反応する位置 | 設定 | `qc_position` | — |
| 操作設定 › クイックコントロール設定 | ジェスチャーナビゲーションでの開き方 | 設定 | `qc_gesture_mode` | — |
| 操作設定 › クイックコントロール設定 | 帯の位置 | 設定 | `qc_gesture_band` | — |
| 操作設定 | ロングタップ設定 | 入口 | `ps_long_press` | — |
| アプリケーション設定 | 共有にこのアプリを表示する | 設定 | `enable_share` | — |
| ブラウザ設定 | ローカルネットワークへのアクセス | 入口 | `local_network_permission` | — |
| ブラウザ設定 | UserScript設定 | 入口 | `ps_user_script` | — |
| ブラウザ設定 › UserScript設定 | UserScriptを有効にする | 設定 | `userjs_enable` | `BackForwardStateTest`、`PortableImportTest`、`UserScriptOpeningTest` |
| ブラウザ設定 | 広告ブロック設定 | 入口 | `ad_block_settings` | — |
| ブラウザ設定 | リソース割り込み設定 | 入口 | `resblock_settings` | — |
| ブラウザ設定 › リソース割り込み設定 | リソース割り込みを有効にする | 設定 | `resblock_enable` | `ResourceBlockTest` |
| ブラウザ設定 | ホームページ | 設定 | `home_page` | — |
| ブラウザ設定 | ダウンロード時の挙動 | 設定 | `download_action` | `BackForwardStateTest` |
| ブラウザ設定 | ダウンロード先 | 入口 | `download_folder` | `PortableImportTest` |
| ブラウザ設定 | 検索設定 | 入口 | `ps_search` | — |
| ブラウザ設定 › 検索設定 › 検索エンジン | 検索エンジン設定 | 設定 | `search_url` | `MaterialThemeCompatibilityTest`、`PortableImportTest`、`SearchFromSearchBoxTest`、`SelectionWebSearchTest` |
| ブラウザ設定 › 検索設定 › 検索エンジン | 検索バーに切り替えアイコンを表示 | 設定 | `search_url_show_icon` | — |
| ブラウザ設定 › 検索設定 › 検索エンジン | 検索エンジンの切り替えを保存する | 設定 | `search_url_save_switching` | — |
| ブラウザ設定 › 検索設定 › 検索サジェスト | 検索サジェストのタイプ | 設定 | `search_suggest` | `PrivateModeStateTest`、`SearchFromSearchBoxTest` |
| ブラウザ設定 › 検索設定 › 検索サジェスト | 検索サジェストエンジン | 設定 | `search_suggest_engine` | — |
| ブラウザ設定 › 検索設定 › 検索サジェスト | 履歴を表示 | 設定 | `search_suggest_histories` | — |
| ブラウザ設定 › 検索設定 › 検索サジェスト | ブックマークを表示 | 設定 | `search_suggest_bookmarks` | — |
| ブラウザ設定 | タブを高頻度で保存する | 設定 | `save_tabs_for_crash` | — |
| ブラウザ設定 | 終了時にタブを保存 | 設定 | `save_last_tabs` | `PinnedTabsAfterExitTest` |
| ブラウザ設定 | 終了時にピン留めタブを保存 | 設定 | `save_pinned_tabs` | `PinnedTabsAfterExitTest` |
| ブラウザ設定 | 閉じたタブを保存 | 設定 | `save_closed_tab` | `BrowserTabSmokeTest`、`BrowsingRecordsTest`、`PortableImportTest` |
| ブラウザ設定 | タブを閉じた時に左のタブに移動 | 設定 | `move_to_left_tab` | — |
| ブラウザ設定 | タブを閉じた時に親タブに移動 | 設定 | `move_to_parent` | — |
| ブラウザ設定 | 新規タブ設定 | 入口 | `ps_new_tab_settings` | — |
| ブラウザ設定 › 新規タブ設定 | リンク | 設定 | `newtab_link` | — |
| ブラウザ設定 › 新規タブ設定 | ブックマーク | 設定 | `newtab_bookmark` | — |
| ブラウザ設定 › 新規タブ設定 | 履歴 | 設定 | `newtab_history` | — |
| ブラウザ設定 › 新規タブ設定 | スピードダイアル | 設定 | `newtab_speeddial` | `SpeedDialScreenLinkTest` |
| ブラウザ設定 › 新規タブ設定 | target="_blank" | 設定 | `newtab_blank` | — |
| ブラウザ設定 | メモリに保持するタブ数 | 設定 | `tab_cache_number` | — |
| ブラウザ設定 | タブが裏のときWebを停止 | 設定 | `pause_web_tab_change` | — |
| ブラウザ設定 | バックグラウンドでWebを停止 | 設定 | `pause_web_background` | `ProxyTest` |
| ブラウザ設定 | 未知のスキームを共有 | 設定 | `share_unknown_scheme` | — |
| ブラウザ設定 | リンクを対応アプリで開く | 設定 | `open_app_links` | — |
| ブラウザ設定 | オートセーブの間隔 (秒) | 設定 | `auto_tab_save_delay` | — |
| ブラウザ設定 | スローレンダリング | 設定 | `slow_rendering` | `ScreenshotSettingTest` |
| インポート/エクスポート | Yuzu Browser から移行 | 入口 | `portable_import` | — |
| インポート/エクスポート › ブックマーク | ブックマークの復元 | 入口 | `import_sd_bookmark` | — |
| インポート/エクスポート › ブックマーク | ブックマークのバックアップ | 入口 | `export_sd_bookmark` | — |
| インポート/エクスポート › ブックマーク | HTMLブックマークのインポート | 入口 | `import_html_bookmark` | — |
| インポート/エクスポート › ブックマーク | HTMLブックマークのエクスポート | 入口 | `export_html_bookmark` | — |
| インポート/エクスポート › スピードダイアル | 書き出したスピードダイヤルを追加・統合 | 入口 | `restore_speed_dial` | — |
| インポート/エクスポート › スピードダイアル | スピードダイアルのバックアップ | 入口 | `backup_speed_dial` | — |
| インポート/エクスポート › 設定 | 書き出したバックアップから選択して統合 | 入口 | `restore_settings` | — |
| インポート/エクスポート › 設定 | 設定のバックアップ | 入口 | `backup_settings` | — |
| 設定のトップ | ブラウザ設定 | 入口 | `fragment_browser` | — |
| 設定のトップ | ページ設定 | 入口 | `fragment_page` | — |
| 設定のトップ | プライバシー設定 | 入口 | `fragment_privacy` | — |
| 設定のトップ | 表示設定 | 入口 | `fragment_ui` | `SettingsSearchTest` |
| 設定のトップ | 操作設定 | 入口 | `fragment_action` | — |
| 設定のトップ | スピードダイアル設定 | 入口 | `fragment_speseddial` | — |
| 設定のトップ | アプリケーション設定 | 入口 | `fragment_application` | — |
| 設定のトップ | インポート/エクスポート | 入口 | `fragment_import_export` | — |
| 設定のトップ | ヘルプ | 入口 | `activity_help` | — |
| 設定のトップ | このアプリについて | 入口 | `fragment_about` | — |
| マルチタッチジェスチャ設定 | マルチタッチジェスチャを有効にする | 設定 | `multi_finger_gesture` | — |
| マルチタッチジェスチャ設定 | アクション名を表示 | 設定 | `multi_finger_gesture_show_name` | — |
| マルチタッチジェスチャ設定 | 感度 | 設定 | `multi_finger_gesture_sensitivity` | — |
| マルチタッチジェスチャ設定 | ジェスチャー設定 | 入口 | `multi_finger_gesture_list` | — |
| ページ設定 › UserAgent | UserAgent | 設定 | `user_agent` | `PortableImportTest`、`RestoredTabRequestTest` |
| ページ設定 › UserAgent | Chromeに偽装する | 設定 | `fake_chrome` | — |
| ページ設定 › テキストエンコーディング | デフォルトエンコード | 設定 | `default_encoding` | `BrowserTabSmokeTest` |
| ページ設定 › テキストエンコーディング | テキストエンコード設定 | 入口 | `web_encode_list` | — |
| ページ設定 | JavaScriptを有効にする | 設定 | `javascript` | `BrowserTabSmokeTest`、`TabSwitchesAfterRestartTest` |
| ページ設定 | ページを全体表示で開く | 設定 | `load_overview` | `PortableImportTest` |
| ページ設定 | ページを常に広域表示する | 設定 | `web_wideview` | — |
| ページ設定 | ページのポップアップを許可する | 設定 | `web_popup` | `PortableImportTest` |
| ページ設定 | ズームボタンの表示 | 設定 | `show_zoom_button` | — |
| ページ設定 | ページのズーム禁止を無視する | 設定 | `force_enable_zoom` | — |
| ページ設定 | 画像を読み込まない | 設定 | `block_web_images` | `BrowserTabSmokeTest`、`PerTabSettingsAfterPreferencesTest`、`TabSwitchesAfterRestartTest` |
| ページ設定 | ファストバック | 設定 | `fast_back` | `ActivityLeakAfterRecreateTest`、`AdBlockOpeningTest`、`RestoredTabRequestTest`、`UserScriptOpeningTest` |
| ページ設定 | ファストバックキャッシュサイズ | 設定 | `fast_back_cache_size` | `ActivityLeakAfterRecreateTest`、`AdBlockOpeningTest`、`RestoredTabRequestTest`、`UserScriptOpeningTest` |
| ページ設定 | 引っ張って更新 | 設定 | `pull_to_refresh` | `PullToRefreshSwipeTest`、`WebToolbarScrollTest` |
| ページ設定 | レンダリングモード | 設定 | `rendering` | `BrowserTabSmokeTest`、`UserScriptOpeningTest` |
| ページ設定 | ナイトモード設定 | 設定 | `night_mode` | — |
| ページ設定 | 最小フォントサイズ | 設定 | `minimum_font` | — |
| ページ設定 | テキストサイズ | 設定 | `text_size` | `PerTabSettingsAfterPreferencesTest` |
| ページ設定 | レイアウトアルゴリズム | 設定 | `layout_algorithm` | — |
| ページ設定 | ブラウザの背景を白にする | 設定 | `white_background` | `PageBackgroundContrastTest` |
| プライバシー設定 | プライベートモード | 設定 | `private_mode` | `PrivateModeStateTest` |
| プライバシー設定 | Cookieの許可 | 設定 | `accept_cookie` | `PrivateModeStateTest` |
| プライバシー設定 | サードパーティCookieの許可 | 設定 | `accept_third_cookie` | `PrivateModeStateTest` |
| プライバシー設定 | プライベートモードでCookieを許可する | 設定 | `accept_cookie_private` | `PrivateModeStateTest` |
| プライバシー設定 | データベースを有効にする | 設定 | `web_db` | — |
| プライバシー設定 | DOMストレージを有効にする | 設定 | `web_dom_db` | `PrivateModeStateTest` |
| プライバシー設定 | 位置情報を有効にする | 設定 | `web_geolocation` | — |
| プライバシー設定 | アプリケーションキャッシュを有効にする | 設定 | `web_app_cache` | — |
| プライバシー設定 | セーフブラウジングを有効にする | 設定 | `safe_browsing` | — |
| プライバシー設定 | WebRTCを有効にする | 設定 | `webRtc` | `PrivateTabTracesTest` |
| プライバシー設定 | サイトの設定 | 入口 | `contentSettings` | — |
| プライバシー設定 | キャッシュ設定 | 設定 | `web_cache` | — |
| プライバシー設定 | 履歴設定 | 入口 | `ps_history` | — |
| プライバシー設定 › 履歴設定 | 履歴の保存 | 設定 | `save_history` | `SearchFromSearchBoxTest` |
| プライバシー設定 › 履歴設定 | 履歴を保持する期間 (日) | 設定 | `history_max_day` | — |
| プライバシー設定 › 履歴設定 | 最大履歴件数 | 設定 | `history_max_count` | — |
| プライバシー設定 | セキュリティ設定 | 入口 | `ps_security` | — |
| プライバシー設定 › セキュリティ設定 | contentアクセスの許可 | 設定 | `allow_content_access` | — |
| プライバシー設定 › セキュリティ設定 | https上の安全でないコンテンツ設定 | 設定 | `mixed_content` | — |
| プライバシー設定 › セキュリティ設定 | セキュリティ警告の表示 | 設定 | `ssl_error_alert` | — |
| リーダー設定 | リーダーのテーマ | 設定 | `reader_theme` | — |
| リーダー設定 | テキストサイズ | 設定 | `reader_text_size` | — |
| リーダー設定 | 本文フォント | 設定 | `reader_text_font` | — |
| スピードダイアル設定 › スピードダイアル | スピードダイアルの編集 | 入口 | `edit_speeddial` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | レイアウト | 設定 | `speeddial_layout` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | ヘッダーを表示 | 設定 | `speeddial_show_header` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | サーチバーの表示 | 設定 | `speeddial_show_search` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | アイコンの表示 | 設定 | `speeddial_show_icon` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | ダークテーマを使用 | 設定 | `speeddial_dark_theme` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | 縦画面の列数 | 設定 | `speeddial_column` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | 横画面の列数 | 設定 | `speeddial_column_landscape` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | アイテムの最大幅 | 設定 | `speeddial_column_width` | — |
| スピードダイアル設定 › スピードダイアルの表示設定 | アイテムのテキストサイズ | 設定 | `font_size_speeddial_item` | — |
| テーマ管理 | テーマをインポート | 入口 | `import_theme` | — |
| テーマ管理 | テーマを削除 | 入口 | `delete_theme` | — |
| テーマ管理 | ナビゲーションバーの色 | 設定 | `navigation_bar_color_type` | — |
| 表示設定 | すぐに設定を反映する | 入口 | `restart` | — |
| 表示設定 | テーマ設定 | 設定 | `theme_setting` | `PageBackgroundContrastTest`、`PortableImportTest` |
| 表示設定 | テーマ管理 | 入口 | `theme_management` | — |
| 表示設定 | Webテーマ | 設定 | `web_theme` | `BrowserTabSmokeTest`、`MaterialThemeCompatibilityTest`、`PageBackgroundContrastTest`、`PageColorWebViewTest`、`PortableImportTest` |
| 表示設定 | ツールバー設定 | 入口 | `ps_toolbar` | — |
| 表示設定 › ツールバー設定 | ツールバーをスナップ | 設定 | `snap_toolbar` | — |
| 表示設定 › ツールバー設定 | 読み込み時にツールバーを表示 | 設定 | `toolbar_auto_open` | — |
| 表示設定 › ツールバー設定 | 長押し時のアイコンを表示 | 設定 | `toolbar_small_icon` | — |
| 表示設定 › ツールバー設定 | 下部バーのアルファ値 | 設定 | `overlay_bottom_alpha` | — |
| 表示設定 › ツールバー設定 | タブバー | 入口 | `ps_toolbar_tab` | — |
| 表示設定 › ツールバー設定 › タブバー | 位置 (縦画面) | 設定 | `toolbar_location_tab` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`PrivateTabMarkTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › タブバー | 位置決定の優先度 (縦画面) | 設定 | `toolbar_location_priority_tab` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`PrivateTabMarkTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › タブバー | 位置 (横画面) | 設定 | `toolbar_location_l_tab` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`PrivateTabMarkTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › タブバー | 位置決定の優先度 (横画面) | 設定 | `toolbar_location_l_priority_tab` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`PrivateTabMarkTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › タブバー | 表示設定 | 設定 | `toolbar_visibility_tab` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`PrivateTabMarkTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › タブバー | バーサイズ | 設定 | `toolbar_size_tab` | — |
| 表示設定 › ツールバー設定 › タブバー | タブの種類 | 設定 | `tab_type` | — |
| 表示設定 › ツールバー設定 › タブバー | タブの表示幅 | 設定 | `tab_size_x` | — |
| 表示設定 › ツールバー設定 › タブバー | タブのフォントサイズ | 設定 | `tab_font_size` | — |
| 表示設定 › ツールバー設定 › タブバー | 区切り線表示 | 設定 | `show_tab_divider` | — |
| 表示設定 › ツールバー設定 › タブバー | ファビコンを表示 | 設定 | `toolbar_show_favicon` | — |
| 表示設定 › ツールバー設定 | URLバー | 入口 | `ps_toolbar_url` | — |
| 表示設定 › ツールバー設定 › URLバー | 位置 (縦画面) | 設定 | `toolbar_location_url` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › URLバー | 位置決定の優先度 (縦画面) | 設定 | `toolbar_location_priority_url` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › URLバー | 位置 (横画面) | 設定 | `toolbar_location_l_url` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › URLバー | 位置決定の優先度 (横画面) | 設定 | `toolbar_location_l_priority_url` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › URLバー | 表示設定 | 設定 | `toolbar_visibility_url` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › URLバー | バーサイズ | 設定 | `toolbar_size_url` | — |
| 表示設定 › ツールバー設定 › URLバー | テキストサイズ | 設定 | `toolbar_text_size_url` | — |
| 表示設定 › ツールバー設定 › URLバー | URLボックスを表示 | 設定 | `toolbar_url_box` | `UrlBoxSettingTest` |
| 表示設定 › ツールバー設定 › URLバー | 常にURLを表示する | 設定 | `toolbar_always_show_url` | `PrivateTabMarkTest` |
| 表示設定 › ツールバー設定 | プログレスバー | 入口 | `ps_toolbar_progress` | — |
| 表示設定 › ツールバー設定 › プログレスバー | 位置 (縦画面) | 設定 | `toolbar_location_progress` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › プログレスバー | 位置決定の優先度 (縦画面) | 設定 | `toolbar_location_priority_progress` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › プログレスバー | 位置 (横画面) | 設定 | `toolbar_location_l_progress` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › プログレスバー | 位置決定の優先度 (横画面) | 設定 | `toolbar_location_l_priority_progress` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › プログレスバー | 表示設定 | 設定 | `toolbar_visibility_progress` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › プログレスバー | バーサイズ | 設定 | `toolbar_size_progress` | — |
| 表示設定 › ツールバー設定 | カスタムバー | 入口 | `ps_toolbar_custom` | — |
| 表示設定 › ツールバー設定 › カスタムバー | 位置 (縦画面) | 設定 | `toolbar_location_custom1` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › カスタムバー | 位置決定の優先度 (縦画面) | 設定 | `toolbar_location_priority_custom1` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › カスタムバー | 位置 (横画面) | 設定 | `toolbar_location_l_custom1` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › カスタムバー | 位置決定の優先度 (横画面) | 設定 | `toolbar_location_l_priority_custom1` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › カスタムバー | 表示設定 | 設定 | `toolbar_visibility_custom1` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest`、`WebToolbarScrollTest` |
| 表示設定 › ツールバー設定 › カスタムバー | バーサイズ | 設定 | `toolbar_size_custom1` | — |
| 表示設定 › ツールバー設定 | フローティングツールバー | 入口 | `ps_toolbar_floating` | — |
| 表示設定 › ツールバー設定 › フローティングツールバー | フローティングツールバーを表示 | 設定 | `floatbar_enable` | — |
| 表示設定 › ツールバー設定 › フローティングツールバー | 縦に並べる | 設定 | `floatbar_vertical` | — |
| 表示設定 › ツールバー設定 › フローティングツールバー | 選んでいる操作の名前を表示 | 設定 | `floatbar_show_label` | — |
| 表示設定 › ツールバー設定 › フローティングツールバー | バーサイズ | 設定 | `floatbar_size` | — |
| 表示設定 › ツールバー設定 › フローティングツールバー | 不透明度 | 設定 | `floatbar_alpha` | — |
| 表示設定 › ツールバー設定 › フローティングツールバー | 位置を初期に戻す | 入口 | `floatbar_reset_position` | — |
| 表示設定 | メインメニュー設定 | 入口 | `ps_ui_menu` | — |
| 表示設定 › メインメニュー設定 | アイコンを表示する | 設定 | `menu_icon` | — |
| 表示設定 | フォントサイズ設定 | 入口 | `ps_font_size` | — |
| 表示設定 › フォントサイズ設定 | ブックマーク | 設定 | `font_size_bookmark` | — |
| 表示設定 › フォントサイズ設定 | 履歴 | 設定 | `font_size_history` | — |
| 表示設定 › フォントサイズ設定 | メインメニュー | 設定 | `font_size_menu` | — |
| 表示設定 › フォントサイズ設定 | あとで読む | 設定 | `font_size_read_it_later` | — |
| 表示設定 | リーダー設定 | 入口 | `reader_settings` | — |
| 表示設定 | タッチスクロールバー設定 | 入口 | `ps_touch_scrollbar` | — |
| 表示設定 › タッチスクロールバー設定 | 表示位置 | 設定 | `touch_scrollbar` | — |
| 表示設定 › タッチスクロールバー設定 | ツールバーを動かさない | 設定 | `touch_scrollbar_fixed_toolbar` | — |
| 表示設定 | 画面の向き | 設定 | `oritentation` | — |
| 表示設定 | フルスクリーン動画の向き | 設定 | `web_customview_oritentation` | — |
| 表示設定 | フルスクリーン | 設定 | `fullscreen` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest` |
| 表示設定 | フルスクリーンモード | 設定 | `fullscreen_hide_mode` | `FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`ToolbarLayoutMatrixTest` |
| 表示設定 | 自動的に消灯しない | 設定 | `keep_screen_on` | — |
| 広告ブロック設定 | 広告ブロックを有効 | 設定 | `ad_block` | `AbpUpdateProgressScreenTest`、`AbpUpdateWorkerTest`、`AdBlockFilterReloadTest`、`AdBlockListDialogLeakTest`、`AdBlockOpeningTest`、`AdBlockScreenTest`、`AdBlockSettingsRoutingTest`、`AllowedPageElementHideTest`、`BackForwardStateTest`、`ToolbarLayoutMatrixTest` |
| 広告ブロック設定 | 広告ブロックフィルタ | 入口 | `abp_list` | — |
| 広告ブロック設定 | ブロックリスト | 入口 | `black_list` | — |
| 広告ブロック設定 | 許可リスト | 入口 | `white_list` | — |
| 広告ブロック設定 | 信頼するページ | 入口 | `white_page_list` | — |
| 広告ブロック設定 | No Coin | 設定 | `mining_protect` | — |
| 広告ブロック設定 | 広告の要素を非表示にする | 設定 | `abpUseElementHide` | `AdBlockFilterReloadTest`、`AdBlockOpeningTest`、`AllowedPageElementHideTest` |
| 広告ブロック設定 | Wi-Fi接続時のみフィルタを更新 | 設定 | `abpUpdateWifiOnly` | — |

## 操作（113）

| 番号 | 名前 | 定義 | テスト |
|---|---|---|---|
| 1000 | 戻る | `GO_BACK` | `GoBackSingleActionTest`、`QuickControlDefaultsTest`、`WebViewEngineNavigationIntegrationTest` |
| 1001 | 進む | `GO_FORWARD` | `QuickControlDefaultsTest`、`WebViewEngineNavigationIntegrationTest` |
| 1005 | 更新/停止 | `WEB_RELOAD_STOP` | `QuickControlDefaultsTest`、`WebViewEngineNavigationIntegrationTest` |
| 1006 | 更新 | `WEB_RELOAD` | `PerTabSettingsAfterPreferencesTest`、`WebViewEngineNavigationIntegrationTest` |
| 1007 | 停止 | `WEB_STOP` | `WebViewEngineNavigationIntegrationTest` |
| 1020 | ホーム | `GO_HOME` | `ActionActivityDuplicateTest`、`DefaultActionsTest`、`PortableImportTest` |
| 1205 | ズームイン!! | `ZOOM_IN` | — |
| 1206 | ズームアウト | `ZOOM_OUT` | — |
| 1207 | ページアップ | `PAGE_UP` | — |
| 1208 | ページダウン | `PAGE_DOWN` | — |
| 1209 | 先頭へ移動 | `PAGE_TOP` | `QuickControlDefaultsTest` |
| 1210 | 末尾へ移動 | `PAGE_BOTTOM` | `QuickControlDefaultsTest` |
| 1215 | カスタムページスクロール | `PAGE_SCROLL` | `WebScrollSingleActionTest` |
| 1216 | シークバーページスクロール | `PAGE_FAST_SCROLL` | — |
| 1217 | オートページスクロール | `PAGE_AUTO_SCROLL` | `AutoPageScrollActionTest`、`CloseAutoSelectActionTest`、`CloseTabSingleActionTest`、`CustomMenuSingleActionTest`、`FinishSingleActionTest`、`GoBackSingleActionTest`、`LeftRightTabSingleActionTest` |
| 1220 | フォーカス上 | `FOCUS_UP` | — |
| 1221 | フォーカス下 | `FOCUS_DOWN` | — |
| 1222 | フォーカス左 | `FOCUS_LEFT` | — |
| 1223 | フォーカス右 | `FOCUS_RIGHT` | — |
| 1224 | フォーカスビューをクリック | `FOCUS_CLICK` | — |
| 2000 | JavaScriptの切替 | `TOGGLE_JS` | `BrowserTabSmokeTest`、`TabSwitchesAfterRestartTest` |
| 2001 | 画像読み込みの切替 | `TOGGLE_IMAGE` | `BrowserTabSmokeTest`、`PerTabSettingsAfterPreferencesTest`、`TabSwitchesAfterRestartTest` |
| 2002 | Cookieの切替 | `TOGGLE_COOKIE` | — |
| 2200 | UserScriptの切替 | `TOGGLE_USERJS` | `ActionTogglesAfterSettingsTest`、`BackKeyTest` |
| 2300 | ナビゲートロックの切替 | `TOGGLE_NAV_LOCK` | — |
| 5000 | ページ情報 | `PAGE_INFO` | — |
| 5001 | URLのコピー | `COPY_URL` | — |
| 5002 | タイトルのコピー | `COPY_TITLE` | — |
| 5003 | URLとタイトルのコピー | `COPY_TITLE_URL` | — |
| 5010 | タブ内履歴 | `TAB_HISTORY` | — |
| 5015 | マウスポインター | `MOUSE_POINTER` | `MousePointerSingleActionTest` |
| 5020 | ページ内検索 | `FIND_ON_PAGE` | — |
| 5030 | スクリーンショットの保存 | `SAVE_SCREENSHOT` | `SaveScreenshotSingleActionTest`、`ScreenshotSettingTest` |
| 5031 | スクリーンショットの共有 | `SHARE_SCREENSHOT` | `ShareScreenshotSingleActionTest` |
| 5035 | ページの保存 | `SAVE_PAGE` | — |
| 5200 | URLを開く | `OPEN_URL` | `OpenUrlSingleActionTest` |
| 5300 | ページの翻訳 | `TRANSLATE_PAGE` | `TranslatePageSingleActionTest` |
| 10000 | 新規タブ | `NEW_TAB` | `ActionTogglesAfterSettingsTest`、`QuickControlDefaultsTest` |
| 10030 | 新しいプライベートタブ | `NEW_PRIVATE_TAB` | — |
| 10001 | タブを閉じる | `CLOSE_TAB` | `BrowserTabSmokeTest`、`BrowsingRecordsTest`、`CloseTabSingleActionTest`、`QuickControlDefaultsTest` |
| 10002 | すべてのタブを閉じる | `CLOSE_ALL` | — |
| 10003 | 他のタブをすべて閉じる | `CLOSE_OTHERS` | — |
| 10005 | 左のタブへ移動 | `LEFT_TAB` | `BrowserTabSmokeTest` |
| 10006 | 右のタブへ移動 | `RIGHT_TAB` | `BrowserTabSmokeTest` |
| 10007 | タブを左へ移動 | `SWAP_LEFT_TAB` | — |
| 10008 | タブを右へ移動 | `SWAP_RIGHT_TAB` | — |
| 10010 | タブ一覧 | `TAB_LIST` | `QuickControlDefaultsTest`、`TabListSingleActionTest` |
| 10015 | 左のタブをすべて閉じる | `CLOSE_ALL_LEFT` | — |
| 10016 | 右のタブをすべて閉じる | `CLOSE_ALL_RIGHT` | — |
| 10020 | タブの復元 | `RESTORE_TAB` | `BrowserTabSmokeTest`、`BrowsingRecordsTest`、`QuickControlDefaultsTest` |
| 10021 | タブの複製 | `REPLICATE_TAB` | — |
| 35000 | 検索バーの表示 | `SHOW_SEARCHBOX` | `PrivateModeStateTest`、`SearchFromSearchBoxTest`、`ShowSearchBoxActionTest` |
| 35001 | 検索バーへ貼り付け | `PASTE_SEARCHBOX` | `PasteSearchBoxActionTest` |
| 35002 | クリップボードのテキストを開く | `PASTE_GO` | `PasteGoSingleActionTest`、`SearchFromSearchBoxTest` |
| 35010 | ブックマーク | `SHOW_BOOKMARK` | `BackKeyTest` |
| 35011 | 履歴 | `SHOW_HISTORY` | — |
| 35012 | ダウンロード一覧 | `SHOW_DOWNLOADS` | — |
| 35013 | 設定 | `SHOW_SETTINGS` | `BackKeyTest` |
| 35014 | スピードダイアルを開く | `OPEN_SPEED_DIAL` | — |
| 35020 | ブックマークの追加 | `ADD_BOOKMARK` | — |
| 35021 | スピードダイアルに追加 | `ADD_SPEED_DIAL` | — |
| 35022 | パターンマッチに追加 | `ADD_PATTERN` | — |
| 35023 | ホーム画面へ追加 | `ADD_TO_HOME` | — |
| 35031 | サブジェスチャー | `SUB_GESTURE` | — |
| 35300 | データ消去 | `CLEAR_DATA` | `BrowsingRecordsTest` |
| 35301 | Proxy設定 | `SHOW_PROXY_SETTING` | — |
| 35302 | 画面の向きの設定 | `ORIENTATION_SETTING` | — |
| 35304 | リンクを開くときの設定 | `OPEN_LINK_SETTING` | — |
| 35305 | UserAgentの変更 | `USERAGENT_SETTING` | — |
| 35309 | デフォルトUserAgentの変更 | `DEFALUT_USERAGENT_SETTING` | — |
| 35310 | PC 版サイト | `TOGGLE_DESKTOP_SITE` | `PerTabSettingsAfterPreferencesTest` |
| 35306 | テキストサイズの設定 | `TEXTSIZE_SETTING` | — |
| 35307 | UserScriptの設定 | `USERJS_SETTING` | — |
| 35308 | テキストエンコードの設定 | `WEB_ENCODE_SETTING` | — |
| 35401 | レンダリング モード | `RENDER_SETTING` | — |
| 35400 | レンダリング モード(全てのタブ) | `RENDER_ALL_SETTING` | — |
| 38000 | タブバー表示の切替 | `TOGGLE_VISIBLE_TAB` | `FullscreenBarsTest` |
| 38001 | URLバー表示の切替 | `TOGGLE_VISIBLE_URL` | `FullscreenBarsTest` |
| 38002 | プログレスバー表示の切替 | `TOGGLE_VISIBLE_PROGRESS` | `FullscreenBarsTest` |
| 38003 | カスタムバー表示の切替 | `TOGGLE_VISIBLE_CUSTOM` | `FullscreenBarsTest` |
| 38010 | Webタイトルバーの結合 | `TOGGLE_WEB_TITLEBAR` | — |
| 38100 | Webジェスチャーの切替 | `TOGGLE_WEB_GESTURE` | `ActionTogglesAfterSettingsTest` |
| 38101 | フリックアクションの切替 | `TOGGLE_FLICK` | — |
| 38102 | クイックコントロールの切替 | `TOGGLE_QUICK_CONTROL` | `ActionTogglesAfterSettingsTest` |
| 38103 | マルチタッチジェスチャの切替 | `TOGGLE_MULTI_FINGER_GESTURE` | `ActionTogglesAfterSettingsTest` |
| 38200 | 広告ブロックの切替 | `TOGGLE_AD_BLOCK` | `ActionTogglesAfterSettingsTest` |
| 38210 | ブロックリストを開く | `OPEN_BLACK_LIST` | `AdBlockScreenTest` |
| 38211 | 許可リストを開く | `OPEN_WHITE_LIST` | `AdBlockScreenTest` |
| 38212 | 信頼するページ一覧を開く | `OPEN_WHITE_PATE_LIST` | `AdBlockScreenTest` |
| 38220 | 信頼するページに追加 | `ADD_WHITE_LIST_PAGE` | — |
| 50000 | ページの共有 | `SHARE_WEB` | — |
| 50001 | 他のアプリで開く | `OPEN_OTHER` | — |
| 50005 | Activityを開く | `START_ACTIVITY` | `PortableImportTest` |
| 50100 | フルスクリーン | `TOGGLE_FULL_SCREEN` | `FullscreenBarsTest` |
| 50120 | メインメニューを開く | `OPEN_OPTIONS_MENU` | `OpenOptionsMenuActionTest` |
| 80000 | カスタムメニュー | `CUSTOM_MENU` | `ActionActivityDuplicateTest`、`CustomMenuSingleActionTest`、`DefaultActionsTest`、`LongPressMenuMigrationTest` |
| 90001 | 終了 | `FINISH` | `FinishSingleActionTest` |
| 90005 | 最小化 | `MINIMIZE` | — |
| 100000 | カスタムアクション | `CUSTOM_ACTION` | `ImportActionsTest` |
| 100100 | バイブレーション | `VIBRATION` | `VibrationSingleActionTest` |
| 100101 | トーストを表示 | `TOAST` | `ToastActionTest` |
| 100110 | プライベートモード | `PRIVATE` | — |
| 10100 | 判別タブ終了 | `CLOSE_AUTO_SELECT` | `CloseAutoSelectActionTest` |
| 101000 | ページのソースを表示 | `VIEW_SOURCE` | — |
| 101010 | 印刷 | `PRINT` | — |
| 101020 | タブのピン留め | `TAB_PINNING` | — |
| 101030 | アクション一覧 | `ALL_ACTION` | — |
| 101040 | リーダーモード | `READER_MODE` | — |
| 101050 | あとで読む | `READ_IT_LATER` | — |
| 101051 | あとで読む一覧 | `READ_IT_LATER_LIST` | — |
| 101060 | Webテーマ | `WEB_THEME` | — |
| 101070 | ページのツール | `PAGE_TOOLS` | — |
| 101080 | QR コードを読み取る | `QR_SCAN` | — |

## 画面（46）

| 画面 | クラス | テスト |
|---|---|---|
| 広告ブロックフィルタ | `AbpActivity` | `AbpUpdateProgressScreenTest`、`AdBlockScreenTest`、`ListFabOverlapTest` |
| 設定 | `ActionActivity` | `ActionActivityDuplicateTest` |
| ActionListActivity | `ActionListActivity` | — |
| ActionListManagerActivity | `ActionListManagerActivity` | — |
| ActionStringActivity | `ActionStringActivity` | — |
| ActivityListActivity | `ActivityListActivity` | — |
| 広告ブロック設定 | `AdBlockActivity` | `AdBlockImportScreenTest`、`AdBlockScreenTest`、`AdBlockSettingsRoutingTest` |
| AddGestureActivity | `AddGestureActivity` | — |
| ブックマーク | `BookmarkActivity` | `BackKeyTest`、`ImportUserSettingsTest`、`PortableImportTest`、`SpeedDialScreenLinkTest` |
| アクション設定 | `BookmarkOverflowMenuActivity` | `PublicApiReplacementTest` |
| BrowserActivity | `BrowserActivity` | `ActionTogglesAfterSettingsTest`、`ActivityLeakAfterRecreateTest`、`AdBlockListDialogLeakTest`、`AdBlockSettingsRoutingTest`、`BackKeyTest`、`BrowserIntentMigrationTest`、`FullscreenBarsTest`、`FullscreenCutoutInsetsTest`、`PageInitiatedNavigationTest`、`PinnedTabsAfterExitTest`、`PrivateTabTracesTest`、`TabColorsAfterRestartTest`、`ToolbarLayoutMatrixTest`、`WebViewEngineNavigationFixture` |
| 履歴 | `BrowserHistoryActivity` | `SpeedDialScreenLinkTest` |
| 判別タブ終了 設定 | `CloseAutoSelectActivity` | — |
| ブラウザ設定 | `CreateSettingsShortCut` | — |
| カスタムアクション設定 | `CustomSingleActionActivity` | — |
| DebugActivity | `DebugActivity` | `PageInitiatedNavigationTest` |
| DebugFileListActivity | `DebugFileListActivity` | — |
| ダウンロード | `DownloadListActivity` | `DownloadListScreenTest` |
| FastDownloadActivity | `FastDownloadActivity` | — |
| GestureListActivity | `GestureListActivity` | — |
| GestureTestActivity | `GestureTestActivity` | — |
| HandleIntentActivity | `HandleIntentActivity` | — |
| オープンソースライセンス | `LicensesActivity` | `LicensesInsetsTest` |
| 設定 | `MainSettingsActivity` | `AdBlockScreenTest`、`AdBlockSettingsRoutingTest`、`BackKeyTest`、`BookmarkFolderListColorsTest`、`ImageTintLayoutsTest`、`PageInitiatedNavigationTest`、`PublicApiReplacementTest`、`WebViewEngineNavigationFixture` |
| マルチタッチジェスチャ設定 | `MultiFingerSettingsActivity` | — |
| OpenWithActivity | `OpenWithActivity` | — |
| パターンマッチ | `PatternUrlActivity` | — |
| QrScanActivity | `QrScanActivity` | — |
| ReaderActivity | `ReaderActivity` | — |
| あとで読む | `ReadItLaterActivity` | — |
| リソース割り込みの管理 | `ResourceBlockListActivity` | `ResourceBlockTest` |
| RestartActivity | `RestartActivity` | — |
| SearchActivity | `SearchActivity` | `PrivateModeStateTest`、`SearchFromSearchBoxTest` |
| 検索エンジン設定 | `SearchUrlListActivity` | `SearchFromSearchBoxTest` |
| CitrusBrowserで開く | `ShareActivity` | — |
| SoftButtonActionActivity | `SoftButtonActionActivity` | — |
| スピードダイアル設定 | `SpeedDialSettingActivity` | — |
| Activity設定 | `StartActivityPreferenceActivity` | — |
| CitrusBrowserテーマ インポート | `ThemeImportActivity` | — |
| UserAgent設定 | `UserAgentListActivity` | — |
| UserAgent設定 | `UserAgentSettingActivity` | — |
| UserScriptの編集 | `UserScriptEditActivity` | `PortableImportTest` |
| UserScriptの管理 | `UserScriptListActivity` | — |
| サイトの設定 | `WebPermissionActivity` | — |
| テキストエンコード設定 | `WebTextEncodeListActivity` | — |
| テキストエンコード設定 | `WebTextEncodeSettingActivity` | — |

## メニューの項目（61）

| メニュー | 項目 | ID | テスト |
|---|---|---|---|
| `action_delete` | 削除 | `delete` | — |
| `action_list` | 並べ替え | `sort` | — |
| `action_list` | JSON文字列を表示 | `actionToJson` | — |
| `debug_file_edit` | Save | `save` | — |
| `sort` | 並べ替え | `sort` | — |
| `abp_fragment` | 全て更新 | `update` | — |
| `ad_block_action_mode` | 削除 | `delete` | — |
| `ad_block_menu` | エクスポート | `export` | — |
| `ad_block_menu` | 全削除 | `deleteAll` | — |
| `ad_block_menu` | ソート | `sort` | — |
| `ad_block_menu` | 登録順 | `sort_registration` | — |
| `ad_block_menu` | 登録順(逆順) | `sort_registration_reverse` | — |
| `ad_block_menu` | 名前順 | `sort_name` | — |
| `ad_block_menu` | 名前順(逆順) | `sort_name_reverse` | — |
| `bookmark` | 検索 | `searchBookmark` | — |
| `bookmark` | フォルダの追加 | `addFolder` | — |
| `bookmark` | 並べ替え | `sort` | — |
| `bookmark` | 名前順に並べ替え | `sortByName` | — |
| `bookmark` | パンくずリスト | `breadcrumbs` | — |
| `bookmark` | シンプル表示 | `simpleDisplay` | — |
| `bookmark_action_mode` | 新しいタブで全て開く | `openAllNew` | — |
| `bookmark_action_mode` | バックグラウンドで全て開く | `openAllBg` | — |
| `bookmark_action_mode` | 全て選択 | `selectAll` | — |
| `bookmark_action_mode` | フォルダを移動 | `moveAllBookmark` | — |
| `bookmark_action_mode` | ブックマークの削除 | `deleteAllBookmark` | — |
| `bookmark_folder_menu` | 新しいタブで全て開く | `openAllNew` | — |
| `bookmark_folder_menu` | バックグラウンドで全て開く | `openAllBg` | — |
| `bookmark_folder_menu` | ブックマークの編集 | `editBookmark` | — |
| `bookmark_folder_menu` | フォルダを移動 | `moveBookmark` | — |
| `bookmark_folder_menu` | 上へ移動 | `moveUp` | — |
| `bookmark_folder_menu` | 下へ移動 | `moveDown` | — |
| `bookmark_folder_menu` | ブックマークの削除 | `deleteBookmark` | — |
| `bookmark_multiselect_menu` | 新しいタブで全て開く | `openAllNew` | — |
| `bookmark_multiselect_menu` | バックグラウンドで全て開く | `openAllBg` | — |
| `bookmark_multiselect_menu` | フォルダを移動 | `moveAllBookmark` | — |
| `bookmark_multiselect_menu` | ブックマークの削除 | `deleteAllBookmark` | — |
| `bookmark_site_menu` | 開く | `open` | — |
| `bookmark_site_menu` | 新しいタブで開く | `openNew` | — |
| `bookmark_site_menu` | バックグラウンドで開く | `openBg` | — |
| `bookmark_site_menu` | 新しいタブで右に開く | `openNewRight` | — |
| `bookmark_site_menu` | バックグラウンドで右に開く | `openBgRight` | — |
| `bookmark_site_menu` | 共有 | `share` | — |
| `bookmark_site_menu` | URLをコピー | `copyUrl` | — |
| `bookmark_site_menu` | ホーム画面へ追加 | `addToHome` | — |
| `bookmark_site_menu` | ブックマークの編集 | `editBookmark` | — |
| `bookmark_site_menu` | フォルダを移動 | `moveBookmark` | — |
| `bookmark_site_menu` | 上へ移動 | `moveUp` | — |
| `bookmark_site_menu` | 下へ移動 | `moveDown` | — |
| `bookmark_site_menu` | ブックマークの削除 | `deleteBookmark` | — |
| `download_action_mode` | 削除 | `delete` | — |
| `download_action_mode` | リストから削除 | `deleteFromList` | — |
| `history` | 検索 | `search_history` | — |
| `history` | 履歴の全削除 | `delete_all_histories` | — |
| `history` | 表示中の履歴を全削除 | `delete_all_displayed_item` | — |
| `history` | ファビコンの全削除 | `delete_all_favicon` | — |
| `history_action_mode` | 履歴の削除 | `deleteSelectedHistories` | — |
| `history_action_mode` | 新しいタブで全て開く | `openAllNew` | — |
| `history_action_mode` | バックグラウンドで全て開く | `openAllBg` | — |
| `recycler_menu` | 上へ移動 | `moveUp` | — |
| `recycler_menu` | 下へ移動 | `moveDown` | — |
| `recycler_menu` | 削除 | `delete` | — |
