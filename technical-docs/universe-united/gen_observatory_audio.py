"""Build the public observatory's own score and instrument cues from periodic waveforms."""

import argparse
from pathlib import Path
import subprocess

import numpy as np


RATE = 24000
TAU = 2 * np.pi
OUT = (Path(__file__).resolve().parents[2]
       / "src/main/resources/assets/gt_shanhai/sounds/universe_ambience")


def score(chords, seed):
    seconds = 96
    rng = np.random.default_rng(seed)
    p = TAU * np.arange(RATE * seconds) / (RATE * seconds)
    stereo = np.zeros((len(p), 2), dtype=np.float32)
    for chord, notes in enumerate(chords):
        phase = p - TAU * chord / len(chords)
        swell = np.exp(4.8 * (np.cos(phase) - 1))
        for voice, note in enumerate(notes):
            frequency = 440 * 2 ** ((note - 69) / 12)
            angle = round(frequency * seconds) * p + rng.uniform(0, TAU)
            vibrato = .19 * np.sin((237 + voice * 31) * p + rng.uniform(0, TAU))
            bow = sum(np.sin(angle * part + vibrato * part) / part ** 1.9 for part in range(1, 6))
            body = np.sin(angle + .21 * np.sin(4 * p))
            level = (.019 + .010 * (voice == 0)) * swell * (.89 + .11 * np.cos(2 * phase))
            pan = -.42 + voice * .25
            stereo[:, 0] += (bow * .76 + body * .24) * level * (1.0 - pan)
            stereo[:, 1] += (bow * .76 + body * .24) * level * (1.0 + pan)
    # The delay wraps with the waveform so the reverb tail remains present across the loop seam.
    return stereo * 2.31 + np.roll(stereo[:, ::-1], RATE * 31 // 100, axis=0) * .69


def cabin():
    seconds = 48
    samples = RATE * seconds
    p = TAU * np.arange(samples) / samples
    freqs = np.fft.rfftfreq(samples, 1 / RATE)
    rng = np.random.default_rng(483)
    raw = np.fft.rfft(rng.standard_normal(samples))
    band = (1 - np.exp(-(freqs / 42) ** 2)) * np.exp(-(freqs / 370) ** 2)
    air = np.fft.irfft(raw * band)
    air *= .018 / air.std()
    motor = (.030 * np.sin(52 * seconds * p + .13 * np.sin(5 * p))
             + .012 * np.sin(105 * seconds * p + .31 * np.sin(3 * p)))
    reflector = np.roll(air, RATE * 7 // 1000)
    return np.column_stack((.81 * air + .19 * reflector + motor, .67 * reflector + .33 * air + .91 * motor))


def instrument(science):
    time = np.arange(int(RATE * (.53 if science else .28))) / RATE
    envelope = (1 - np.exp(-time * 65)) * np.exp(-time * (12 if science else 20))
    frequency = 293.66 if science else 146.83
    signal = .18 * np.sin(TAU * frequency * time)
    if science:
        delay = np.maximum(time - .088, 0)
        signal += .12 * (1 - np.exp(-delay * 62)) * np.sin(TAU * 440 * delay)
    else:
        signal += .09 * np.sin(TAU * 2 * frequency * time + .27 * np.sin(27 * time))
    return (signal * envelope * np.sin(np.pi * np.linspace(0, 1, len(time))) ** .45)[:, None]


def save(ffmpeg, name, waveform):
    command = [ffmpeg, "-hide_banner", "-loglevel", "error", "-y", "-f", "f32le",
               "-ar", str(RATE), "-ac", str(waveform.shape[1]), "-i", "pipe:0",
               "-c:a", "libvorbis", "-q:a", "4", str(OUT / f"observatory_{name}.ogg")]
    subprocess.run(command, input=waveform.astype("<f4").tobytes(), check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    ffmpeg = parser.parse_args().ffmpeg
    save(ffmpeg, "score_a", score(((38, 45, 52, 57), (41, 48, 55, 60), (36, 43, 50, 55), (43, 50, 57, 62)), 721))
    save(ffmpeg, "score_b", score(((40, 47, 54, 59), (36, 43, 52, 55), (45, 52, 59, 64), (43, 50, 55, 62)), 132))
    save(ffmpeg, "room", cabin())
    save(ffmpeg, "projector", instrument(False))
    save(ffmpeg, "science", instrument(True))


if __name__ == "__main__":
    main()
