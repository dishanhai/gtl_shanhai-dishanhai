//! Pure, bounded v1 layout for the Chaos terminal. No world, catalog, GPU, or JNI state here.
use std::f64::consts::PI;

pub(crate) const WORDS: usize = 49;
const VERSION: i32 = 1;
const PATCHES: [(f64, f64); 4] = [(97., -13.5), (305., 35.), (156., -60.), (266., -28.)];
const TYPES: [&str; 5] = ["quasar", "hole", "magnetar", "remnant", "lens"];
const BASE: [f64; 5] = [0.115, 0.130, 0.102, 0.124, 0.108];
const SUPPORT: [f64; 5] = [1.30, 1.18, 1.16, 1.10, 0.94];
const SLOTS: [(f64, f64); 5] = [
    (-0.33, 0.184),
    (0.34, 0.184),
    (0.331, -0.146),
    (0.02, -0.242),
    (-0.344, -0.155),
];
const WORD_SCALE: f64 = 100_000_000.0;
type Vec3 = [f64; 3];
type Pose = (Vec3, f64);

fn mix64(mut x: u64) -> u64 {
    x = (x ^ (x >> 30)).wrapping_mul(0xbf58_476d_1ce4_e5b9);
    x = (x ^ (x >> 27)).wrapping_mul(0x94d0_49bb_1331_11eb);
    x ^ (x >> 31)
}

fn fnv(label: &str) -> u64 {
    label.bytes().fold(0xcbf2_9ce4_8422_2325, |h, b| {
        (h ^ u64::from(b)).wrapping_mul(0x0100_0000_01b3)
    })
}

fn keyed(seed: u64, label: &str) -> u64 {
    mix64(seed ^ fnv(label))
}
fn unit(seed: u64, label: &str) -> f64 {
    (keyed(seed, label) >> 11) as f64 / 9_007_199_254_740_992.0
}
fn sample(seed: u64, label: &str, lo: i64, hi: i64) -> i64 {
    lo + ((hi - lo + 1) as f64 * unit(seed, label)) as i64
}
fn dot(a: Vec3, b: Vec3) -> f64 {
    a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
}
fn angle(cosine: f64) -> f64 {
    cosine.clamp(-1., 1.).acos()
}
fn q32(x: f64, scale: f64) -> i32 {
    (x * scale + 0.5).floor() as i32
}
fn put_long(out: &mut [i32; WORDS], at: usize, n: u64) {
    out[at] = (n >> 32) as i32;
    out[at + 1] = n as i32;
}

fn fits(poses: &[Pose; 5]) -> bool {
    let v = (23.0 * PI / 180.0).tan();
    for (i, &(p, size)) in poses.iter().enumerate() {
        let radius = (size * SUPPORT[i]).atan();
        let s = radius.sin();
        let z = p[2];
        let base = z * z - s * s;
        for (axis, lim) in [(p[0], v * (4.0 / 3.0)), (p[1], v)] {
            let extent = s * (axis * axis + base).sqrt();
            if ((axis * z - extent) / base)
                .abs()
                .max(((axis * z + extent) / base).abs())
                > lim - 0.017
            {
                return false;
            }
        }
        if angle(z) < radius + 0.10 {
            return false;
        }
        for (j, &(other, size)) in poses[..i].iter().enumerate() {
            if angle(dot(p, other)) < radius + (size * SUPPORT[j]).atan() + 0.025 {
                return false;
            }
        }
    }
    true
}

fn order(seed: u64, label: &str) -> [usize; 5] {
    let keys = TYPES.map(|name| keyed(seed, &format!("{label}.{name}")));
    let mut order = [0, 1, 2, 3, 4];
    order.sort_by_key(|&i| (keys[i], i));
    order
}

fn layouts(seed: u64) -> Option<([Pose; 5], usize)> {
    let slots = order(seed, "slot");
    for attempt in 0..=12 {
        let mut poses = [([0.; 3], 0.); 5];
        for (i, (bx, by)) in slots.into_iter().zip(SLOTS) {
            let (x, y, radius) = if attempt == 12 {
                (bx, by, BASE[i] * 0.77)
            } else {
                let k = format!("pose.{}.{attempt}", TYPES[i]);
                (
                    bx + 0.048 * (unit(seed, &format!("{k}.x")) - 0.5),
                    by + 0.037 * (unit(seed, &format!("{k}.y")) - 0.5),
                    BASE[i] * (0.86 + 0.17 * unit(seed, &format!("{k}.size"))),
                )
            };
            let len = (x * x + y * y + 1.).sqrt();
            poses[i] = ([x / len, y / len, 1. / len], radius);
        }
        if fits(&poses) {
            return Some((poses, attempt + 1));
        }
    }
    None
}

