# ロードマップ（要望の候補）

更新日: 2026-12-25（1.2.0 の範囲を決めた）。2026-12-10 に 1.1.0 の範囲を、安全性の修正とデータの保全に絞った。2026-12-04 に開いている Issue をすべて見直し、進める順番と、対応する Android の下限の段階を決めた。2026-11-26 に進める順番を見直し。2026-11-20 に一次資料で再精査。現代のブラウザ（Firefox・Vivaldi・Brave・Chrome 等）との比較調査を元にした、今後の機能の候補です。需要と実装量を見て、着手するかを決めます。

各候補は GitHub の Issue に登録しました（2026-11-20）。表の番号の右の # が Issue の番号です。議論や優先度の変更は Issue で行います。

## 方向性と進める順番（2026-12-25 見直し）

Yuzu Browser の後継として「自分好みに組み替えられるブラウザ」を軸にします（拡張機能を使える Gecko 版も視野に残す）。Yuzu の操作感を損なわないよう、既定の動きは変えずに、設定で選べる形を基本にします。進める順番は [#30](https://github.com/ajichama/CitrusBrowser/issues/30) にもまとめています。

2026-11-28 以降は、利用者から届いた不具合と要望を優先して直してきました（1.0.10〜1.0.16）。1.0.16 の後は、安全性の修正と、変更のたびに動く自動テスト（CI）の整備を進めました。1.1.0 の範囲は安全性の修正とデータの保全に絞り、1.1.1〜1.1.4 では届いた不具合を直しました。その間、前からある要望には着手していないため、1.2.0 では不具合の修正・前からある要望・基盤の整理を組み合わせます。

### 進め方

- **版番号**: 大きな仕様の変更や大きな機能の追加はメジャー（2.0.0 など）、新しい機能・改善・中規模の更新はマイナー（1.1.0 など）、修正だけはパッチ（1.0.14 など）にします。
- **急ぐ不具合はパッチの版で直し、そのほかの不具合と、新しい機能・改善は次のマイナーの版にまとめます。** マイナーの版ごとに下の順番を先頭から進め、新しい要望ばかりを先に進めて、前からある Issue が取り残されないようにします。
- **版の範囲は GitHub の Milestone で決めます。** 範囲を決めた後に届いた報告は、安全性・データの消失・その版の変更による退行を除いて、次の版で扱います。
- 報告者の返事を待つ Issue は、返事がないまま2週間たったら閉じます（情報が届いたら開き直します）。
- 作業の重さは、小＝1つの画面や数個のファイル、中＝複数の画面やモジュールにまたがるか実機での確認が要る、大＝保存の形式やアプリ全体に及ぶ、です。

### 対応する Android の下限（段階的に引き上げる）

最終的には Android 10（API 29）を下限にします。Chrome と WebView は、Android 10 以上でしか更新されなくなりました（Android 8・9 は 2025年夏の版、Android 7 は 2023年の版で止まっています）。古い WebView はセキュリティの修正が届かず、新しいサイトで表示が崩れることも増えていきます。一度に上げると影響が大きいため、版を分けて段階的に上げます。

| 版 | 下限 | 理由 |
|---|---|---|
| 1.0.x | Android 7.0（API 24） | |
| 1.1.x | Android 8.0（API 26） | Android 7 の WebView は 2023年の版で更新が止まっている。GeckoView の下限とも揃う |
| 1.2.0（今） | Android 10（API 29） | Android 8・9 の WebView も更新が止まっている。WebView が更新され続ける端末だけにする |

- 下限を上げる1つ前の版のリリースノートで、次の版から対象外になる Android の版を予告します。対象外になった端末でも、それまでの版はそのまま使えます（GitHub Releases に残します）。
- 各段階の前に、新しい下限の Android で動作を確かめます。
- 1.2.0 での引き上げは、1.1.3 のリリースノートで予告しました。下限を上げて不要になった古い Android 向けの分岐は、1.2.0 であわせて整理しました（[#71](https://github.com/ajichama/CitrusBrowser/issues/71)）。

### 順番

1. **1.2.0: 下限を Android 10 へ、不具合の修正と、前からある要望**（[Milestone 1.2.0](https://github.com/ajichama/CitrusBrowser/milestone/3)）
   - 不具合: [#154](https://github.com/ajichama/CitrusBrowser/issues/154)「Webバー」がページの先頭に重なる・[#175](https://github.com/ajichama/CitrusBrowser/issues/175) Android 16 で、キーの「戻る」を押すとページが2つ戻る・[#190](https://github.com/ajichama/CitrusBrowser/issues/190) Android 16・17 で、「戻るボタンの長押し」に割り当てた操作が動かない・[#193](https://github.com/ajichama/CitrusBrowser/issues/193) 暗いテーマで、フォルダの一覧の文字が黒い・[#197](https://github.com/ajichama/CitrusBrowser/issues/197) 広告ブロックの一覧へ取り込む画面で、画面が作り直されると落ちる
   - 機能: [#172](https://github.com/ajichama/CitrusBrowser/issues/172) フィルタの更新中の表示・[#69](https://github.com/ajichama/CitrusBrowser/issues/69) 起動し直した後も、タブごとのスクリプト・画像の切り替えを保つ（中）・[#8](https://github.com/ajichama/CitrusBrowser/issues/8) 追加のフィルタリスト（小）
   - 基盤: [#71](https://github.com/ajichama/CitrusBrowser/issues/71) 下限を Android 10 へ・[#178](https://github.com/ajichama/CitrusBrowser/issues/178) コードの近代化の第1弾（広告ブロック・ダウンロード・共通の画面部品から legacy-kapt を外す）
2. **その次のマイナーの版**
   - 不具合の報告に使う情報（版・Android・設定）のコピー
   - 軽くて効果のある機能: [#7](https://github.com/ajichama/CitrusBrowser/issues/7) GPC（小）→ [#3](https://github.com/ajichama/CitrusBrowser/issues/3) タブのミュート（小）→ [#2](https://github.com/ajichama/CitrusBrowser/issues/2) PiP（小〜中）
3. **Yuzu の利用者からの要望**（その後のマイナーの版で、少しずつ）
   - 操作の設定: [#66](https://github.com/ajichama/CitrusBrowser/issues/66) 細かな改善（まとめ）・[#45](https://github.com/ajichama/CitrusBrowser/issues/45) 長押しで有効・無効と名前の変更（中）・[#48](https://github.com/ajichama/CitrusBrowser/issues/48) 操作のアイコンを選ぶ（小〜中）・[#49](https://github.com/ajichama/CitrusBrowser/issues/49) 確認のダイアログを出してから実行（小）・[#67](https://github.com/ajichama/CitrusBrowser/issues/67) クイックコントロールの左右で別の操作（中）
   - タブ: [#65](https://github.com/ajichama/CitrusBrowser/issues/65) タブを開く位置（中）・[#47](https://github.com/ajichama/CitrusBrowser/issues/47) タブのすぐ上に閉じるボタン（中）・[#51](https://github.com/ajichama/CitrusBrowser/issues/51) タブの一覧の強化（まとめ、大）
   - 表示: [#52](https://github.com/ajichama/CitrusBrowser/issues/52) フローティングツールバーの見た目（小〜中）・[#57](https://github.com/ajichama/CitrusBrowser/issues/57) ページ内検索のバーの位置（小）・[#68](https://github.com/ajichama/CitrusBrowser/issues/68) 暗いテーマのプライベートタブのアイコン（小）・[#46](https://github.com/ajichama/CitrusBrowser/issues/46) 並べ替えの最中のボタンの見た目（小）
   - そのほか: [#50](https://github.com/ajichama/CitrusBrowser/issues/50) ブックマークの画面から追加・インポート・エクスポート（小）・[#41](https://github.com/ajichama/CitrusBrowser/issues/41) 長押しの並べ替えをほかの一覧へ（中）・[#70](https://github.com/ajichama/CitrusBrowser/issues/70) リソース割り込み（中）
4. **計測と中くらいの機能**（マイナーの版）: [#24](https://github.com/ajichama/CitrusBrowser/issues/24) 性能の計測（中）の後に、[#1](https://github.com/ajichama/CitrusBrowser/issues/1) HTTPS 優先・[#4](https://github.com/ajichama/CitrusBrowser/issues/4) メディア通知・[#9](https://github.com/ajichama/CitrusBrowser/issues/9) の小さな候補から選ぶ
5. **[#28](https://github.com/ajichama/CitrusBrowser/issues/28) コードの近代化（大）の続き**（1.2.0 の後の版で、少しずつ）。Data Binding をやめて legacy-kapt を外すことを先に進め、依存される側のモジュールから順に、`app` を最後に外す。Java から Kotlin への書き換えは一括で行わず、触った箇所の周りだけにする。一度に全体を書き換えず、機能の領域（タブ、ツールバーと設定、ブックマークとダウンロードなど）ごとに、守る動作のテストを先に置いてから整理し、その領域の不具合と要望に進む
6. **大きな作業**: [#29](https://github.com/ajichama/CitrusBrowser/issues/29) Material 3 の統一（大、議論の後）・[#6](https://github.com/ajichama/CitrusBrowser/issues/6) タブグループ（大）・[#5](https://github.com/ajichama/CitrusBrowser/issues/5) Cookie の分離（大）・[#56](https://github.com/ajichama/CitrusBrowser/issues/56) URL 欄のアイコンからサイトの情報と設定（大）

新しく届いて、順番をまだ決めていないもの:

- 不具合: [#115](https://github.com/ajichama/CitrusBrowser/issues/115) 暗いテーマの文字・[#117](https://github.com/ajichama/CitrusBrowser/issues/117) 引っ張って更新と縦のスワイプ・[#126](https://github.com/ajichama/CitrusBrowser/issues/126) ユーザースクリプトの重さ・[#127](https://github.com/ajichama/CitrusBrowser/issues/127) 大きな通販のサイトの重さ
- 要望: [#72](https://github.com/ajichama/CitrusBrowser/issues/72)・[#74](https://github.com/ajichama/CitrusBrowser/issues/74)・[#78](https://github.com/ajichama/CitrusBrowser/issues/78)・[#79](https://github.com/ajichama/CitrusBrowser/issues/79)・[#80](https://github.com/ajichama/CitrusBrowser/issues/80)・[#109](https://github.com/ajichama/CitrusBrowser/issues/109)・[#110](https://github.com/ajichama/CitrusBrowser/issues/110)・[#119](https://github.com/ajichama/CitrusBrowser/issues/119)・[#128](https://github.com/ajichama/CitrusBrowser/issues/128)・[#129](https://github.com/ajichama/CitrusBrowser/issues/129)・[#148](https://github.com/ajichama/CitrusBrowser/issues/148)・[#149](https://github.com/ajichama/CitrusBrowser/issues/149)・[#168](https://github.com/ajichama/CitrusBrowser/issues/168)・[#169](https://github.com/ajichama/CitrusBrowser/issues/169)・[#176](https://github.com/ajichama/CitrusBrowser/issues/176)・[#177](https://github.com/ajichama/CitrusBrowser/issues/177)

Google Play の公開は並行して進めます。

## 実装済み（2026-11-20）

- Cookie 同意バナー・迷惑要素のリストを、無効の購読候補として追加（uBlock filters の Cookie Notices・Annoyances、EasyList Cookie List。破棄行はそれぞれ 2,406行中1行・3,449行中27行・28,220行中6行）
- ページ翻訳の https 化
- ページ情報: 接続（https と証明書の発行者。警告を無視して進んだホストではその旨）、このページで遮断した数
- サイト単位のデータ消去（手動、またはタブを閉じたら自動。サイトごとに選択）。エミュレーターで、Cookie と localStorage が消えることを確認済み

## 候補

本体は minSdk 29 です（2026-11-20 に 23 から 24 へ、1.1.0 で 26 へ、1.2.0 で 29 へ変更。理由は上の「対応する Android の下限」）。androidx.webkit は今は 1.15.0 で、1.16 以降の機能が必要になった時点で更新します。WebView の機能は、端末の WebView の版によっても使えるかが変わります（Android 6 の WebView は 106、Android 7 は 119、Android 8・9 は 138 で更新が止まる）。

| 番号 | 機能 | 内容 | WebView での実現性 | 実装量 | 利便性への影響 |
|---|---|---|---|---|---|
| 4 [#1](https://github.com/ajichama/CitrusBrowser/issues/1) | HTTPS 優先モード | http のページを https で開き、失敗したら http に戻す | 主文書の URL の書き換えで可（WebView に専用の設定はない） | 中 | 古いサイトで開くのが遅くなる場合がある。初期値はオフを想定 |
| 5 [#2](https://github.com/ajichama/CitrusBrowser/issues/2) | ピクチャーインピクチャー | 動画の全画面表示から PiP に切り替える | onShowCustomView と Activity の PiP の組み合わせで可 | 小〜中 | なし（利用者の操作で切り替える） |
| 6a [#3](https://github.com/ajichama/CitrusBrowser/issues/3) | タブのミュート | タブごとに音を消す | MUTE_AUDIO（webkit 1.15.0 で可、WebView 122 以降） | 小 | なし |
| 6b [#4](https://github.com/ajichama/CitrusBrowser/issues/4) | メディア通知とバックグラウンド再生 | 通知から再生・停止。画面を消しても再生を続ける | JS で再生状態を拾い、Media3 で通知を出す（条件付きで可。minSdk 24 なので Media3 1.12 以降も使える） | 中 | 電池の消費が増える。初期値はオフを想定 |
| 8a [#5](https://github.com/ajichama/CitrusBrowser/issues/5) | プロファイル・プライベートタブの Cookie 分離 | ログイン状態をプロファイルごとに分ける | MULTI_PROFILE（webkit 1.9 以降で可、WebView 119 以降。minSdk とは関係しない） | 大 | 既存のタブの保存形式に影響する。移行の設計が必要 |
| 8b [#6](https://github.com/ajichama/CitrusBrowser/issues/6) | タブグループ | タブをまとめて名前を付ける | 可（UI とタブの保存形式の拡張） | 大 | タブの保存形式に版付けが必要。タブの復元を壊さないこと |
| 9 [#7](https://github.com/ajichama/CitrusBrowser/issues/7) | Global Privacy Control | サイトに「追跡しないで」を伝える | Profile の addCustomHeader（webkit 1.15.0 で可、WebView 142 以降）で全リクエストにヘッダーを付けられる。Sec- で始まるヘッダー（Sec-GPC）を付けられるかは未確認 | 小 | なし |
| 10 [#8](https://github.com/ajichama/CitrusBrowser/issues/8) | uBO が既定で有効にしている追加のリスト | unbreak・quick-fixes・privacy・badware・urlhaus と、URL の追跡用パラメータを消すリストの購読 | 可（購読の候補に加える。破棄行の計測が必要） | 小 | 誤遮断を直すリスト（unbreak・quick-fixes）は利便性を上げる |

ほかの候補（まとめて [#9](https://github.com/ajichama/CitrusBrowser/issues/9)）:

- 未使用タブの自動クローズ
- ページの読み上げ（リーダーモードの本文を TTS で読む）
- リーダーモードの本文抽出を Readability.js（Apache-2.0）に置き換える
- PDF の内蔵表示（androidx.pdf は minSdk 28。1.2.0 で下限が 29 になり、対応するすべての端末で使える）
- デスクトップ表示時の UA と Client Hints の一致（setMobile 等は webkit 1.9 から使え、1.15.0 のままでもほぼ揃えられる。フォームファクタの上書きは webkit 1.16 以降）
- ユーザースクリプトの GM_* API（隔離ワールドへの注入は webkit 1.16 以降。minSdk 24 以上にしたため、webkit の更新で使える）
- Dynamic Color の任意適用
- パスワードの自動入力が動くかの確認と、OS の自動入力の設定への案内
- Custom Tabs の提供元になる（他のアプリから Citrus でページを開く）
- 同期の代わりに、選んだ保存先へ定期的に書き出す
- ダウンロードの前に、ファイル名と保存先を確認する

## WebView では実現できないもの

- 拡張機能（代わりにユーザースクリプトと、GeckoView の別アプリで対応）
- DNS over HTTPS（OS のプライベート DNS を案内する）
- 任意のサイトのパスキー（技術的に不可能なのではなく、Google の承認が必要。Android 14 以降に限られる）
- WebAPK（ショートカットで代替）
- Web Push（サイトからの通知）
- 通信のヘッダーの変更・削除と、応答ヘッダーの書き換え（uBO の csp・header の構文も含む）。ヘッダーの追加は、上の 9 のとおり可能

## 関連する議題

- 広告ブロックの作り方と、minSdk の範囲: [ADBLOCK_STRATEGY.md](ADBLOCK_STRATEGY.md)
