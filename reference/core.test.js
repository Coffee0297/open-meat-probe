const test = require('node:test');
const assert = require('node:assert/strict');
const S = require('./core.js');
const curves = require('./curves.json');
const b = (s) => Uint8Array.from(s.trim().split(/[\s-]+/).map((x) => parseInt(x, 16)));
const h = (u) => Array.from(u, (x) => x.toString(16).toUpperCase().padStart(2, '0')).join(' ');

test('parses a real probe frame from the log', () => {
  const f = S.parseFrame(b('CC DD 0A 01 59 8B 00 7D 04 B1'));
  assert.equal(f.type, 'probe'); assert.equal(f.probe, 1);
  assert.equal(f.tempC, 39); assert.equal(f.targetC, 75);
  assert.equal(f.battRaw, 0x8B); assert.equal(f.food, 0);
  assert.equal(f.received, true); assert.equal(f.noSignal, false);
  assert.equal(f.lowBatt, false); assert.equal(f.targetReached, false); assert.equal(f.taste, 0);
});
test('parses a real base status frame', () => {
  const f = S.parseFrame(b('CC DD 0A 0F 01 2C BB 00 01 83'));
  assert.equal(f.type, 'base'); assert.equal(f.timerSec, 300); assert.equal(f.battRaw, 0xBB);
  assert.equal(f.unitF, false); assert.equal(f.sound, false); assert.equal(f.timerOn, false);
  assert.equal(f.alarm, false); assert.equal(f.probeCount, 1);
});
test('decodes status flags', () => {
  const p = S.parseFrame(S.withChecksum(b('CC DD 0A 01 59 8B 00 7D 0B')));
  assert.deepEqual([p.lowBatt, p.targetReached, p.received, p.noSignal], [true, true, false, true]);
  const s = S.parseFrame(S.withChecksum(b('CC DD 0A 0F 00 0A BB 4B 02')));
  assert.deepEqual([s.unitF, s.sound, s.timerOn, s.alarm, s.probeCount, s.timerSec], [true, true, true, true, 2, 10]);
});
test('parses the version frame and rejects bad frames', () => {
  assert.equal(S.parseFrame(b('CC DD 0A FF 10 15 0F 02 00 EC')).type, 'version');
  assert.equal(S.parseFrame(b('CC DD 0A 01 59 8B 00 7D 04 B2')), null, 'bad checksum');
  assert.equal(S.parseFrame(b('CC AA 0A 01 59 8B 00 7D 04 C6')), null, 'wrong header');
  assert.equal(S.parseFrame(b('CC DD 0A 01 59')), null, 'short');
});
test('builds the setpoint command exactly like the original app', () => {
  const f = S.buildProbeFrame(1, { tempRaw: 0x59, battRaw: 0x8B, food: 0, targetC: 60, taste: 0 });
  assert.equal(h(f), 'CC AA 0A 01 59 05 00 6E 00 5F');
});
test('builds sync and base frames', () => {
  assert.equal(h(S.buildSyncFrame()), 'CC AA 0A BB 01 00 00 00 00 D6');
  assert.equal(h(S.buildBaseFrame({ timerSec: 300, unitF: false, sound: true, timerOn: false, alarm: false })), 'CC AA 0A 0F 01 2C 00 02 00 4C');
});
test('battery levels follow the original thresholds', () => {
  assert.equal(S.battLevel('base', 0xBB), 3);   // 309
  assert.equal(S.battLevel('base', 258 - 122), 2);
  assert.equal(S.battLevel('base', 219 - 122), 0);
  assert.equal(S.battLevel('probe', 0x8B), 3);  // 261
  assert.equal(S.battLevel('probe', 242 - 122), 2);
  assert.equal(S.battLevel('probe', 212 - 122), 1);
});

