// Puts the results of both halves together: on GitHub as the page of the run and as red marks, else as text.
import fs from 'node:fs';
import path from 'node:path';
const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Z]:)/, '$1')), out = process.env.OUT || path.join(process.env.BAMBOO_ROOT || path.join(here, '../..'), 'build/core-tests/phone'), read = f => { try { return JSON.parse(fs.readFileSync(path.join(out, 'report', f), 'utf8')); } catch { return null; } };
const halves = [['Pretended phone', read('phone.json')], ['Real pages, with a finger', read('web.json')]], all = halves.flatMap(h => h[1] || []), sure = all.filter(r => r.today === undefined), areas = [...new Set(sure.map(r => r.area))];
const cell = s => String(s).replace(/\|/g, '\\|').replace(/\s*\n\s*/g, ' ').slice(0, 400), fresh = sure.filter(r => !r.ok && !r.known), known = sure.filter(r => !r.ok && r.known), fixed = sure.filter(r => r.ok && r.known), asks = all.filter(r => r.today !== undefined), L = [];
L.push('# Bamboo core tests', '', fresh.length ? `**${fresh.length} new ${fresh.length === 1 ? 'failure' : 'failures'}.** ${sure.length} cases.` : `**No new failure.** ${sure.length} cases, ${known.length} known open.`, '');
for (const [n, l] of halves) if (!l) L.push(`**${n}: did not run.** See the log of the step.`, '');
if (fresh.length) L.push('## New failures', '', '| Case | What should happen | What happened |', '| --- | --- | --- |', ...fresh.map(r => `| ${r.id} | ${cell(r.what)} | ${cell(r.why)} |`), '');
if (fixed.length) L.push('## Fixed: take these lines out of ci/core-tests/known-open.txt', '', ...fixed.map(r => `- ${r.id} (${cell(r.known)})`), '');
if (known.length) L.push('## Known and still open', '', '| Case | Problem | What should happen |', '| --- | --- | --- |', ...known.map(r => `| ${r.id} | ${cell(r.known)} | ${cell(r.what)} |`), '');
L.push('## By area', '', '| Area | Cases | Right | Known open | New failures |', '| --- | --- | --- | --- | --- |', ...areas.map(a => { const l = sure.filter(r => r.area === a); return `| ${a} | ${l.length} | ${l.filter(r => r.ok).length} | ${l.filter(r => !r.ok && r.known).length} | ${l.filter(r => !r.ok && !r.known).length} |`; }), '');
if (asks.length) L.push('## Open questions: what happens today', '', '| Case | Question | Today |', '| --- | --- | --- |', ...asks.map(r => `| ${r.id} | ${cell(r.what)} | ${cell(r.today || r.why)} |`), '');
if (process.env.GITHUB_STEP_SUMMARY) { fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, L.join('\n') + '\n'); fresh.slice(0, 10).forEach(r => console.log(`::error title=${r.id} ${r.what.slice(0, 100)}::${r.why.replace(/\n/g, ' ').slice(0, 500)}`)); }
fs.mkdirSync(path.join(out, 'report'), { recursive: true }); fs.writeFileSync(path.join(out, 'report', 'summary.md'), L.join('\n') + '\n'); if (!process.env.GITHUB_STEP_SUMMARY) console.log(`Written: ${path.join(out, 'report', 'summary.md')}`);