/// SKY v1: signed 32-bit words. Wide unsigned bit patterns are split high then low.
pub(crate) fn plan(
    universe: u64,
    origin: u64,
    dimension_hash: u64,
    epoch: i64,
    first: i64,
) -> Option<[i32; WORDS]> {
    if !(0..=i64::MAX - 4096).contains(&epoch) || (first != -1 && first < epoch) {
        return None;
    }
    let seed = mix64(universe ^ mix64(origin) ^ dimension_hash ^ fnv("gtsh:chaos-sky/layout-v1"));
    let field = (keyed(seed, "field.index") % PATCHES.len() as u64) as usize;
    let (base_ra, base_dec) = PATCHES[field];
    let ra = base_ra + 8.0 * (unit(seed, "field.ra") - 0.5);
    let dec = base_dec + 5.0 * (unit(seed, "field.dec") - 0.5);
    let (a, b) = (ra.to_radians(), dec.to_radians());
    let (sa, ca) = a.sin_cos();
    let (sb, cb) = b.sin_cos();
    let (center, east, north) = (
        [ca * cb, sa * cb, sb],
        [sa, -ca, 0.],
        [-ca * sb, -sa * sb, cb],
    );

    let (poses, attempts) = layouts(seed)?;
    let mut words = [0; WORDS];
    words[0] = VERSION;
    words[1] = field as i32;
    put_long(&mut words, 2, seed);
    words[4] = q32(ra, 1e6);
    words[5] = q32(dec, 1e6);
    words[6] = attempts as i32;
    for (i, &(p, scale)) in poses.iter().enumerate() {
        for j in 0..3 {
            words[7 + 4 * i + j] = q32(
                p[0] * east[j] + p[1] * north[j] + p[2] * center[j],
                WORD_SCALE,
            );
        }
        words[10 + 4 * i] = q32(scale, WORD_SCALE);
        words[44 + i] = sample(seed, &format!("phase.{}", TYPES[i]), 0, 239_999) as i32;
    }

    let survey = epoch + sample(seed, "stage.survey", 40, 60);
    let mut acquire = epoch + sample(seed, "stage.acquire", 360, 520);
    let mut deep = epoch + sample(seed, "stage.deep", 1080, 1480);
    if first >= 0 {
        acquire = acquire.min(first.saturating_add(60)).max(survey + 80);
        deep = deep.min(first.saturating_add(420)).max(acquire + 200);
    }
    put_long(&mut words, 27, survey as u64);
    put_long(&mut words, 29, acquire as u64);
    put_long(&mut words, 31, deep as u64);
    words[33] = sample(seed, "stage.hold", 660, 1020) as i32;
    let roster = order(seed, "order");
    words[35] = 1 << roster[0];
    words[36] = words[35] | 1 << roster[1];
    for k in 0..5 {
        words[37 + k] = (1 << roster[k]) | (1 << roster[(k + 1) % 5]) | (1 << roster[(k + 2) % 5]);
    }
    put_long(&mut words, 42, epoch as u64);
    Some(words)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn layouts_and_masks_are_stable() {
        for seed in 0..4096 {
            let idle = plan(seed, 0, 1, 120_000, -1).unwrap();
            let working = plan(seed, 0, 1, 120_000, 120_170).unwrap();
            assert_eq!(idle, plan(seed, 0, 1, 120_000, -1).unwrap());
            assert_eq!(idle[..27], working[..27]);
            assert_eq!(idle[33..], working[33..]);
            assert!((1..=13).contains(&idle[6]));
            assert!(working[30] <= idle[30] && working[32] <= idle[32]);
            for k in 0..5 {
                assert_eq!(idle[37 + k].count_ones(), 3);
                assert_eq!((idle[37 + k] & idle[37 + (k + 1) % 5]).count_ones(), 2);
            }
        }
    }

    #[test]
    fn rejects_impossible_epochs_and_handles_a_late_first_sample() {
        assert!(plan(0, 0, 0, -1, -1).is_none());
        assert!(plan(0, 0, 0, 100, 99).is_none());
        assert!(plan(0, 0, 0, i64::MAX, -1).is_none());
        let epoch = i64::MAX - 4096;
        assert_eq!(plan(0, 0, 0, epoch, -1), plan(0, 0, 0, epoch, i64::MAX));
    }
}
