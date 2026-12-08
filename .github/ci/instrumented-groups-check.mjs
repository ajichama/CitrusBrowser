#!/usr/bin/env node
// 本体の計測テストのクラス（app/src/androidTest の @Test を持つファイル）が、
// .github/ci/instrumented-tests.sh の組のどれかに入っているかを確かめる。
// 組に入れ忘れたテストは CI で動かず、通っているように見えてしまうため、ビルドのジョブで先に止める。
// 組に書いた名前に対応するファイルが無いとき（名前の誤り・消したテスト）も止める。
//
//   node .github/ci/instrumented-groups-check.mjs   合わなければ終了コード 1
import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { basename } from 'node:path';

const SCRIPT = '.github/ci/instrumented-tests.sh';
const TEST_ROOT = 'app/src/androidTest/';

const files = execFileSync('git', ['ls-files', TEST_ROOT], { encoding: 'utf8' })
  .split('\n')
  .filter((f) => /\.(kt|java)$/.test(f) && existsSync(f));
const testClasses = files
  .filter((f) => /@Test\b/.test(readFileSync(f, 'utf8')))
  .map((f) => basename(f).replace(/\.(kt|java)$/, ''));

// コメントの行を除いた本文から、組に書いた名前（"組の名前:クラス,クラス" と -e class "$PKG.クラス"）を拾う。
const body = readFileSync(SCRIPT, 'utf8')
  .split(/\r?\n/)
  .filter((line) => !/^\s*#/.test(line));
const grouped = new Set();
for (const line of body) {
  const group = line.match(/^\s*"[^":]+:([A-Za-z0-9_,]+)"\s*$/);
  if (group) group[1].split(',').forEach((name) => grouped.add(name));
  for (const m of line.matchAll(/-e class "\$PKG\.([A-Za-z0-9_]+)"/g)) grouped.add(m[1]);
}

const missing = testClasses.filter((name) => !grouped.has(name));
const unknown = [...grouped].filter((name) => !testClasses.includes(name));

for (const name of missing) console.error(`組に入っていない計測テスト: ${name}（${SCRIPT} の TEST_GROUPS に足す）`);
for (const name of unknown) console.error(`組に書いた名前に対応するテストがありません: ${name}`);
if (missing.length || unknown.length) process.exit(1);
console.log(`計測テストのクラス ${testClasses.length} 件が、すべて組に入っています。`);
