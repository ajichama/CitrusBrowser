# ロードマップ（要望の候補）

更新日: 2026-12-30（版ごとの計画を見直し、すべての Issue を Milestone に入れた。同じ日に、1.2.2 以降の割り当てと 1.3.0 の作業を見直した）。2026-11-26 に進める順番を見直し。2026-11-20 に一次資料で再精査。現代のブラウザ（Firefox・Vivaldi・Brave・Chrome 等）との比較調査を元にした、今後の機能の候補です。需要と実装量を見て、着手するかを決めます。

各候補は GitHub の Issue に登録しました（2026-11-20）。表の番号の右の # が Issue の番号です。議論や優先度の変更は Issue で行います。

## 方向性と版ごとの計画（2026-12-30 見直し）

Yuzu Browser の後継として「自分好みに組み替えられるブラウザ」を軸にします（拡張機能を使える Gecko 版も視野に残す）。Yuzu の操作感を損なわないよう、既定の動きは変えずに、設定で選べる形を基本にします。計画は [#30](https://github.com/ajichama/CitrusBrowser/issues/30) にもまとめています。

### 進め方

- **版番号**: 大きな仕様の変更や大きな機能の追加はメジャー（2.0.0 など）、新しい機能・改善・中規模の更新はマイナー（1.3.0 など）、修正だけはパッチ（1.2.1 など）にします。
- **不具合はパッチの版で順に直し、新しい機能・デザインの改善・コードの近代化はマイナーの版にまとめます。** パッチの版を終えてから、次のマイナーの版の変更を始めます。
- **版の範囲は GitHub の Milestone で決めます。** 開いている Issue は、まとめの [#30](https://github.com/ajichama/CitrusBrowser/issues/30) を除いて、どれか1つの Milestone に入れます。範囲を確定するのは次の版だけで、その先は目安です。版を公開するたびに見直します。
- 範囲を決めた後に届いた報告は、安全性・データの消失・その版の変更による退行を除いて、後の版で扱います。
- まとめの Issue は、着手する版で子の Issue に分けます。
- 要望は、近代化する画面やコードに近いものを、同じ版で一緒に入れます。
- パッチの版の不具合は、試作して大きな作り替えが要ると分かったら、マイナーの版へ移します。
- 報告者の返事を待つ Issue は、返事がないまま2週間たったら閉じます（情報が届いたら開き直します）。
- 作業の重さは、小＝1つの画面や数個のファイル、中＝複数の画面やモジュールにまたがるか実機での確認が要る、大＝保存の形式やアプリ全体に及ぶ、です。

### 版ごとの計画

| 版 | テーマ | 内容 |
|---|---|---|
| [1.2.1](https://github.com/ajichama/CitrusBrowser/milestone/8) | 不具合 | [#209](https://github.com/ajichama/CitrusBrowser/issues/209) 検索エンジンの URL の変更が反映されない・[#117](https://github.com/ajichama/CitrusBrowser/issues/117) 引っ張って更新と縦のスワイプ・[#68](https://github.com/ajichama/CitrusBrowser/issues/68) 暗いテーマのプライベートタブのアイコン・[#185](https://github.com/ajichama/CitrusBrowser/issues/185) ユーザースクリプトの順番・[#70](https://github.com/ajichama/CitrusBrowser/issues/70) リソース割り込み・[#115](https://github.com/ajichama/CitrusBrowser/issues/115) 黒い背景に黒い文字・[#225](https://github.com/ajichama/CitrusBrowser/pull/225) プライベートモードの状態と、設定から戻った後の前のページ |
| [1.2.2](https://github.com/ajichama/CitrusBrowser/milestone/9) | 不具合 | [#226](https://github.com/ajichama/CitrusBrowser/issues/226) ファストバックがオンのときのメモリ・[#220](https://github.com/ajichama/CitrusBrowser/issues/220) 1画面に収まるページの引っ張って更新・[#237](https://github.com/ajichama/CitrusBrowser/issues/237) 空にした画像の空間・[#184](https://github.com/ajichama/CitrusBrowser/issues/184) Service Worker の通信に広告ブロックが働かない（この順） |
| [1.2.3](https://github.com/ajichama/CitrusBrowser/milestone/10) | 速さ | [#24](https://github.com/ajichama/CitrusBrowser/issues/24) 計測の仕組み・[#126](https://github.com/ajichama/CitrusBrowser/issues/126) ユーザースクリプトの重さ・[#127](https://github.com/ajichama/CitrusBrowser/issues/127) 大きな通販のサイトの重さ |
| [1.3.0](https://github.com/ajichama/CitrusBrowser/milestone/7) | 土台の作り直しとデザインの第1段、新しい機能 | 下の「1.3.0 の作業」 |
| [1.4.0](https://github.com/ajichama/CitrusBrowser/milestone/11) | 操作と設定 | [#66](https://github.com/ajichama/CitrusBrowser/issues/66)・[#45](https://github.com/ajichama/CitrusBrowser/issues/45)・[#48](https://github.com/ajichama/CitrusBrowser/issues/48)・[#49](https://github.com/ajichama/CitrusBrowser/issues/49)・[#67](https://github.com/ajichama/CitrusBrowser/issues/67)・[#78](https://github.com/ajichama/CitrusBrowser/issues/78)・[#72](https://github.com/ajichama/CitrusBrowser/issues/72)・[#2](https://github.com/ajichama/CitrusBrowser/issues/2) ピクチャーインピクチャー・[#52](https://github.com/ajichama/CitrusBrowser/issues/52) フローティングツールバーの見た目・[#148](https://github.com/ajichama/CitrusBrowser/issues/148) UA の一覧からの編集・[#169](https://github.com/ajichama/CitrusBrowser/issues/169) ユーザースクリプトの編集画面の文字・[#240](https://github.com/ajichama/CitrusBrowser/issues/240) リソース割り込みの置き換え先の URL、[#233](https://github.com/ajichama/CitrusBrowser/issues/233) 設定と操作の画面のデザイン、近代化の続き（`legacy`） |
| [1.5.0](https://github.com/ajichama/CitrusBrowser/milestone/12) | タブとブックマーク | タブの保存の形式（下の「1.5.0 の最初の作業」）・[#65](https://github.com/ajichama/CitrusBrowser/issues/65)・[#47](https://github.com/ajichama/CitrusBrowser/issues/47)・[#51](https://github.com/ajichama/CitrusBrowser/issues/51)・[#80](https://github.com/ajichama/CitrusBrowser/issues/80)・[#41](https://github.com/ajichama/CitrusBrowser/issues/41)・[#57](https://github.com/ajichama/CitrusBrowser/issues/57)・[#74](https://github.com/ajichama/CitrusBrowser/issues/74)、[#234](https://github.com/ajichama/CitrusBrowser/issues/234) タブの一覧のデザイン、近代化の続き（`browser`・`app`） |
| [2.0.0](https://github.com/ajichama/CitrusBrowser/milestone/13) | 大きな変更 | [#29](https://github.com/ajichama/CitrusBrowser/issues/29) デザインの統一の完了・[#28](https://github.com/ajichama/CitrusBrowser/issues/28) 近代化の完了・[#6](https://github.com/ajichama/CitrusBrowser/issues/6) タブグループ・[#5](https://github.com/ajichama/CitrusBrowser/issues/5) Cookie の分離・[#56](https://github.com/ajichama/CitrusBrowser/issues/56) サイトの情報 |
| [候補](https://github.com/ajichama/CitrusBrowser/milestone/14) | 版は未定 | [#1](https://github.com/ajichama/CitrusBrowser/issues/1)・[#4](https://github.com/ajichama/CitrusBrowser/issues/4)・[#9](https://github.com/ajichama/CitrusBrowser/issues/9)・[#79](https://github.com/ajichama/CitrusBrowser/issues/79)・[#109](https://github.com/ajichama/CitrusBrowser/issues/109)・[#119](https://github.com/ajichama/CitrusBrowser/issues/119)・[#128](https://github.com/ajichama/CitrusBrowser/issues/128)・[#129](https://github.com/ajichama/CitrusBrowser/issues/129)・[#147](https://github.com/ajichama/CitrusBrowser/issues/147)・[#149](https://github.com/ajichama/CitrusBrowser/issues/149)・[#168](https://github.com/ajichama/CitrusBrowser/issues/168)・[#176](https://github.com/ajichama/CitrusBrowser/issues/176)・[#177](https://github.com/ajichama/CitrusBrowser/issues/177)・[#195](https://github.com/ajichama/CitrusBrowser/issues/195) |

- ツールバーが隠れないサイト（[#195](https://github.com/ajichama/CitrusBrowser/issues/195)）は、一般的なブラウザと同じ動きと分かったので、要望に変えて候補へ移しました。
- 1.2.3 は、直すものが見つかったときだけ出します。[#126](https://github.com/ajichama/CitrusBrowser/issues/126)・[#127](https://github.com/ajichama/CitrusBrowser/issues/127) は再現していません。計測しても再現しなければ候補へ移し、1.3.0 を先に進めます。計測の仕組みは、1.3.0 の作り直しの前後の比較にも使います。
- PDF の表示（[#168](https://github.com/ajichama/CitrusBrowser/issues/168)）は、`androidx.pdf` の安定版が出たら版を決めます（2026-12-30 の時点で 1.0.0-beta01）。

### 1.3.0 の作業

1. **不具合がくり返す3か所の作り直し**: 条件を足して直すことを重ねず、状態の持ち方から改めます。
   - タブとページの状態（[#230](https://github.com/ajichama/CitrusBrowser/issues/230)）: タブを切り替えて戻った後に「戻る」を押すと、前のページを読み込み直す。切り替えのたびにページを画面から外す作りを改めて直す。裏のタブのメモリと、動画・音・文字の入力への影響を先に測る。ほかの変更と混ぜず、最初に入れる。
   - 設定の画面から戻ったときの当て直し（[#231](https://github.com/ajichama/CitrusBrowser/issues/231)）
   - テーマの色の決め方（[#232](https://github.com/ajichama/CitrusBrowser/issues/232)。下のデザインの前に行う）
2. **近代化の第2弾**（[#210](https://github.com/ajichama/CitrusBrowser/issues/210)）: ブックマーク → 履歴 → 検索の順に legacy-kapt を外す。今の動きを守るテストを先に置く。
3. **デザインの第1段**: 今の画面と変更の案を並べて方針を決めてから進める。[#211](https://github.com/ajichama/CitrusBrowser/issues/211) ダイアログ・スイッチ・ボタンを Material 3 にそろえる（1.3.0 は共通のダイアログ・主画面・ブックマーク・履歴・検索。設定と操作の画面は 1.4.0、タブの一覧は 1.5.0）・[#212](https://github.com/ajichama/CitrusBrowser/issues/212) 端末の壁紙の色（既定はオフ）・[#46](https://github.com/ajichama/CitrusBrowser/issues/46) 並べ替えの最中の表示・[#110](https://github.com/ajichama/CitrusBrowser/issues/110) ピン留めのアイコン
4. **機能**: [#3](https://github.com/ajichama/CitrusBrowser/issues/3) タブのミュート・[#7](https://github.com/ajichama/CitrusBrowser/issues/7) GPC（できるかを先に確かめる）・[#194](https://github.com/ajichama/CitrusBrowser/issues/194) 画面の点灯の切り替え・[#213](https://github.com/ajichama/CitrusBrowser/issues/213) 報告に使う情報のコピー・[#214](https://github.com/ajichama/CitrusBrowser/issues/214) 検索の結果を開く位置・[#215](https://github.com/ajichama/CitrusBrowser/issues/215) まとめて開くボタン・[#50](https://github.com/ajichama/CitrusBrowser/issues/50) ブックマークの画面のメニュー・[#229](https://github.com/ajichama/CitrusBrowser/issues/229) ブックマークの追加の画面のフォルダ・[#238](https://github.com/ajichama/CitrusBrowser/issues/238) リソース割り込みの置き換え先（リソース割り込みの近代化と一緒に）
5. **確認と公開**: 実機での確認、Google Play での配信、GitHub での公開

### 1.5.0 の最初の作業

タブの保存の形式を、2.0.0 のタブグループ（[#6](https://github.com/ajichama/CitrusBrowser/issues/6)）と Cookie の分離（[#5](https://github.com/ajichama/CitrusBrowser/issues/5)）まで見込んで決めます。タブの一覧を作り直した後に、もう一度作り直すことを防ぐためです。

### コードの近代化

古い仕組みに残っている部分を段階的に移します（[#28](https://github.com/ajichama/CitrusBrowser/issues/28)）。目的は、今後の Android とビルドの道具で動き続けることと、直しやすくして不具合を減らすことです。書き換えだけで速くなるとは見込まず、速さは計測（[#24](https://github.com/ajichama/CitrusBrowser/issues/24)）で原因を見つけて直します。

- Data Binding をやめて legacy-kapt を外すことを先に進めます。依存される側から `bookmark` → `history` → `search` → `legacy` → `browser` → `app` の順です。
- Java から Kotlin への書き換えは一括で行わず、触った箇所の周りから進めます。
- 2.0.0 での完了（[#28](https://github.com/ajichama/CitrusBrowser/issues/28)）は、legacy-kapt をすべて外し、非推奨になった仕組みの利用を解消するまでとします。残りの Java は触ったときに移し、2.0.0 の条件にはしません。
- 移す前に、今の動きを守るテストを置きます。

### 対応する Android の下限

Android 10（API 29）が最終の下限です（1.0.x は Android 7.0、1.1.x は Android 8.0、1.2.0 から Android 10。[#71](https://github.com/ajichama/CitrusBrowser/issues/71)）。Chrome と WebView は、Android 10 以上でしか更新されなくなりました。対象外になった端末でも、それまでの版はそのまま使えます（GitHub Releases に残します）。

### Google Play

一般公開は、版の計画と並行して進めます。クローズドテストの参加者が12人以上集まる → 14日間続けて参加してもらう → 本番の申請 → 一般公開、の順です。

## 実装済み（2026-11-20）

- Cookie 同意バナー・迷惑要素のリストを、無効の購読候補として追加（uBlock filters の Cookie Notices・Annoyances、EasyList Cookie List。破棄行はそれぞれ 2,406行中1行・3,449行中27行・28,220行中6行）
- ページ翻訳の https 化
- ページ情報: 接続（https と証明書の発行者。警告を無視して進んだホストではその旨）、このページで遮断した数
- サイト単位のデータ消去（手動、またはタブを閉じたら自動。サイトごとに選択）。エミュレーターで、Cookie と localStorage が消えることを確認済み
- uBO の追加のフィルタリスト4つと、URL の追跡用パラメータを消すリスト（[#8](https://github.com/ajichama/CitrusBrowser/issues/8)、1.2.0。urlhaus は大きすぎるため入れていない）

## 候補

本体は minSdk 29 です（2026-11-20 に 23 から 24 へ、1.1.0 で 26 へ、1.2.0 で 29 へ変更。最終の下限は上の「対応する Android の下限」）。androidx.webkit は今は 1.15.0 で、1.16 以降の機能が必要になった時点で更新します。WebView の機能は、端末の WebView の版によっても使えるかが変わります（Android 6 の WebView は 106、Android 7 は 119、Android 8・9 は 138 で更新が止まる）。

| 番号 | 機能 | 内容 | WebView での実現性 | 実装量 | 利便性への影響 |
|---|---|---|---|---|---|
| 4 [#1](https://github.com/ajichama/CitrusBrowser/issues/1) | HTTPS 優先モード | http のページを https で開き、失敗したら http に戻す | 主文書の URL の書き換えで可（WebView に専用の設定はない） | 中 | 古いサイトで開くのが遅くなる場合がある。初期値はオフを想定 |
| 5 [#2](https://github.com/ajichama/CitrusBrowser/issues/2) | ピクチャーインピクチャー | 動画の全画面表示から PiP に切り替える | onShowCustomView と Activity の PiP の組み合わせで可 | 小〜中 | なし（利用者の操作で切り替える） |
| 6a [#3](https://github.com/ajichama/CitrusBrowser/issues/3) | タブのミュート | タブごとに音を消す | MUTE_AUDIO（webkit 1.15.0 で可、WebView 122 以降） | 小 | なし |
| 6b [#4](https://github.com/ajichama/CitrusBrowser/issues/4) | メディア通知とバックグラウンド再生 | 通知から再生・停止。画面を消しても再生を続ける | JS で再生状態を拾い、Media3 で通知を出す（条件付きで可。minSdk 24 なので Media3 1.12 以降も使える） | 中 | 電池の消費が増える。初期値はオフを想定 |
| 8a [#5](https://github.com/ajichama/CitrusBrowser/issues/5) | プロファイル・プライベートタブの Cookie 分離 | ログイン状態をプロファイルごとに分ける | MULTI_PROFILE（webkit 1.9 以降で可、WebView 119 以降。minSdk とは関係しない） | 大 | 既存のタブの保存形式に影響する。移行の設計が必要 |
| 8b [#6](https://github.com/ajichama/CitrusBrowser/issues/6) | タブグループ | タブをまとめて名前を付ける | 可（UI とタブの保存形式の拡張） | 大 | タブの保存形式に版付けが必要。タブの復元を壊さないこと |
| 9 [#7](https://github.com/ajichama/CitrusBrowser/issues/7) | Global Privacy Control | サイトに「追跡しないで」を伝える | Profile の addCustomHeader（webkit 1.15.0 で可、WebView 142 以降）で全リクエストにヘッダーを付けられる。Sec- で始まるヘッダー（Sec-GPC）を付けられるかは未確認 | 小 | なし |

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
