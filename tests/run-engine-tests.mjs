// Runs every tests/epc-*-test.js against the Python backend. Start it first:  python -m solar_epc.server
import { readdirSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
const api = process.env.EPC_API || 'http://127.0.0.1:8765';
const h = spawnSync('curl', ['-sS', '-m', '5', api + '/api/health'], { encoding: 'utf8' });
if (h.status !== 0) { console.error('Python backend not reachable at ' + api + '. Start it with: python -m solar_epc.server'); process.exit(2); }
let bad = 0;
for (const f of readdirSync('tests').filter(f => /^epc-.*-test\.js$/.test(f)).sort()) {
  const r = spawnSync('node', ['tests/' + f], { env: { ...process.env, EPC_API: api }, encoding: 'utf8' });
  const last = (r.stdout || '').trim().split('\n').pop();
  console.log((r.status === 0 ? 'PASS ' : 'FAIL ') + f + '  ' + last);
  if (r.status !== 0) bad++;
}
process.exit(bad ? 1 : 0);
