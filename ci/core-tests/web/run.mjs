// Runs all page cases, a few phones side by side, and writes report/web.json and report/junit-web.xml.
//   node run.mjs            all cases; known open bugs are listed but do not fail the run
//   ONLY=W-1,H- node run.mjs    only these
import fs from 'node:fs';
import path from 'node:path';
import { serve, browser, Hand, cases, OUT, Wrong } from './kit.mjs';
import './schedule.mjs';
import './screens.mjs';
import './edge.mjs';

const here = path.dirname(new URL(import.meta.url).pathname), report = path.join(OUT, 'report'), only = (process.env.ONLY || '').split(',').filter(Boolean), strict = process.env.KNOWN === 'strict';
const known = Object.fromEntries((fs.existsSync(path.join(here, '../known-open.txt')) ? fs.readFileSync(path.join(here, '../known-open.txt'), 'utf8') : '').split('\n').map(l => l.replace(/#.*/, '').trim()).filter(Boolean).map(l => [l.split(/\s+/)[0], l.split(/\s+/).slice(1).join(' ')]));
const todo = cases.filter(c => !only.length || only.some(o => c.id.startsWith(o))), out = [], site = await serve(), b = await browser(), N = Math.min(+(process.env.HANDS || 4), todo.length);

async function one(h, c) {
  const t = Date.now(); h.errors = []; h.toasts = []; h.acts = []; let why = '', today;
  const late = new Promise((_, no) => setTimeout(() => no(new Wrong('it took longer than 60 seconds')), 60000).unref());
  try { const r = await Promise.race([c.run(h), late]); if (c.ask) today = r; await h.settle(); if (h.errors.length && !c.ask) throw new Wrong(`an error in the page: ${h.errors[0]}`); }
  catch (e) { why = e instanceof Wrong ? e.message : `${e.message}\n${(e.stack || '').split('\n').filter(l => /\.mjs/.test(l)).slice(0, 3).join('\n')}`; if (process.env.SHOTS) await h.shot(path.join(report, `${c.id}.png`)).catch(() => {}); }
  out.push({ id: c.id, area: c.area, what: c.what, ok: !why, known: known[c.id] || '', why, ms: Date.now() - t, ...(today !== undefined ? { today } : {}) });
  if (process.env.LIVE) console.log(why ? 'FAILED' : 'ok    ', c.id, `${Date.now() - t} ms`, why.split('\n')[0].slice(0, 300));
}
await Promise.all(Array.from({ length: N }, async () => { let h = new Hand(b, site.url); for (let c; (c = todo.shift());) { await one(h, c); if (out[out.length - 1]?.why.includes('longer than')) { await h.end(); h = new Hand(b, site.url); } } await h.end(); }));
await b.close(); site.close();

out.sort((p, q) => p.id.localeCompare(q.id, 'en', { numeric: true })); fs.mkdirSync(report, { recursive: true }); fs.writeFileSync(path.join(report, 'web.json'), JSON.stringify(out, null, 1));
const x = s => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
fs.writeFileSync(path.join(report, 'junit-web.xml'), `<testsuite name="web" tests="${out.length}">\n${out.map(r => `<testcase classname="${x(r.area)}" name="${x(r.id + ' ' + r.what)}" time="${r.ms / 1000}">${r.ok ? '' : r.known ? `<skipped message="known open: ${x(r.known)}"/>` : `<failure>${x(r.why)}</failure>`}</testcase>`).join('\n')}\n</testsuite>\n`);
for (const r of out) if (!r.ok) console.log(`${r.known ? 'known  ' : 'FAILED '} ${r.id}  ${r.what}\n          ${r.why}`); else if (r.known) console.log(`FIXED   ${r.id}  ${r.what}  (take it off known-open.txt)`);
const asks = out.filter(r => r.today !== undefined); if (asks.length) { console.log('Open questions (not right or wrong, only what happens today):'); asks.forEach(r => console.log(`        ${r.id}  ${r.what}  ${r.today}`)); }
const sure = out.filter(r => r.today === undefined), fresh = sure.filter(r => !r.ok && !r.known).length; console.log(`${sure.length} cases: ${sure.filter(r => r.ok).length} right, ${sure.filter(r => !r.ok && r.known).length} known open, ${fresh} new failures`);
process.exit(fresh || (strict && sure.some(r => !r.ok)) ? 1 : 0);