const cut = (pts, tMax) => pts.filter(([t]) => t <= tMax).map(([t, c]) => ({ t, c }));
const goalTime = (pts, goal) => pts.find(([, c]) => c >= goal)[0];
const BOUNDS = { 0.5: 0.40, 0.7: 0.30, 0.9: 0.20 };
let inRange = 0, checkpoints = 0;
for (const [name, cv] of Object.entries(curves)) {
  test(`ETA on simulated cook ${name}`, () => {
    const tGoal = goalTime(cv.pts, 55);
    for (const [frac, bound] of Object.entries(BOUNDS)) {
      const upto = cut(cv.pts, tGoal * frac);
      const p = S.predictEta(upto, { ovenC: cv.oven, goalC: 55, shape: cv.shape });
      assert.equal(p.state, 'ok', `state at ${frac}: ${p.state}`);
      const truth = tGoal - upto[upto.length - 1].t;
      const err = Math.abs(p.etaSec - truth) / truth;
      assert.ok(err <= bound, `at ${frac}: eta ${Math.round(p.etaSec / 60)} min vs ${Math.round(truth / 60)} min (err ${err.toFixed(2)})`);
      assert.ok(p.lowSec <= p.etaSec && p.etaSec <= p.highSec);
      checkpoints++; if (p.lowSec <= truth && truth <= p.highSec) inRange++;
    }
  });
}
test('the shown range contains the true time in at least 3 of 4 checkpoints', () => {
  assert.ok(checkpoints >= 21); assert.ok(inRange / checkpoints >= 0.75, `${inRange}/${checkpoints}`);
});
test('ETA survives the wrong shape being chosen', () => {
  const cv = curves.rund_6cm_180; const tGoal = goalTime(cv.pts, 55);
  for (const [frac, bound] of [[0.7, 0.30], [0.9, 0.20]]) {
    const upto = cut(cv.pts, tGoal * frac);
    const p = S.predictEta(upto, { ovenC: cv.oven, goalC: 55, shape: 'aflang' });
    const truth = tGoal - upto[upto.length - 1].t;
    assert.ok(Math.abs(p.etaSec - truth) / truth <= bound, `at ${frac}: ${p.etaSec} vs ${truth}`);
  }
});
test('ETA works when logging started in the middle of the cook', () => {
  for (const name of ['rund_8cm_120', 'aflang_5cm_160_varmluft']) {
    const cv = curves[name]; const tGoal = goalTime(cv.pts, 55);
    for (const [frac, bound] of [[0.7, 0.40], [0.9, 0.25]]) {
      const upto = cut(cv.pts, tGoal * frac).filter((s) => s.t >= tGoal * 0.35);
      const p = S.predictEta(upto, { ovenC: cv.oven, goalC: 55, shape: cv.shape });
      assert.equal(p.state, 'ok');
      const truth = tGoal - upto[upto.length - 1].t;
      assert.ok(Math.abs(p.etaSec - truth) / truth <= bound, `${name} at ${frac}: ${Math.round(p.etaSec)} vs ${truth}`);
    }
  }
});
test('ETA states: too little data, too early, reached, oven cooler than goal, not rising', () => {
  const few = [{ t: 0, c: 30 }, { t: 20, c: 30 }, { t: 40, c: 30 }];
  assert.equal(S.predictEta(few, { ovenC: 180, goalC: 55, shape: 'rund' }).state, 'mangler-data');
  const early = Array.from({ length: 30 }, (_, i) => ({ t: i * 20, c: 8 + (i > 20 ? 1 : 0) }));
  assert.equal(S.predictEta(early, { ovenC: 180, goalC: 55, shape: 'rund' }).state, 'for-tidligt');
  const cv = curves.rund_6cm_180; const all = cut(cv.pts, goalTime(cv.pts, 50));
  assert.equal(S.predictEta(all, { ovenC: 180, goalC: 40, shape: 'rund' }).state, 'naaet');
  assert.equal(S.predictEta(all, { ovenC: 50, goalC: 55, shape: 'rund' }).state, 'ovn-for-kold');
  const flat = Array.from({ length: 60 }, (_, i) => ({ t: i * 20, c: 40 }));
  assert.equal(S.predictEta(flat, { ovenC: 180, goalC: 55, shape: 'rund' }).state, 'stiger-ikke');
});
test('without oven temperature the ETA falls back to a straight line', () => {
  const lin = Array.from({ length: 60 }, (_, i) => ({ t: i * 20, c: Math.round(30 + i * 20 / 60) })); // 1 C/min
  const p = S.predictEta(lin, { ovenC: null, goalC: 60, shape: 'rund' });
  assert.equal(p.state, 'ok'); assert.equal(p.method, 'linje');
  const truth = (60 - lin[lin.length - 1].c) * 60;
  assert.ok(Math.abs(p.etaSec - truth) / truth < 0.15, `eta ${p.etaSec} vs ${truth}`);
});
test('the forecast curve rises from now and reaches the goal at the predicted time', () => {
  const cv = curves.rund_6cm_180; const tGoal = goalTime(cv.pts, 55); const upto = cut(cv.pts, tGoal * 0.6);
  const p = S.predictEta(upto, { ovenC: 180, goalC: 55, shape: 'rund' });
  const now = upto[upto.length - 1];
  const fc = S.forecast(p, now, 55, 12);
  assert.equal(fc.length, 12); assert.ok(Math.abs(fc[0].t - now.t) < 1); assert.ok(Math.abs(fc[0].c - now.c) < 0.01);
  assert.ok(Math.abs(fc[11].t - (now.t + p.etaSec)) < 1); assert.ok(Math.abs(fc[11].c - 55) < 0.01);
  for (let i = 1; i < fc.length; i++) assert.ok(fc[i].c >= fc[i - 1].c - 1e-9);
});
test('carry-over factor grows with size and differs by shape', () => {
  const k1 = S.carryOverK({ shape: 'rund', weightKg: 0.95 });
  assert.ok(Math.abs(k1 - 0.0436) < 0.003, `k=${k1}`);
  assert.ok(S.carryOverK({ shape: 'rund', weightKg: 2.5 }) > k1);
  assert.ok(S.carryOverK({ shape: 'aflang', weightKg: 0.95 }) < k1);
  assert.ok(S.carryOverK({ shape: 'flad', thicknessCm: 3 }) < S.carryOverK({ shape: 'aflang', weightKg: 0.95 }));
  assert.ok(S.carryOverK({ shape: 'rund', weightKg: 0.95, rest: 'folie' }) > k1);
  assert.equal(S.carryOverK({ shape: 'rund', weightKg: null }), null);
});
test('pull temperature lands on the goal after the predicted rise', () => {
  const r = S.pullTemp(55, 180, 0.045);
  assert.ok(Math.abs(r.pullC - 49.11) < 0.05, `pull ${r.pullC}`);
  assert.ok(Math.abs(r.riseC - 5.89) < 0.05);
  assert.ok(Math.abs(r.pullC + 0.045 * (180 - r.pullC) - 55) < 1e-9);
  assert.deepEqual(S.pullTemp(55, null, 0.045), { pullC: 55, riseC: 0 });
  assert.deepEqual(S.pullTemp(55, 180, null), { pullC: 55, riseC: 0 });
});
test('calibration moves halfway toward what was measured and stays bounded', () => {
  assert.ok(Math.abs(S.updateCalib(1, 6, 3) - 0.75) < 1e-9);
  assert.ok(Math.abs(S.updateCalib(1, 6, 9) - 1.25) < 1e-9);
  assert.equal(S.updateCalib(1, 6, 60), 3);
  assert.equal(S.updateCalib(1, 0, 5), 1);
});
test('rest tracking reports the peak once the core stops rising', () => {
  const up = [50, 51, 52, 53, 54, 54, 55, 55, 55].map((c, i) => ({ t: i * 60, c }));
  assert.equal(S.restPeak(up, 50).peaked, false);
  const done = up.concat(Array.from({ length: 6 }, (_, i) => ({ t: (9 + i) * 60, c: 55 })));
  const r = S.restPeak(done, 50);
  assert.equal(r.peaked, true); assert.equal(r.peakC, 55); assert.equal(r.riseC, 5);
});
