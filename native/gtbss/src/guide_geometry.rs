/// Each profile is [x_cos, x_sin, y_cos, y_sin]. Coordinates use the caller's
/// projection units. Samples for one profile are contiguous, including its seam.
pub fn ellipse_paths(profiles: &[f64], segments: usize) -> Option<Vec<f32>> {
    if !(4..=64).contains(&profiles.len())
        || profiles.len() % 4 != 0
        || !(8..=4096).contains(&segments)
        || !profiles.iter().all(|x| x.is_finite() && x.abs() <= 1.0e12)
    {
        return None;
    }
    let samples: Vec<_> = (0..segments)
        .map(|i| (i as f64 * std::f64::consts::TAU / segments as f64).sin_cos())
        .collect();
    let mut paths = Vec::with_capacity((segments + 1) * profiles.len() / 2);
    for profile in profiles.chunks_exact(4) {
        let [ax, bx, ay, by] = [profile[0], profile[1], profile[2], profile[3]];
        for &(sin, cos) in samples.iter().chain(&samples[..1]) {
            paths.push((ax * cos + bx * sin) as f32);
            paths.push((ay * cos + by * sin) as f32);
        }
    }
    Some(paths)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn profiles_have_their_own_projection_and_closed_seam() {
        let points = ellipse_paths(&[4., 0., 0., 3., 2., 5., -6., 7.], 8).unwrap();
        assert_eq!(points.len(), 36);
        assert_eq!(&points[..2], &[4., 0.]);
        assert_eq!(&points[16..18], &[4., 0.]);
        assert_eq!(&points[18..20], &[2., -6.]);
        assert_eq!(&points[34..36], &[2., -6.]);
        assert!((points[22] - 5.).abs() < 0.00001 && (points[23] - 7.).abs() < 0.00001);
    }

    #[test]
    fn rejects_invalid_bounds_and_nonfinite_geometry() {
        assert!(ellipse_paths(&[0.; 3], 512).is_none());
        assert!(ellipse_paths(&[0.; 4], 4097).is_none());
        assert!(ellipse_paths(&[f64::NAN; 4], 512).is_none());
    }
}
