#!/usr/bin/env node
// 機能の一覧（設定の項目・操作・画面・メニュー）を、アプリの定義から抜き出し、
// それぞれにテストのソースが触れているかを調べて、docs/testing/inventory.md と docs/TESTING.md の集計に書く。
//
//   node .github/ci/feature-inventory.mjs           一覧を作り直して書く
//   node .github/ci/feature-inventory.mjs --check   書かれている一覧が今の定義と合っているかだけを確かめる（合わなければ終了コード 1）
//
// 「テストが触れている」は、テストのソースがその設定のキー・操作の番号の名前・画面のクラス・メニューの ID を
// 名前で参照していることだけを意味する。効くことまで確かめているかは、docs/TESTING.md の手で書いた節を見る。
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { dirname } from 'node:path';

const INVENTORY = 'docs/testing/inventory.md';
const TESTING = 'docs/TESTING.md';
const SUMMARY_START = '<!-- 集計の始まり（feature-inventory.mjs が書く） -->';
const SUMMARY_END = '<!-- 集計の終わり -->';

// 本体と同じ保存領域・画面を持たない別のアプリは数えない。
const EXCLUDED = /^(gecko-preview|gecko-ui-probe|module\/gecko)\//;
// 全件をまとめて扱うテスト（個々の項目を確かめるものではない）。触れているかの判定には使わず、集計の注記にする。
const GENERIC_TESTS = ['ActionArraysConsistencyTest', 'SettingsScreensSmokeTest'];

const files = execFileSync('git', ['ls-files'], { encoding: 'utf8' }).split('\n').filter(Boolean);
const read = (path) => readFileSync(path, 'utf8');

