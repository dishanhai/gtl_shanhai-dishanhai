"""Check decoded loops, one-shot, gain, duration, and event bindings. No writing."""
import argparse
import json
from pathlib import Path

import numpy as np
import soundfile as sf

from palette import loudness, rms
from scenes import EDIT

MUSIC = {f'universe_score/{k}': (r, n, level) for k, (r, n, _, level, _) in EDIT.items()}
MUSIC.update({
    'universe_score/chaos_terminal': (44100, 44100*120, -22),
    'chaos_field/first_solution': (44100, 44100*32, -19.5),
    'universe_ambience/observatory_score_a': (24000, 24000*96, -23.6),
    'universe_ambience/observatory_score_b': (24000, 24000*96, -23.6),
    'universe_score/aetherophasic_await': (44100, 44100*28, -22.4),
    'universe_score/aetherophasic_active': (44100, 44100*28, -20.9),
    'universe_score/stars_end_await': (44100, 44100*32, -22.9),
    'universe_score/stars_end_active': (44100, 44100*32, -21.1),
    'universe_score/hall_of_honors': (44100, 44100*32, -19.7),
})


def check_handoff(passes):
    # Rehearse ScoreVoice's 24-tick equal-power fade on decoded PCM. Compare each
    # 100 ms window with the sum of the two powers, not an absolute volume floor.
    rate = 24000
    samples = np.arange(24 * rate // 20)
    x = (samples // (rate // 20) + 1) / 24
    angle = (np.pi/2 * x*x * (3-2*x))[:, None]
    def energy(y):
        return y.reshape(12, -1).sum(axis=1)

    def sample(audio, at):
        return np.column_stack([np.interp(at, np.arange(len(audio)), c) for c in audio.T])

    worst = 0.
    for (_, old), (new, _) in (passes, passes[::-1]):
        for pitch in (.81, 1., 1.17):
            pos = samples * pitch
            b = sample(new, pos) * np.sin(angle)
            for delay in range(13):
                a = sample(old, pos + rate*pitch*delay/20) * np.cos(angle)
                ratio = energy((a+b)**2) / energy(a*a + b*b)
                worst = max(worst, abs(10*np.log10(ratio)).max())
    assert worst < 1.8, worst
    print(f'Observatory: 78 stereo transitions, worst 100 ms interference {worst:.2f} dB')


def check(base, events):
    bank = json.loads((base/'sounds.json').read_text(encoding='utf-8')) if events else None
    passes = []
    for path, (rate, frames, target) in MUSIC.items():
        if bank is not None:
            name = path.replace('/', '.').replace('chaos_field.', 'chaos_orbital.').removesuffix('_loop')
            assert bank[name]['sounds'] == [{'name': 'gt_shanhai:'+path, 'stream': True}], name
        file = base/'sounds'/(path+'.ogg')
        info = sf.info(file)
        x, sr = sf.read(file, dtype='float32', always_2d=True)
        assert info.format == 'OGG' and info.subtype == 'VORBIS', path
        assert sr == rate and x.shape == (frames, 2) and np.isfinite(x).all(), path
        if path.startswith('universe_ambience/observatory_score_'):
            passes.append((x[:2*sr].copy(), x[92*sr:].copy()))
        peak = abs(x).max()
        assert peak < .72 and rms(x[:, 0]-x[:, 1]) > .001, path
        level = loudness(x, sr)
        assert abs(level-target) < .65, (path, level)
        if path == 'chaos_field/first_solution':
            assert abs(x[-128:]).max() < .002
            detail = 'one-shot'
        else:
            jump = np.max(np.abs(x[0]-x[-1]))
            local = np.vstack([np.diff(end, axis=0) for end in (x[:sr//4], x[-sr//4:])])
            limit = np.quantile(abs(local), .99)
            assert jump <= min(.01, limit), (path, jump, limit)
            assert abs(20*np.log10(rms(x[:sr])/rms(x[-sr:]))) < 3.5, path
            detail = f'seam={jump:.6f} local-p99={limit:.6f}'
        print(f'{path}: {sr} Hz {frames} frames {level:.2f} LUFS peak={peak:.4f} {detail}', flush=True)
    check_handoff(passes)
    print(f'{len(MUSIC)} tracks passed, registration check: {events}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('assets', type=Path, help='Path to assets/gt_shanhai')
    parser.add_argument('--audio-only', action='store_true', help='For an asset-only branch, without gameplay routes')
    args = parser.parse_args()
    check(args.assets, not args.audio_only)
