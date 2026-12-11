"""Tiny offline synth kit for the Light vs. Blight score demos.

Everything renders to float32 stereo numpy arrays at SR. Instruments return (n, 2) arrays;
the Mix class places them on buses, then reverb / sidechain / master happen per bus.
"""
import numpy as np
from scipy import signal

SR = 44100
rng = np.random.default_rng(7)


def mtof(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def note(name):
    """'D4' -> midi. Supports b and #."""
    letters = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
    n = letters[name[0]]
    i = 1
    while i < len(name) and name[i] in '#b':
        n += 1 if name[i] == '#' else -1
        i += 1
    octave = int(name[i:])
    return 12 * (octave + 1) + n


def t_axis(dur):
    return np.arange(int(dur * SR)) / SR


def lp(x, fc, order=2):
    sos = signal.butter(order, min(fc, SR * 0.45), 'low', fs=SR, output='sos')
    return signal.sosfilt(sos, x, axis=0)


def hp(x, fc, order=2):
    sos = signal.butter(order, fc, 'high', fs=SR, output='sos')
    return signal.sosfilt(sos, x, axis=0)


def bp(x, lo, hi, order=2):
    sos = signal.butter(order, [lo, min(hi, SR * 0.45)], 'band', fs=SR, output='sos')
    return signal.sosfilt(sos, x, axis=0)


def pan(mono, p):
    """p in -1..1, constant power."""
    a = (p + 1) * np.pi / 4
    return np.stack([mono * np.cos(a), mono * np.sin(a)], axis=1)


def adsr(n, a, d, s, r, hold):
    """Envelope n samples long; hold = seconds before release starts."""
    t = np.arange(n) / SR
    env = np.where(t < a, t / max(a, 1e-6), 0)
    dec = (t >= a) & (t < a + d)
    env = np.where(dec, 1 - (1 - s) * (t - a) / max(d, 1e-6), env)
    env = np.where((t >= a + d) & (t < hold), s, env)
    # level at hold (for short notes that release before reaching sustain)
    lvl = np.interp(hold, t, env) if hold < t[-1] else s
    rel = t >= hold
    env = np.where(rel, lvl * np.exp(-(t - hold) / max(r, 1e-6) * 4), env)
    return env


def saw(f, t, harmonics=60, phase=0.0):
    out = np.zeros_like(t)
    nmax = int(min(harmonics, (SR * 0.45) // max(f, 1)))
    for k in range(1, nmax + 1):
        out += ((-1) ** (k + 1)) * np.sin(2 * np.pi * k * f * t + phase * k) / k
    return out * (2 / np.pi)


def square(f, t, harmonics=40):
    out = np.zeros_like(t)
    nmax = int(min(harmonics, (SR * 0.45) // max(f, 1)))
    for k in range(1, nmax + 1, 2):
        out += np.sin(2 * np.pi * k * f * t) / k
    return out * (4 / np.pi)


# ---------------------------------------------------------------- instruments

def piano(m, vel=0.7, dur=2.0, ring=4.0, bright=1.0):
    """Felt-ish piano: inharmonic additive partials, two detuned strings, two-stage decay.
    dur = how long the key/pedal is held, ring = max tail after release is cut short."""
    f0 = mtof(m)
    total = dur + 0.6
    total = min(total, dur + ring)
    t = t_axis(total)
    B = 0.00035 * (f0 / 262) ** 0.5
    tau0 = np.clip(4.5 * (262 / f0) ** 0.55, 0.8, 9.0)
    out = np.zeros_like(t)
    nparts = int(min(14, (SR * 0.4) // f0))
    for n in range(1, nparts + 1):
        fn = n * f0 * np.sqrt(1 + B * n * n)
        amp = (1 / n ** 1.35) * (vel ** (0.25 * (n - 1) / bright))
        if n == 1:
            amp *= 0.9
        tf = tau0 / (1 + 0.45 * (n - 1))
        env = 0.65 * np.exp(-t / (tf * 0.25)) + 0.35 * np.exp(-t / tf)
        det = 1 + (rng.uniform(0.3, 1.2) * 1e-3 / 1.73) * (1 if n % 2 else -1)
        ph = rng.uniform(0, 2 * np.pi)
        out += amp * env * (np.sin(2 * np.pi * fn * t + ph) + 0.8 * np.sin(2 * np.pi * fn * det * t + ph * 1.3)) / 1.8
    # soft hammer (felt): short filtered noise thump
    hn = int(0.025 * SR)
    hammer = lp(rng.standard_normal(hn) * np.exp(-np.arange(hn) / (0.006 * SR)), 900 + 1800 * vel)
    out[:hn] += hammer * 0.04 * vel
    # attack softening + damper release
    att = np.minimum(1, t / 0.004)
    rel = np.where(t > dur, np.exp(-(t - dur) / 0.18), 1)
    out = out * att * rel * vel
    p = np.clip((m - 60) / 30, -0.6, 0.6)
    return pan(out, p)


def pad(ms, dur, vol=0.25, cutoff=1400, attack=1.2, release=1.8, voices=5, spread=0.012):
    """Detuned saw pad on a list of midi notes."""
    t = t_axis(dur + release)
    L = np.zeros_like(t)
    R = np.zeros_like(t)
    for m in ms:
        f = mtof(m)
        for v in range(voices):
            d = 1 + spread * (v - (voices - 1) / 2) / (voices - 1) * 2 / 12
            w = saw(f * d, t, harmonics=30, phase=rng.uniform(0, 6.28))
            if v % 2:
                L += w
            else:
                R += w
            if v == voices // 2:
                L += w * 0.5
                R += w * 0.5
    x = np.stack([L, R], 1) / (len(ms) * voices)
    x = lp(x, cutoff, 2)
    env = adsr(len(t), attack, 0.5, 0.85, release, dur)
    return x * env[:, None] * vol


def kick(vel=1.0, punch=1.0):
    t = t_axis(0.55)
    f = 45 + 115 * np.exp(-t / 0.03) * punch
    ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * np.exp(-t / 0.22)
    click = hp(rng.standard_normal(len(t)), 2500) * np.exp(-t / 0.003) * 0.25
    x = np.tanh((body + click) * 1.6) * vel
    return pan(x, 0)


def snare(vel=1.0, gated=True):
    t = t_axis(0.45)
    tone = (np.sin(2 * np.pi * 185 * t) + 0.5 * np.sin(2 * np.pi * 330 * t)) * np.exp(-t / 0.05)
    noise = bp(rng.standard_normal(len(t)), 1200, 9000) * np.exp(-t / 0.12)
    x = (0.55 * tone + 0.9 * noise) * vel
    x = np.tanh(x * 1.3)
    st = pan(x, 0.05)
    if gated:
        # 80s gated room: dense short reverb, hard-cut at ~220 ms
        n = int(0.24 * SR)
        ir = rng.standard_normal((n, 2)) * np.linspace(1, 0.8, n)[:, None]
        ir = lp(ir, 6000)
        wet = signal.fftconvolve(st, ir, axes=0)[:len(t)] * 0.035
        gate = np.where(t < 0.22, 1, np.exp(-(t - 0.22) / 0.012))
        st = st + wet * gate[:, None]
    return st


def hat(vel=0.5, open_=False, p=0.25):
    d = 0.35 if open_ else 0.06
    t = t_axis(d + 0.02)
    x = hp(rng.standard_normal(len(t)), 7000, 4) * np.exp(-t / (d / 3)) * vel
    return pan(x, p)


def anvil(m=note('G5'), vel=0.6, p=-0.3):
    """Hearth flavour: inharmonic struck-metal clank."""
    f = mtof(m)
    t = t_axis(1.4)
    ratios = [1, 2.76, 5.40, 8.93, 13.34]
    amps = [1, 0.6, 0.45, 0.25, 0.15]
    x = np.zeros_like(t)
    for r, a in zip(ratios, amps):
        x += a * np.sin(2 * np.pi * f * r * t) * np.exp(-t / (0.5 / r ** 0.6))
    x += hp(rng.standard_normal(len(t)), 3000) * np.exp(-t / 0.008) * 0.6
    return pan(x * vel * 0.5, p)


def bass(m, dur, vel=0.9, bright=1.0):
    """Saw bass with plucky filter envelope (crossfade between bright and dark filtered copies)."""
    t = t_axis(dur + 0.05)
    f = mtof(m)
    raw = 0.6 * saw(f, t, 60) + 0.4 * saw(f * 1.004, t, 60) + 0.5 * np.sin(2 * np.pi * f * t)
    brightv = lp(raw, 1800 * bright, 2)
    dark = lp(raw, 260, 2)
    fenv = np.exp(-t / 0.07)
    x = fenv * brightv + (1 - fenv) * dark
    amp = np.minimum(1, t / 0.003) * np.where(t > dur, np.exp(-(t - dur) / 0.01), 1)
    x = np.tanh(x * amp * 1.8) * vel
    return pan(x, 0)


def guitar(root, dur, vel=1.0, muted=False, take=0, fifth=7, drive=14):
    """Distorted power chord (root, fifth, octave), one 'take' (pan L/R with two takes)."""
    t = t_axis(dur + (0.05 if muted else 0.3))
    loc = np.random.default_rng(1000 + take * 31 + root)
    x = np.zeros_like(t)
    for iv in (0, fifth, 12):
        f = mtof(root + iv)
        for d in (1.0, 1.0 + loc.uniform(0.002, 0.005)):
            x += saw(f * d, t, 50, phase=loc.uniform(0, 6.28))
    if muted:
        x = lp(x, 650, 2)
    x = np.tanh(x * drive) * 0.5
    x = hp(x, 100, 2)
    x = lp(x, 4800, 4)
    # cabinet-ish mid bump / scoop
    x = x + 0.4 * bp(x, 1400, 2600)
    x = x - 0.3 * bp(x, 400, 700)
    rel = 0.03 if muted else 0.12
    env = np.minimum(1, t / 0.002) * np.where(t > dur, np.exp(-(t - dur) / rel), 1)
    if muted:
        env *= np.exp(-t / 0.18)
    return pan(x * env * vel, -0.75 if take == 0 else 0.75)


def lead(m, dur, vel=0.6, p=0.1, vib=0.18):
    t = t_axis(dur + 0.4)
    f = mtof(m)
    v = 1 + 0.006 * np.sin(2 * np.pi * 5.5 * t) * np.clip((t - vib) / 0.3, 0, 1)
    ph = 2 * np.pi * np.cumsum(f * v) / SR
    # saw-ish via a few sines on the modulated phase
    x = sum(np.sin(k * ph) / k for k in range(1, 18)) * 0.6
    x += 0.35 * np.sign(np.sin(ph)) * 0.4
    x = lp(x, 3200, 2)
    env = adsr(len(t), 0.012, 0.2, 0.75, 0.25, dur)
    return pan(np.tanh(x * env * 1.4) * vel, p)


def bell(m, vel=0.4, p=0.0):
    """Glassy FM bell: for the Starshard / Hearth light colour."""
    t = t_axis(3.0)
    f = mtof(m)
    mod = np.sin(2 * np.pi * f * 3.5 * t) * 2.2 * np.exp(-t / 0.4)
    x = np.sin(2 * np.pi * f * t + mod) * np.exp(-t / 1.1)
    return pan(x * vel, p)


def drone(m, dur, vol=0.3, grit=0.0):
    """Blight: low swelling detuned drone with slow beating and optional grit."""
    t = t_axis(dur)
    f = mtof(m)
    x = np.zeros((len(t), 2))
    for i, d in enumerate((0.997, 1.0, 1.0035, 2.002, 0.5)):
        w = saw(f * d, t, 25, phase=rng.uniform(0, 6))
        x[:, i % 2] += w * (0.5 if d > 1.5 or d < 0.6 else 1)
    lfo = 500 + 350 * np.sin(2 * np.pi * 0.07 * t)
    a = lp(x, 900)
    b = lp(x, 250)
    mix = ((lfo - 150) / 700)[:, None]
    x = a * mix + b * (1 - mix)
    if grit:
        x = np.tanh(x * (1 + grit * 6)) / (1 + grit)
    env = np.minimum(1, t / 3) * np.minimum(1, (t[-1] - t) / 3)
    return x * env[:, None] * vol


def sculk_click(vel=0.5, p=0.0):
    """Blight percussion: wet clicky bone/sculk tick."""
    t = t_axis(0.25)
    f = 900 * np.exp(-t / 0.01) + 300
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.03)
    x += bp(rng.standard_normal(len(t)), 2000, 5000) * np.exp(-t / 0.01) * 0.5
    return pan(x * vel, p)


def boom(vel=1.0):
    """Big low taiko / industrial hit."""
    t = t_axis(1.6)
    f = 38 + 60 * np.exp(-t / 0.08)
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.5)
    x += lp(rng.standard_normal(len(t)), 500) * np.exp(-t / 0.15) * 0.5
    return pan(np.tanh(x * 1.5) * vel, 0)


def riser(dur, vol=0.25):
    t = t_axis(dur)
    n = rng.standard_normal((len(t), 2))
    cut = 400 + 7000 * (t / dur) ** 2
    out = np.zeros_like(n)
    seg = int(0.05 * SR)
    for i in range(0, len(t), seg):
        c = cut[i]
        out[i:i + seg] = bp(n[i:i + seg + 0], max(c * 0.6, 100), c * 1.5)
    return out * (t / dur)[:, None] ** 2 * vol


# ---------------------------------------------------------------- mixing

def make_ir(seconds=2.6, damp=4500, predelay=0.02, seed=3):
    r = np.random.default_rng(seed)
    n = int(seconds * SR)
    t = np.arange(n) / SR
    ir = r.standard_normal((n, 2)) * np.exp(-t / (seconds / 6.9))[:, None]
    # darker as it decays
    ir = 0.6 * lp(ir, damp) + 0.4 * lp(ir, damp / 4) * (t / seconds)[:, None]
    ir[:int(0.004 * SR)] *= 0.3
    pad_ = np.zeros((int(predelay * SR), 2))
    return np.concatenate([pad_, ir]) / np.sqrt(np.sum(ir ** 2) / 2)


class Mix:
    def __init__(self, seconds, bpm):
        self.n = int(seconds * SR)
        self.bpm = bpm
        self.buses = {}
        self.beat = 60 / bpm

    def bar(self, b, beat=0.0):
        return (b * 4 + beat) * self.beat

    def step(self, b, s):
        """16th-note step s in bar b -> seconds."""
        return self.bar(b, s / 4)

    def add(self, bus, at, x, gain=1.0, jitter=0.0):
        if jitter:
            at += rng.uniform(-jitter, jitter)
        i = max(0, int(at * SR))
        if bus not in self.buses:
            self.buses[bus] = np.zeros((self.n, 2), np.float64)
        end = min(self.n, i + len(x))
        if end > i:
            self.buses[bus][i:end] += x[:end - i] * gain

    def get(self, bus):
        return self.buses.get(bus, np.zeros((self.n, 2)))


def reverb(x, ir, wet):
    return x + signal.fftconvolve(x, ir, axes=0)[:len(x)] * wet


def delay(x, seconds, fb=0.35, wet=0.3, ping=True):
    d = int(seconds * SR)
    out = np.zeros_like(x)
    tap = x.copy()
    for i in range(1, 6):
        tap = np.roll(tap, d, axis=0)
        tap[:d] = 0
        tap = lp(tap, 3500, 1) * fb
        if ping:
            tap = tap[:, ::-1]
        out += tap
    return x + out * wet / fb


def sidechain(x, kick_bus, depth=0.5, release=0.18):
    env = np.abs(kick_bus).max(axis=1)
    # follower
    a = np.exp(-1 / (release * SR))
    env = signal.lfilter([1 - a], [1, -a], env)
    env = env / (env.max() + 1e-9)
    g = 1 - depth * np.clip(env * 3, 0, 1)
    return x * g[:, None]


def master(x):
    x = hp(x, 28, 2)
    peak = np.abs(x).max()
    x = x / peak * 1.4
    x = np.tanh(x) / np.tanh(1.4)
    return (x * 0.89).astype(np.float32)


# ---------------------------------------------------------------- softer kit (layers that sit under the calm music)

def soft_kick(vel=0.8):
    t = t_axis(0.5)
    f = 48 + 55 * np.exp(-t / 0.025)
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.22)
    x = lp(np.tanh(x * 1.1), 2500)
    return pan(x * vel, 0)


def soft_snare(vel=0.6, p=0.08):
    """Brushy, roomy snare: no crack, no gate."""
    t = t_axis(0.5)
    tone = np.sin(2 * np.pi * 196 * t) * np.exp(-t / 0.035) * 0.35
    noise = bp(rng.standard_normal(len(t)), 300, 5500) * np.exp(-t / 0.10)
    x = lp(tone + noise, 6000) * np.minimum(1, t / 0.004)
    return pan(x * vel, p)


def shaker(vel=0.3, p=0.3):
    t = t_axis(0.12)
    env = np.minimum(1, t / 0.012) * np.exp(-t / 0.035)
    x = bp(rng.standard_normal(len(t)), 3500, 10000) * env
    return pan(x * vel, p)


def tom(m, vel=0.8, p=0.0, decay=0.35):
    t = t_axis(decay * 3)
    f0 = mtof(m)
    f = f0 * (1 + 0.6 * np.exp(-t / 0.02))
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / decay)
    x += lp(rng.standard_normal(len(t)), 700) * np.exp(-t / 0.03) * 0.3
    return pan(np.tanh(x * 1.2) * vel, p)


def sub(m, dur, vel=0.8):
    t = t_axis(dur + 0.08)
    f = mtof(m)
    x = np.sin(2 * np.pi * f * t) + 0.25 * np.sin(4 * np.pi * f * t)
    env = np.minimum(1, t / 0.012) * np.where(t > dur, np.exp(-(t - dur) / 0.03), 1)
    return pan(np.tanh(x * env * 1.2) * vel, 0)


def swell(root, dur, vel=0.6, take=0, attack=1.2):
    """Distant power-chord swell: the guitar's colour without the chug."""
    g = guitar(root, dur, vel=1.0, take=take, drive=7)
    t = np.arange(len(g)) / SR
    env = np.clip(t / attack, 0, 1) ** 2 * np.where(t > dur, np.exp(-(t - dur) / 0.25), 1)
    return lp(g * env[:, None], 2200, 2) * vel


def fire(dur, vol=0.3, rate=7.0, seed=21, pop=0.18):
    """Hearth texture: a soft fireplace. Low noise bed that breathes, plus random crackles and pops."""
    r = np.random.default_rng(seed)
    n = int(dur * SR)
    t = np.arange(n) / SR
    bed = lp(r.standard_normal((n, 2)), 900) * 0.12
    breathe = 0.6 + 0.4 * np.sin(2 * np.pi * 0.09 * t + 1.3) * np.sin(2 * np.pi * 0.023 * t)
    out = bed * breathe[:, None]
    count = int(dur * rate)
    for at in r.uniform(0, dur - 0.05, count):
        ln = int(r.uniform(0.002, 0.012) * SR)
        e = np.exp(-np.arange(ln) / (ln / 4))
        c = bp(r.standard_normal(ln), r.uniform(600, 1800), r.uniform(3000, 5500)) * e * r.uniform(0.2, 1.0) ** 2 * pop
        i = int(at * SR)
        p = r.uniform(-0.7, 0.7)
        out[i:i + ln] += pan(c, p)[:len(out[i:i + ln])]
    env = np.minimum(1, t / 3) * np.minimum(1, (t[-1] - t) / 3)
    return out * env[:, None] * vol


# ---------------------------------------------------------------- wider palette (v3)

def pluck(m, dur, vel=0.7, bright=0.5, damp=0.996, p=0.0):
    """Karplus-Strong plucked string, tuned exactly by resampling. Clean / funk guitar, harp-ish plucks."""
    f = mtof(m)
    N = SR / f
    L = max(2, int(round(N)))
    n = int((dur + 0.05) * SR * L / N) + L
    exc = rng.standard_normal(L)
    exc = lp(exc, 800 + 7000 * bright, 1)
    x = np.zeros(n)
    x[:L] = exc
    a = np.zeros(L + 2)
    a[0] = 1
    a[L] = -damp * 0.5
    a[L + 1] = -damp * 0.5
    y = signal.lfilter([1.0], a, x)
    # resample so the pitch is exact
    out_n = int((dur + 0.05) * SR)
    src = np.arange(out_n) * (L / N)
    y = np.interp(src, np.arange(n), y)
    t = np.arange(out_n) / SR
    env = np.where(t > dur, np.exp(-(t - dur) / 0.015), 1)
    return pan(y * env * vel / (np.abs(y).max() + 1e-9), p)


def epiano(m, vel=0.6, dur=1.0, p=0.0):
    """FM electric piano (Rhodes-ish): bell-y tine on attack, warm body, slow stereo tremolo."""
    f = mtof(m)
    t = t_axis(dur + 0.5)
    idx = (0.8 + 2.2 * vel) * np.exp(-t / 0.25) + 0.3
    body = np.sin(2 * np.pi * f * t + idx * np.sin(2 * np.pi * f * t))
    tine = np.sin(2 * np.pi * f * 7.0 * t) * np.exp(-t / 0.015) * 0.15 * vel
    decay = np.exp(-t / (1.8 * (262 / f) ** 0.35))
    rel = np.where(t > dur, np.exp(-(t - dur) / 0.12), 1)
    x = (body * 0.7 + tine) * decay * rel * np.minimum(1, t / 0.002) * vel
    trem = 0.5 + 0.35 * np.sin(2 * np.pi * 4.2 * t)
    a = (p + 1) * np.pi / 4
    return np.stack([x * np.cos(a) * (1.3 - trem), x * np.sin(a) * (0.7 + trem)], 1) * 0.8


def stab(ms, vel=0.8, dur=0.35, cutoff=5000):
    """Synth 'orchestra hit' style stab: a chord of saws with a snappy filter, plus a noise burst."""
    t = t_axis(dur + 0.3)
    x = np.zeros_like(t)
    for m in ms:
        for d in (0.995, 1.0, 1.006):
            x += saw(mtof(m) * d, t, 40, phase=rng.uniform(0, 6))
    x /= len(ms) * 3
    bright = lp(x, cutoff)
    dark = lp(x, 500)
    e = np.exp(-t / 0.06)
    x = bright * e + dark * (1 - e)
    x += bp(rng.standard_normal(len(t)), 1500, 8000) * np.exp(-t / 0.02) * 0.3
    env = np.exp(-t / (dur * 0.6)) * np.minimum(1, t / 0.002)
    st_ = np.stack([x * env, np.roll(x * env, 180)], 1)
    return np.tanh(st_ * 2.0) * vel * 0.6


def clap(vel=0.7, p=0.0):
    t = t_axis(0.4)
    n = bp(rng.standard_normal(len(t)), 900, 7000)
    env = np.zeros_like(t)
    for k, o in enumerate((0, 0.011, 0.022)):
        env += np.where(t >= o, np.exp(-(t - o) / 0.006), 0) * (0.8 if k < 2 else 1)
    env += np.where(t >= 0.03, np.exp(-(t - 0.03) / 0.09) * 0.6, 0)
    return pan(n * env * vel, p)


def synth_pluck(m, dur, vel=0.5, bright=1.0, wave='square', p=0.0):
    """Analog-style pluck for arps and sequences."""
    t = t_axis(dur + 0.08)
    f = mtof(m)
    raw = square(f, t, 30) * 0.7 if wave == 'square' else saw(f, t, 40)
    raw += 0.4 * (square(f * 1.003, t, 30) if wave == 'square' else saw(f * 1.003, t, 40))
    hi = lp(raw, 900 + 3500 * bright)
    lo = lp(raw, 350)
    e = np.exp(-t / 0.09)
    x = hi * e + lo * (1 - e)
    env = np.minimum(1, t / 0.002) * np.exp(-t / 0.5) * np.where(t > dur, np.exp(-(t - dur) / 0.03), 1)
    return pan(x * env * vel * 0.5, p)


def noise_sweep(dur, vol=0.2, lo=200, hi=4000, rising=True):
    """Metallic / wind scrape: band of noise sweeping, with a comb for a metallic ring."""
    t = t_axis(dur)
    n = rng.standard_normal((len(t), 2))
    out = np.zeros_like(n)
    seg = int(0.04 * SR)
    for i in range(0, len(t), seg):
        u = i / len(t)
        c = lo * (hi / lo) ** (u if rising else 1 - u)
        out[i:i + seg] = bp(n[i:i + seg], max(c * 0.8, 40), c * 1.25)
    d = int(SR / 310)
    out = out + 0.7 * np.roll(out, d, axis=0) + 0.5 * np.roll(out, 2 * d, axis=0)
    env = np.sin(np.pi * t / dur) ** 2
    return out * env[:, None] * vol


def tape(x, wow=0.0011, flutter=0.00015, drive=1.3, hiss_db=-62, seed=9):
    """C418-ish warmth: slow pitch wobble, gentle saturation, rolled-off top, faint hiss."""
    n = len(x)
    t = np.arange(n) / SR
    d = wow * np.sin(2 * np.pi * 0.45 * t) + flutter * np.sin(2 * np.pi * 7.3 * t)
    src = (t + d) * SR
    y = np.stack([np.interp(src, np.arange(n), x[:, c]) for c in range(2)], 1)
    peak = np.abs(y).max() + 1e-9
    y = np.tanh(y / peak * drive) / np.tanh(drive) * peak
    y = lp(y, 13500, 2)
    r = np.random.default_rng(seed)
    y += lp(r.standard_normal(y.shape), 9000) * peak * 10 ** (hiss_db / 20)
    return y


def active_rms(x, block=0.05):
    """RMS over the blocks where the part is actually playing (ignores silence)."""
    b = int(block * SR)
    m = x.mean(1) if x.ndim == 2 else x
    k = len(m) // b
    if k == 0:
        return 1e-9
    p = (m[:k * b].reshape(k, b) ** 2).mean(1)
    if p.max() <= 0:
        return 1e-9
    on = p > p.max() * 1e-3
    return np.sqrt(p[on].mean())


def automix_parts(buses, targets):
    """Like automix, but returns each bus scaled to its target (for writing stems)."""
    out = {}
    for k, x in buses.items():
        if k not in targets or np.abs(x).max() < 1e-7:
            continue
        out[k] = x * (10 ** (targets[k] / 20) / active_rms(x))
    return out


def automix(buses, targets):
    """Scale each bus so its playing level hits the target dBFS. Returns summed mix."""
    out = None
    for k, x in buses.items():
        if k not in targets or np.abs(x).max() < 1e-7:
            continue
        g = 10 ** (targets[k] / 20) / active_rms(x)
        out = x * g if out is None else out + x * g
    return out


# ---------------------------------------------------------------- batch 2

def timpani(m, vel=0.8, p=0.0):
    t = t_axis(2.5)
    f0 = mtof(m)
    f = f0 * (1 + 0.08 * np.exp(-t / 0.05))
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = np.sin(ph) * np.exp(-t / 0.9) + 0.5 * np.sin(1.5 * ph) * np.exp(-t / 0.4) + 0.3 * np.sin(1.98 * ph) * np.exp(-t / 0.3)
    x += lp(rng.standard_normal(len(t)), 1200) * np.exp(-t / 0.015) * 0.6
    return pan(np.tanh(x * 1.1) * vel * 0.7, p)


def brass(ms, dur, vel=0.6, attack=0.18, p=0.0, bright=2400):
    """Synth brass: detuned saws, filter opens on the attack, slow vibrato. Ensemble if several notes."""
    t = t_axis(dur + 0.4)
    x = np.zeros((len(t), 2))
    for i, m in enumerate(ms):
        f = mtof(m)
        vib = 1 + 0.004 * np.sin(2 * np.pi * 5.0 * t + i) * np.clip((t - 0.25) / 0.4, 0, 1)
        for c, d in enumerate((0.996, 1.004)):
            ph = 2 * np.pi * np.cumsum(f * d * vib) / SR
            x[:, c] += sum(np.sin(k * ph) / k for k in range(1, 22))
    x /= len(ms) * 2
    dark = lp(x, 350)
    hi = lp(x, bright)
    fe = np.clip(t / attack, 0, 1) ** 0.7 * (0.75 + 0.25 * np.exp(-np.maximum(t - attack, 0) / 0.3))
    y = dark * (1 - fe[:, None]) + hi * fe[:, None]
    env = adsr(len(t), attack * 0.6, 0.3, 0.85, 0.3, dur)
    return y * env[:, None] * vel


def reese(m, dur, vel=0.8, cutoff=900):
    t = t_axis(dur + 0.05)
    f = mtof(m)
    x = saw(f * 0.993, t, 40) + saw(f * 1.007, t, 40) + 0.8 * np.sin(2 * np.pi * f * t)
    x = lp(x, cutoff, 2)
    env = np.minimum(1, t / 0.005) * np.where(t > dur, np.exp(-(t - dur) / 0.02), 1)
    x = np.tanh(x * 1.8) * env * vel * 0.6
    return np.stack([x, x], 1) * 0.71


def crush(x, hold=3, bits=9):
    """Sampler grit: sample-and-hold plus bit reduction (old sampler / chopped-record feel)."""
    y = x[::hold].repeat(hold, axis=0)[:len(x)]
    q = 2 ** (bits - 1)
    return np.round(y * q) / q


def scratch(src, dur, rate=4.0):
    """Turntable scratch: plays a source back and forth along a wobbling position curve."""
    t = t_axis(dur)
    srcm = src.mean(1) if src.ndim == 2 else src
    pos = (0.5 - 0.5 * np.cos(2 * np.pi * rate * t)) * min(len(srcm) - 1, int(0.12 * SR))
    y = np.interp(pos, np.arange(len(srcm)), srcm)
    gate = (np.sin(2 * np.pi * rate * 2 * t) > -0.3).astype(float)
    gate = lp(gate, 200, 1)
    return pan(hp(y * gate, 150), 0.1)


def doum(vel=0.8, p=0.0):
    t = t_axis(0.5)
    f = 95 * (1 + 0.5 * np.exp(-t / 0.015))
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.18)
    x += lp(rng.standard_normal(len(t)), 600) * np.exp(-t / 0.01) * 0.3
    return pan(x * vel, p)


def tek(vel=0.6, p=0.2):
    t = t_axis(0.2)
    x = np.sin(2 * np.pi * 620 * t) * np.exp(-t / 0.025) * 0.6
    x += bp(rng.standard_normal(len(t)), 1800, 7000) * np.exp(-t / 0.008)
    return pan(x * vel, p)


# ---------------------------------------------------------------- batch 4

FORMANTS = {'ah': [(700, 1.0, 110), (1220, 0.5, 120), (2600, 0.25, 160)],
            'oh': [(450, 1.0, 90), (800, 0.5, 100), (2830, 0.15, 150)],
            'oo': [(300, 1.0, 80), (870, 0.35, 100), (2240, 0.1, 150)]}


def choir(ms, dur, vol=0.3, vowel='ah', attack=1.0, release=1.5):
    """Wordless choir pad: detuned saws through vowel formants, slow vibrato."""
    t = t_axis(dur + release)
    out = np.zeros((len(t), 2))
    for c in range(2):
        src = np.zeros_like(t)
        for i, m in enumerate(ms):
            f = mtof(m)
            for d in (0.994, 1.0, 1.006):
                vib = 1 + 0.004 * np.sin(2 * np.pi * (4.6 + 0.3 * i + c * 0.2) * t + rng.uniform(0, 6))
                ph = 2 * np.pi * np.cumsum(f * d * (1 + 0.002 * c) * vib) / SR
                src += sum(np.sin(k * ph) / k for k in range(1, 24))
        y = np.zeros_like(t)
        for fc, a, bw in FORMANTS[vowel]:
            y += a * bp(src, fc - bw, fc + bw)
        out[:, c] = y
    out /= (len(ms) * 3)
    env = adsr(len(t), attack, 0.5, 0.9, release, dur)
    return out * env[:, None] * vol * 4


def lead_gtr(m, dur, vel=0.6, p=0.15, slide=0.3):
    """Sustained distorted lead guitar: slides into the note, vibrato after the attack."""
    t = t_axis(dur + 0.3)
    f = mtof(m)
    bend = 2 ** (-slide * np.exp(-t / 0.04) / 12)
    vib = 1 + 0.008 * np.sin(2 * np.pi * 5.5 * t) * np.clip((t - 0.25) / 0.3, 0, 1)
    x = np.zeros_like(t)
    for d in (1.0, 1.004):
        ph = 2 * np.pi * np.cumsum(f * d * bend * vib) / SR
        x += sum(np.sin(k * ph) / k for k in range(1, 30))
    x = np.tanh(x * 10) * 0.5
    x = hp(x, 120)
    x = lp(x, 3800, 4)
    x = x + 0.5 * bp(x, 1200, 2600)
    env = adsr(len(t), 0.005, 0.15, 0.85, 0.15, dur)
    y = x * env * vel
    st = pan(y, p)
    st[:, 1] = np.roll(st[:, 1], 300)
    return st