// ---- 文字列（日本語を優先し、無ければ既定の言語） ----
const strings = new Map();
function loadStrings(pattern, overwrite) {
  for (const path of files.filter((f) => pattern.test(f) && !EXCLUDED.test(f))) {
    for (const m of read(path).matchAll(/<string\s+name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) {
      if (overwrite || !strings.has(m[1])) strings.set(m[1], cleanText(m[2]));
    }
  }
}
function cleanText(text) {
  return text
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/<[^>]+>/g, '')
    .replace(/\\n/g, ' ')
    .replace(/\\(['"@?])/g, '$1')
    .replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"')
    .replace(/\s+/g, ' ')
    .trim();
}
loadStrings(/\/res\/values\/[^/]+\.xml$/, false);
loadStrings(/\/res\/values-ja\/[^/]+\.xml$/, true);
const label = (value) => {
  if (!value) return '';
  const ref = value.match(/^@string\/(.+)$/);
  return ref ? (strings.get(ref[1]) ?? ref[1]) : cleanText(value);
};

// ---- テストのソース ----
const testFiles = files.filter((f) => /\/src\/(test|androidTest)\/.*\.(kt|java)$/.test(f));
const tests = testFiles
  .map((path) => ({ name: path.split('/').pop().replace(/\.(kt|java)$/, ''), text: read(path) }))
  .filter((t) => !GENERIC_TESTS.includes(t.name));
function touchedBy(patterns) {
  const names = tests.filter((t) => patterns.some((p) => p.test(t.text))).map((t) => t.name);
  return [...new Set(names)].sort();
}
const escape = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

// ---- 設定の項目 ----
// AppPrefs のフィールド名とキーの対応（テストは多くの場合 AppPrefs.<フィールド> で触れる）。
const appPrefsPath = files.find((f) => f.endsWith('/ui/settings/AppPrefs.java'));
const prefField = new Map();
const toolbarIds = new Map();
for (const m of read(appPrefsPath).matchAll(/static final (\w+) (\w+) = new \w+\("([^"]+)"/g)) {
  if (m[1] === 'ToolbarContainer') toolbarIds.set(m[3], m[2]);
  else prefField.set(m[3], m[2]);
}
// ToolbarContainer のキーは「toolbar_<項目>_<バー>」。
const TOOLBAR_PARTS = [
  ['location_l_priority', 'location_landscape_priority'], ['location_priority', 'location_priority'],
  ['location_l', 'location_landscape'], ['location', 'location'], ['size', 'size'], ['visibility', 'visibility'],
];
function settingPatterns(key) {
  // 文字列でキーを書いているテストも数える。ただし「version」のような短い一般的な名前は、関係の無い文字列にも一致するので、
  // 区切りの「_」を含むキーだけにする（それ以外は AppPrefs のフィールドの参照で数える）。
  const patterns = key.includes('_') ? [new RegExp(`"${escape(key)}"`)] : [];
  if (prefField.has(key)) patterns.push(new RegExp(`AppPrefs\\.${escape(prefField.get(key))}\\b`));
  for (const [part, field] of TOOLBAR_PARTS) {
    const m = key.match(new RegExp(`^toolbar_${part}_(\\w+)$`));
    if (m && toolbarIds.has(m[1])) {
      const container = escape(toolbarIds.get(m[1]));
      patterns.push(new RegExp(`AppPrefs\\.${container}\\.${field}\\b`));
      // 位置と表示の条件は、ツールバーの設定をまとめて受け取って変えるテストがあるので、まとめての参照も数える（大きさは数えない）。
      if (field !== 'size') patterns.push(new RegExp(`AppPrefs\\.${container}\\b(?!\\.)`));
      break;
    }
  }
  return patterns;
}

const SCREEN_OF_FILE = {
  'pref_browser_settings.xml': 'pref_browser_settings', 'pref_page_settings.xml': 'pref_page_settings',
  'pref_privacy.xml': 'pref_privacy_settings', 'pref_ui_settings.xml': 'pref_ui_settings',
  'pref_action_settings.xml': 'pref_operation_settings', 'pref_speeddial.xml': 'pref_speed_dial_setting',
  'pref_app_settings.xml': 'pref_app_settings', 'pref_import_export.xml': 'pref_import_export',
};
const CONTAINERS = new Set(['PreferenceScreen', 'PreferenceCategory']);
// 値を持たず、別の画面や処理を開くだけの項目。
const ENTRY_TAGS = new Set(['Preference', 'io.github.ajichama.citrusbrowser.ui.preference.IntentPreference']);

const settings = [];
for (const path of files.filter((f) => /\/src\/main\/res\/xml\/pref_[^/]+\.xml$/.test(f) && !EXCLUDED.test(f)).sort()) {
  const file = path.split('/').pop();
  // 画面の名前は、設定の入口の名前（無ければ、ファイルの一番外の画面の題）。
  let top = SCREEN_OF_FILE[file] ? label(`@string/${SCREEN_OF_FILE[file]}`) : '';
  const stack = [];
  for (const m of read(path).replace(/<!--[\s\S]*?-->/g, '').matchAll(/<(\/?)([A-Za-z][\w.]*)([^>]*?)(\/?)>/g)) {
    const [, closing, tag, attrs, selfClosing] = m;
    if (tag === 'xml') continue;
    const tagName = tag.split('.').pop();
    if (closing) {
      if (CONTAINERS.has(tagName)) stack.pop();
      continue;
    }
    const attr = (name) => attrs.match(new RegExp(`android:${name}="([^"]*)"`))?.[1];
    const title = label(attr('title'));
    if (CONTAINERS.has(tagName)) {
      // 一番外の画面の題は、画面の名前と同じなので、道筋に重ねない。
      const outermost = tagName === 'PreferenceScreen' && stack.length === 0 && !attr('key');
      if (outermost && !top) top = title;
      if (!selfClosing) stack.push(outermost ? '' : title);
      // 鍵のある入れ子の画面は、画面を開く入口として数える。
      if (tagName === 'PreferenceScreen' && attr('key')) {
        settings.push({ screen: [top, ...stack.slice(0, -1)].filter(Boolean).join(' › ') || '設定のトップ', title, key: attr('key'), kind: '入口' });
      }
      continue;
    }
    const key = attr('key');
    if (!key) continue;
    settings.push({
      screen: [top, ...stack].filter(Boolean).join(' › ') || '設定のトップ',
      title: title || key,
      key,
      kind: ENTRY_TAGS.has(tag) ? '入口' : '設定',
    });
  }
}
for (const s of settings) s.tests = touchedBy(settingPatterns(s.key));

// ---- 操作 ----
const actionNames = [...read('legacy/src/main/res/values/arrays_action_list.xml').matchAll(/<item>([^<]+)<\/item>/g)].map((m) => label(m[1]));
const actionIds = [...read('legacy/src/main/res/values/arrays_action_values.xml').matchAll(/<item>([^<]+)<\/item>/g)].map((m) => Number(m[1]));
if (actionNames.length !== actionIds.length) throw new Error('操作の名前と番号の件数が合いません');
const singleAction = read('legacy/src/main/java/io/github/ajichama/citrusbrowser/legacy/action/SingleAction.kt');
const constOf = new Map([...singleAction.matchAll(/const val ([A-Z_0-9]+) = (\d+)/g)].map((m) => [Number(m[2]), m[1]]));
const classOf = new Map([...singleAction.matchAll(/^\s+([A-Z_0-9]+) -> (\w+)\(id, parser\)/gm)].map((m) => [m[1], m[2]]));
const actions = actionIds.map((id, i) => {
  const name = constOf.get(id) ?? String(id);
  const patterns = [new RegExp(`SingleAction\\.${escape(name)}\\b`)];
  if (classOf.has(name)) patterns.push(new RegExp(`\\b${escape(classOf.get(name))}\\b`));
  return { id, title: actionNames[i], name, tests: touchedBy(patterns) };
});

// ---- 画面（Activity） ----
const screens = [];
for (const path of files.filter((f) => f.endsWith('src/main/AndroidManifest.xml') && !EXCLUDED.test(f)).sort()) {
  for (const m of read(path).matchAll(/<activity\b([^>]*)>/g)) {
    const name = m[1].match(/android:name="([^"]+)"/)?.[1];
    if (!name) continue;
    const simple = name.split('.').pop();
    if (screens.some((s) => s.simple === simple)) continue;
    screens.push({ simple, title: label(m[1].match(/android:label="([^"]+)"/)?.[1]) || simple, tests: touchedBy([new RegExp(`\\b${escape(simple)}\\b`)]) });
  }
}
screens.sort((a, b) => a.simple.localeCompare(b.simple));

// ---- メニュー ----
const menus = [];
for (const path of files.filter((f) => /\/src\/main\/res\/menu\/[^/]+\.xml$/.test(f) && !EXCLUDED.test(f)).sort()) {
  const menu = path.split('/').pop().replace(/\.xml$/, '');
  for (const m of read(path).matchAll(/<item\b([^>]*?)\/?>/g)) {
    const id = m[1].match(/android:id="@\+?id\/([^"]+)"/)?.[1];
    if (!id) continue;
    menus.push({ menu, id, title: label(m[1].match(/android:title="([^"]+)"/)?.[1]) || id, tests: touchedBy([new RegExp(`R\\.id\\.${escape(id)}\\b`)]) });
  }
}

// ---- 書き出し ----
const cell = (s) => String(s).replace(/\|/g, '\\|');
const testCell = (list) => (list.length ? list.map((t) => `\`${t}\``).join('、') : '—');
const ratio = (list) => {
  const touched = list.filter((x) => x.tests.length).length;
  return `| ${touched} | ${list.length ? Math.round((touched / list.length) * 100) : 0}% |`;
};
const settingValues = settings.filter((s) => s.kind === '設定');
const settingEntries = settings.filter((s) => s.kind === '入口');

const summary = [
  '| 種類 | 件数 | テストが触れている | 割合 |',
  '|---|---|---|---|',
  `| 設定の項目（値を持つもの） | ${settingValues.length} ${ratio(settingValues)}`,
  `| 設定の入口（別の画面や処理を開く項目） | ${settingEntries.length} ${ratio(settingEntries)}`,
  `| 操作（ボタン・ジェスチャーなどに割り当てるもの） | ${actions.length} ${ratio(actions)}`,
  `| 画面 | ${screens.length} ${ratio(screens)}`,
  `| メニューの項目 | ${menus.length} ${ratio(menus)}`,
  '',
  '全件をまとめて確かめるテストは、上の数に入れていない: 操作の名前・番号・アイコンの対応（`ActionArraysConsistencyTest`、全操作）、設定の全画面が落ちずに開くこと（`SettingsScreensSmokeTest`）。',
].join('\n');

const inventory = [
  '# 機能の一覧と、テストが触れているか',
  '',
  '> このファイルは `node .github/ci/feature-inventory.mjs` で作る。手で直さない。',
  '> 「テストが触れている」は、テストのソースがその設定のキー・操作の名前・画面のクラス・メニューの ID を名前で参照していることだけを示す。',
  '> 効くことまで確かめているかは [TESTING.md](../TESTING.md) を見る。',
  '',
  '## 集計',
  '',
  summary,
  '',
  `## 設定の項目（${settings.length}）`,
  '',
  '| 画面 | 項目 | 種類 | キー | テスト |',
  '|---|---|---|---|---|',
  ...settings.map((s) => `| ${cell(s.screen)} | ${cell(s.title)} | ${s.kind} | \`${s.key}\` | ${testCell(s.tests)} |`),
  '',
  `## 操作（${actions.length}）`,
  '',
  '| 番号 | 名前 | 定義 | テスト |',
  '|---|---|---|---|',
  ...actions.map((a) => `| ${a.id} | ${cell(a.title)} | \`${a.name}\` | ${testCell(a.tests)} |`),
  '',
  `## 画面（${screens.length}）`,
  '',
  '| 画面 | クラス | テスト |',
  '|---|---|---|',
  ...screens.map((s) => `| ${cell(s.title)} | \`${s.simple}\` | ${testCell(s.tests)} |`),
  '',
  `## メニューの項目（${menus.length}）`,
  '',
  '| メニュー | 項目 | ID | テスト |',
  '|---|---|---|---|',
  ...menus.map((m) => `| \`${m.menu}\` | ${cell(m.title)} | \`${m.id}\` | ${testCell(m.tests)} |`),
  '',
].join('\n');

const testing = read(TESTING);
const start = testing.indexOf(SUMMARY_START);
const end = testing.indexOf(SUMMARY_END);
if (start < 0 || end < start) throw new Error(`${TESTING} に集計の目印がありません`);
const newTesting = testing.slice(0, start + SUMMARY_START.length) + '\n' + summary + '\n' + testing.slice(end);

if (process.argv.includes('--check')) {
  let current = '';
  try { current = read(INVENTORY); } catch { /* 無ければ古いものとして扱う */ }
  const normalize = (s) => s.replace(/\r\n/g, '\n');
  if (normalize(current) !== inventory || normalize(testing) !== normalize(newTesting)) {
    console.error('機能の一覧が今の定義と合っていません。node .github/ci/feature-inventory.mjs を実行して、変わったファイルをコミットしてください。');
    process.exit(1);
  }
  console.log('機能の一覧は今の定義と合っています。');
} else {
  mkdirSync(dirname(INVENTORY), { recursive: true });
  writeFileSync(INVENTORY, inventory);
  writeFileSync(TESTING, newTesting);
  console.log(summary);
}
