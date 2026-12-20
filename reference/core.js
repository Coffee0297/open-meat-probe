/* Steg core: protocol + estimates. No DOM. Runs in the browser and in Node tests. */
(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api; else root.Steg = api;
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';
  const OFFSET = 50;            // temperatures are sent as degrees C + 50
  const VOLT_OFFSET = 122;      // battery bytes are sent minus 122

  function xor(bytes, n) { let x = 0; for (let i = 0; i < n; i++) x ^= bytes[i]; return x & 0xff; }
  function withChecksum(nine) { const f = new Uint8Array(10); f.set(nine.slice(0, 9)); f[9] = xor(f, 9); return f; }
  function hex(bytes) { return Array.from(bytes, (b) => b.toString(16).toUpperCase().padStart(2, '0')).join(' '); }
  const bit = (v, n) => ((v >> n) & 1) === 1;

  // Thermometer -> phone: CC DD 0A <type> <5 data bytes> <xor>
  function parseFrame(f) {
    if (!f || f.length !== 10 || f[0] !== 0xcc || f[1] !== 0xdd || f[2] !== 0x0a) return null;
    if (xor(f, 9) !== f[9]) return null;
    const type = f[3];
    if (type === 0x01 || type === 0x02) {
      return {
        type: 'probe', probe: type, tempRaw: f[4], tempC: f[4] - OFFSET, battRaw: f[5], food: f[6],
        targetC: f[7] - OFFSET, status: f[8], lowBatt: bit(f[8], 0), targetReached: bit(f[8], 1),
        received: bit(f[8], 2), noSignal: bit(f[8], 3), taste: f[8] >> 4,
      };
    }
    if (type === 0x0f) {
      return {
        type: 'base', timerSec: (f[4] << 8) | f[5], battRaw: f[6], status: f[7], unitF: bit(f[7], 0),
        sound: bit(f[7], 1), pairing: bit(f[7], 2), timerOn: bit(f[7], 3), mode: (f[7] >> 4) % 3,
        alarm: bit(f[7], 6), probeCount: f[8],
      };
    }
    if (type === 0xff) return { type: 'version', data: Array.from(f.slice(4, 9)) };
    return { type: 'ukendt', code: type, data: Array.from(f.slice(4, 9)) };
  }

  // Phone -> thermometer: CC AA 0A <type> <5 data bytes> <xor>. Mirrors the original app byte for byte.
  function buildProbeFrame(probe, p) {
    const target = Math.max(0, Math.min(255, Math.round(p.targetC) + OFFSET));
    return withChecksum(Uint8Array.from([0xcc, 0xaa, 0x0a, probe, p.tempRaw & 0xff,
      (p.battRaw + VOLT_OFFSET) & 0xff, p.food & 0xff, target, ((p.taste || 0) << 4) & 0xff]));
  }
  function buildBaseFrame(s) {
    const flags = (s.unitF ? 1 : 0) + (s.sound ? 2 : 0) + (s.timerOn ? 8 : 0) + (s.alarm ? 64 : 0);
    return withChecksum(Uint8Array.from([0xcc, 0xaa, 0x0a, 0x0f, (s.timerSec >> 8) & 0xff, s.timerSec & 0xff, 0, flags, 0]));
  }
  function buildSyncFrame() { return withChecksum(Uint8Array.from([0xcc, 0xaa, 0x0a, 0xbb, 1, 0, 0, 0, 0])); }

  function battLevel(kind, raw) {
    const v = raw + VOLT_OFFSET; const th = kind === 'base' ? [275, 258, 220] : [260, 242, 212];
    return v >= th[0] ? 3 : v >= th[1] ? 2 : v >= th[2] ? 1 : 0;
  }

  // ---- Time to goal -------------------------------------------------------
  // Core temperature of a slab / cylinder / sphere heated from outside (heat conduction, Biot 2.4):
  // remaining fraction of the gap to oven temperature as a function of dimensionless time.
  const TPL = {"flad":{"fo":[0.0,0.00603,0.01829,0.03499,0.05544,0.07922,0.10606,0.13572,0.16805,0.2029,0.24016,0.27972,0.32151,0.36543,0.41144,0.45946,0.50944,0.56133,0.61509,0.67066,0.72803,0.78714,0.84796,0.91047,0.97463,1.04041,1.10779,1.17674,1.24725,1.31928,1.39282,1.46784,1.54433,1.62227,1.70163,1.78241,1.86459,1.94815,2.03308,2.11935,2.20697,2.2959,2.38615,2.4777,2.57054,2.66465,2.76002,2.85665,2.95451,3.05361,3.15393,3.25546,3.35819,3.46211,3.56722,3.6735],"th":[1.0,1.0,1.0,0.99996,0.99901,0.9943,0.98286,0.96364,0.93722,0.90499,0.86851,0.82918,0.78817,0.74636,0.70443,0.66287,0.62204,0.58222,0.54361,0.50635,0.47057,0.43633,0.40369,0.37269,0.34335,0.31566,0.28961,0.26517,0.24232,0.221,0.20118,0.18278,0.16575,0.15004,0.13556,0.12226,0.11007,0.09892,0.08874,0.07948,0.07106,0.06342,0.05651,0.05027,0.04464,0.03958,0.03504,0.03097,0.02733,0.02408,0.02118,0.0186,0.01631,0.01428,0.01249,0.0109],"kt":1.2783},"aflang":{"fo":[0.0,0.00284,0.00861,0.01648,0.02611,0.03731,0.04995,0.06392,0.07915,0.09556,0.11311,0.13174,0.15142,0.17211,0.19378,0.21639,0.23993,0.26437,0.28969,0.31587,0.34288,0.37072,0.39937,0.42881,0.45902,0.49001,0.52174,0.55422,0.58742,0.62135,0.65598,0.69131,0.72734,0.76405,0.80143,0.83947,0.87818,0.91753,0.95753,0.99816,1.03943,1.08131,1.12382,1.16694,1.21066,1.25498,1.2999,1.34541,1.3915,1.43817,1.48542,1.53324,1.58162,1.63057,1.68007,1.73013],"th":[1.0,1.0,1.0,1.0,0.99999,0.99966,0.99765,0.99159,0.97932,0.95983,0.93327,0.90056,0.86299,0.8219,0.77853,0.73396,0.68906,0.6445,0.60082,0.5584,0.51752,0.47836,0.44107,0.40572,0.37234,0.34095,0.31152,0.28403,0.25842,0.23464,0.21262,0.19228,0.17354,0.15633,0.14055,0.12613,0.11297,0.101,0.09013,0.08029,0.07139,0.06337,0.05615,0.04967,0.04385,0.03866,0.03402,0.02989,0.02621,0.02295,0.02006,0.01751,0.01526,0.01327,0.01153,0.01],"kt":2.846},"rund":{"fo":[0.0,0.00179,0.00543,0.0104,0.01647,0.02354,0.03151,0.04033,0.04993,0.06029,0.07136,0.08311,0.09553,0.10858,0.12225,0.13652,0.15137,0.16679,0.18276,0.19927,0.21632,0.23388,0.25195,0.27053,0.28959,0.30913,0.32916,0.34964,0.37059,0.39199,0.41384,0.43614,0.45886,0.48202,0.5056,0.52961,0.55402,0.57885,0.60408,0.62972,0.65575,0.68218,0.70899,0.7362,0.76378,0.79174,0.82008,0.84879,0.87787,0.90731,0.93712,0.96729,0.99781,1.02869,1.05992,1.0915],"th":[1.0,1.0,1.0,1.0,1.0,0.99998,0.99971,0.99815,0.99338,0.98334,0.96661,0.94279,0.91234,0.87627,0.83584,0.79233,0.74695,0.7007,0.65446,0.60888,0.56447,0.52163,0.48062,0.44161,0.40472,0.36999,0.33745,0.30707,0.27881,0.25261,0.22839,0.20607,0.18555,0.16674,0.14954,0.13386,0.11959,0.10664,0.09492,0.08432,0.07477,0.06619,0.05848,0.05158,0.04541,0.03991,0.03502,0.03067,0.02682,0.02341,0.0204,0.01775,0.01542,0.01337,0.01157,0.01],"kt":4.6163}};
  function theta(tp, fo) {
    if (fo <= 0) return 1;
    const F = tp.fo, H = tp.th, n = F.length;
    if (fo >= F[n - 1]) return H[n - 1] * Math.exp(-(fo - F[n - 1]) * tp.kt);
    let lo = 0, hi = n - 1;
    while (hi - lo > 1) { const m = (lo + hi) >> 1; if (F[m] <= fo) lo = m; else hi = m; }
    return H[lo] + ((H[hi] - H[lo]) * (fo - F[lo])) / (F[hi] - F[lo]);
  }
  function thetaInv(tp, th) {
    if (th >= 1) return 0;
    let lo = 0, hi = tp.fo[tp.fo.length - 1] * 8;
    for (let i = 0; i < 50; i++) { const m = (lo + hi) / 2; if (theta(tp, m) > th) lo = m; else hi = m; }
    return (lo + hi) / 2;
  }
  function regress(xs, ys) {
    const n = xs.length; let sx = 0, sy = 0; for (let i = 0; i < n; i++) { sx += xs[i]; sy += ys[i]; }
    const mx = sx / n, my = sy / n; let sxx = 0, sxy = 0;
    for (let i = 0; i < n; i++) { sxx += (xs[i] - mx) ** 2; sxy += (xs[i] - mx) * (ys[i] - my); }
    if (sxx === 0) return null;
    const slope = sxy / sxx; return { slope, icpt: my - slope * mx };
  }
  function geom(a, b, n) { const out = []; for (let i = 0; i < n; i++) out.push(a * Math.pow(b / a, i / (n - 1))); return out; }
  function lin(a, b, n) { const out = []; for (let i = 0; i < n; i++) out.push(a + ((b - a) * i) / (n - 1)); return out; }
  const TS_GRID = geom(300, 300000, 60);
  const modelTemp = (fit, t) => fit.ovenC - (fit.ovenC - fit.T0) * theta(TPL[fit.shape], (t - fit.t0) / fit.ts);

  // Fit time scale and start time of the heating model to the log (grid search, least squares).
  function fitModel(samples, ovenC, shape) {
    const tp = TPL[shape] ? shape : 'rund'; const first = samples[0];
    const step = Math.max(1, Math.ceil(samples.length / 120)); const pts = [];
    for (let i = samples.length - 1; i >= 0; i -= step) if (samples[i].c < ovenC - 0.5) pts.push(samples[i]);
    if (pts.length < 6) return null;
    // Start temperature: the first reading, or a colder start further back if logging began mid-cook.
    const cands = [{ T0: first.c, t0s: lin(first.t - 1800, first.t + 900, 19) }];
    for (const T0 of [5, 20]) if (T0 < first.c - 2) cands.push({ T0, t0s: lin(first.t - 10800, first.t, 37) });
    let best = null;
    for (const cand of cands) for (const t0 of cand.t0s) for (const ts of TS_GRID) {
      let e = 0; const gap = ovenC - cand.T0;
      for (let i = 0; i < pts.length; i++) { const d = ovenC - gap * theta(TPL[tp], (pts[i].t - t0) / ts) - pts[i].c; e += d * d; }
      if (!best || e < best.sse) best = { sse: e, ts, t0, T0: cand.T0, ovenC, shape: tp };
    }
    return best;
  }
  const MIN_SPAN = 240, MIN_POINTS = 8, MIN_RISE = 3, FLAT_AFTER = 900, LIN_WINDOW = 600;
  const clamp01 = (x) => Math.max(0, Math.min(1, x));

  // samples: [{t: seconds, c: degrees}], oldest first. Returns a state plus seconds to goal with a range.
  // Early on the heating model carries the estimate; near the goal a straight line through the last
  // 10 minutes takes over. Range widths come from how the method did on simulated cooks.
  function predictEta(samples, opts) {
    const goal = opts.goalC, oven = opts.ovenC;
    if (!samples || samples.length < MIN_POINTS) return { state: 'mangler-data' };
    const first = samples[0], last = samples[samples.length - 1];
    if (last.t - first.t < MIN_SPAN) return { state: 'mangler-data' };
    if (last.c >= goal) return { state: 'naaet' };
    const useModel = oven != null && isFinite(oven);
    if (useModel && oven <= goal + 1) return { state: 'ovn-for-kold' };
    if (last.c - first.c < MIN_RISE) return { state: last.t - first.t >= FLAT_AFTER ? 'stiger-ikke' : 'for-tidligt' };
    const progress = clamp01((last.c - first.c) / (goal - first.c));

    let etaLin = null;
    const recent = samples.filter((s) => s.t >= last.t - LIN_WINDOW);
    if (recent.length >= 6) {
      const r = regress(recent.map((s) => s.t - last.t), recent.map((s) => s.c));
      if (r && r.slope > 0) { const e = (goal - r.icpt) / r.slope; if (e > 0 && isFinite(e)) etaLin = e; }
    }
    let etaModel = null, fit = null;
    if (useModel) {
      fit = fitModel(samples, oven, opts.shape);
      if (fit) {
        const fo = thetaInv(TPL[fit.shape], (oven - goal) / (oven - fit.T0));
        const e = fit.t0 + fo * fit.ts - last.t; if (e > 0 && isFinite(e)) etaModel = e;
      }
    }
    if (etaLin == null && etaModel == null) return { state: 'stiger-ikke' };
    let eta, method, band;
    if (etaModel != null && etaLin != null) {
      const w = clamp01((progress - 0.55) / 0.3); eta = w * etaLin + (1 - w) * etaModel;
      method = w === 0 ? 'model' : w === 1 ? 'linje' : 'blandet';
      band = progress < 0.2 ? 0.45 : progress < 0.55 ? 0.3 : progress < 0.8 ? 0.2 : 0.12;
    } else if (etaModel != null) { eta = etaModel; method = 'model'; band = progress < 0.2 ? 0.45 : 0.3; }
    else { eta = etaLin; method = 'linje'; band = progress < 0.6 ? 0.4 : 0.15; }
    return { state: 'ok', method, etaSec: eta, lowSec: eta * (1 - band), highSec: eta * (1 + band), progress, fit };
  }

  // n points from now to the predicted moment the goal is reached, for drawing the dashed forecast.
  function forecast(p, now, goalC, n) {
    const out = []; const fit = p.fit; let g = null;
    if (fit) {
      const fo = thetaInv(TPL[fit.shape], (fit.ovenC - goalC) / (fit.ovenC - fit.T0)); const tEnd = fit.t0 + fo * fit.ts;
      const tStart = Math.min(Math.max(fit.t0, tEnd - p.etaSec), tEnd - 1);
      const c0 = modelTemp(fit, tStart), c1 = modelTemp(fit, tEnd);
      if (c1 - c0 > 0.5) g = (s) => (modelTemp(fit, tStart + s * (tEnd - tStart)) - c0) / (c1 - c0);
    }
    for (let i = 0; i < n; i++) { const s = i / (n - 1); out.push({ t: now.t + s * p.etaSec, c: now.c + (goalC - now.c) * (g ? g(s) : s) }); }
    return out;
  }

  // ---- Carry-over ---------------------------------------------------------
  // Rise after removal, as a fraction of (oven - core at removal). The size and shape scaling comes
  // from a heat-conduction simulation; the overall level (LEVEL) is set to common kitchen experience
  // and is corrected per shape from the user's own measured rests (calib).
  const LEVEL = 0.18, DENSITY = 1050;
  const SHAPES = { rund: [0.112, 0.43], aflang: [0.0894, 0.44], flad: [0.0433, 0.68] };
  const REST = { utildaekket: 1, folie: 1.15, indpakket: 1.3 };
  function radiusCm(o) {
    if (o.shape === 'flad') return o.thicknessCm > 0 ? o.thicknessCm / 2 : null;
    if (!(o.weightKg > 0)) return null;
    const vol = o.weightKg / DENSITY;
    const r = o.shape === 'aflang' ? Math.cbrt(vol / (5 * Math.PI)) : Math.cbrt((3 * vol) / (4 * Math.PI));
    return r * 100;
  }
  function carryOverK(o) {
    const shape = SHAPES[o.shape] || SHAPES.rund; const r = radiusCm(o);
    if (r == null) return null;
    return LEVEL * shape[0] * Math.pow(r, shape[1]) * (REST[o.rest] || 1) * (o.calib || 1);
  }
  function pullTemp(goalC, ovenC, k) {
    if (ovenC == null || !isFinite(ovenC) || !k || ovenC <= goalC) return { pullC: goalC, riseC: 0 };
    let pull = (goalC - k * ovenC) / (1 - k);
    pull = Math.max(pull, goalC - 15);
    return { pullC: pull, riseC: goalC - pull };
  }
  function updateCalib(calib, predictedRise, measuredRise) {
    if (!(predictedRise > 0) || !(measuredRise >= 0)) return calib;
    return Math.max(0.2, Math.min(3, calib * (0.5 + 0.5 * (measuredRise / predictedRise))));
  }
  const PEAK_HOLD = 480;
  function restPeak(samples, pullC) {
    if (!samples || !samples.length) return { peaked: false, peakC: pullC, riseC: 0 };
    let peak = -Infinity, tPeak = 0;
    for (const s of samples) if (s.c > peak) { peak = s.c; tPeak = s.t; }
    const last = samples[samples.length - 1];
    return { peaked: last.t - tPeak >= PEAK_HOLD || last.c <= peak - 1, peakC: peak, riseC: peak - pullC, tPeak };
  }

  return { OFFSET, xor, withChecksum, hex, parseFrame, buildProbeFrame, buildBaseFrame, buildSyncFrame,
    battLevel, predictEta, forecast, fitModel, modelTemp, carryOverK, pullTemp, updateCalib, restPeak, radiusCm };
});
