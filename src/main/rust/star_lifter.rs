const DRIVE_RESPONSE: f64 = 13.0;
const CLOSE_RESPONSE: f64 = 4.0;
const CHARGE_RESPONSE: f64 = 10.0;

#[derive(Clone, Copy)]
struct Response {
    value: f64,
    input: f64,
    integral: f64,
}

fn response(value: f64, input: f64, target: f64, elapsed: f64, duration: f64) -> Response {
    // Preserve the tangent during the partial tick before a received anchor. The phase may
    // project backwards here; the public charge and protection envelopes clamp their output.
    let t = elapsed.max(-1.0);
    let z = t / duration;
    let decay = (-z).exp();
    Response {
        value: target + (value - target + (input - target) * z) * decay,
        input: target + (input - target) * decay,
        integral: duration * (target * z - (value - target) * (-z).exp_m1()
            + (input - target) * (1.0 - (1.0 + z) * decay)),
    }
}

// Export mode values are the ordered Forge snapshot enum. The resulting stage is client visual state.
#[unsafe(no_mangle)]
pub extern "C" fn stage(mode: u32, charge: f64, speed: f64) -> u32 {
    match mode {
        3 => 8, // EMERGENCY
        7 => 13, // OVERLOAD: measured resource backpressure
        8 => 14, // DEPLETED
        5 => 11, // SCANNING
        0 | 4 if charge > 0.008 || speed > 0.008 => 9, // SHUTDOWN
        4 => 10, // DORMANT
        0 => 0, // STANDBY
        1 | 2 | 6 if charge < 0.10 => 1, // SELF_CHECK
        1 | 2 | 6 if charge < 0.31 => 2, // PRECHARGE
        1 | 2 | 6 if charge < 0.59 => 3, // SPIN_UP
        1 | 2 | 6 if charge < 0.81 => 4, // FIELD_ESTABLISHMENT
        1 | 2 | 6 if charge < 0.987 => 5, // STELLAR_CAPTURE
        2 => 7, // HIGH_LOAD
        6 => 12, // LIMIT_LOAD
        1 => 6, // ACTIVE
        _ => 0, // Unknown input uses a stationary standby presentation.
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn motion(elapsed: f64, phase: f64, speed: f64, drive: f64,
                         target: f64, output: u32) -> f64 {
    let sample = response(speed, drive, target, elapsed, DRIVE_RESPONSE);
    match output {
        0 => phase + sample.integral,
        1 => sample.value,
        _ => sample.input,
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn envelope(elapsed: f64, value: f64, input: f64, target: f64, output: u32) -> f64 {
    let duration = if output == 2 || output == 3 { CLOSE_RESPONSE } else { CHARGE_RESPONSE };
    let sample = response(value, input, target, elapsed, duration);
    match output {
        4 => (sample.value - sample.input) * 3.0,
        1 | 3 => sample.input,
        _ => sample.value,
    }.clamp(0.0, 1.0)
}

#[unsafe(no_mangle)]
pub extern "C" fn reconcile(elapsed: f64, phase_error: f64, velocity_error: f64, derivative: u32) -> f64 {
    const SETTLE: f64 = 6.0;
    let time = elapsed.max(0.0);
    let slope = velocity_error + phase_error / SETTLE;
    let decay = (-time / SETTLE).exp();
    let error = phase_error + time * slope;
    if derivative == 0 { error * decay } else { (slope - error / SETTLE) * decay }
}

#[unsafe(no_mangle)]
pub extern "C" fn target_speed(mode: u32, power: u32) -> f64 {
    let power = f64::from(power.min(16)) / 16.0;
    match mode {
        1 => 0.60 + 0.60 * power,
        2 => 0.96 + 0.24 * power,
        5 => 0.20,
        6 => 1.22 + 0.16 * power,
        7 => 0.26,
        8 => 0.045,
        _ => 0.0,
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn budget(frame_ms: f64, cpu_ms: f64, gpu_ms: f64, previous: u32) -> u32 {
    let pressure = frame_ms.max(cpu_ms * 8.0).max(gpu_ms * 5.0);
    let degrade = [f64::INFINITY, 32.0, 23.0, 17.0, 13.0];
    let restore = [26.0, 18.5, 13.5, 10.0, 0.0];
    let tier = previous.min(4) as usize;
    if pressure > degrade[tier] { (tier - 1) as u32 }
    else if tier < 4 && pressure < restore[tier] { (tier + 1) as u32 }
    else { tier as u32 }
}

#[unsafe(no_mangle)]
pub extern "C" fn detail(pixels: f64, radius_distance: f64, rank: u32, budget: u32) -> f64 {
    let coverage = ((pixels - 24.0) / 235.0).clamp(0.0, 1.0);
    let distance = ((4.3 - radius_distance) / 2.6).clamp(0.0, 1.0);
    let share = 1.0 / (1.0 + f64::from(rank) * 0.18);
    (f64::from(budget.min(4)) * coverage.min(distance) * share).clamp(0.0, 4.0)
}

#[derive(Clone, Copy)]
struct ResearchBudget {
    frame: f64,
    cpu: f64,
    gpu: f64,
    quality: usize,
    resolution: usize,
    pressure: f64,
    recovery: f64,
}

impl ResearchBudget {
    fn sample(&mut self, elapsed: f64, cpu: f64, gpu: f64, target: f64, background: bool) {
        // Ignore time spent away from the workbench, as well as isolated stalls.
        if !(0.0 < elapsed && elapsed <= 250.0) { return; }
        let blend = 1.0 - (-elapsed / 380.0).exp();
        self.frame += (elapsed.min(target * 2.0) - self.frame) * blend;
        self.cpu += (cpu - self.cpu) * blend;
        if !background { self.gpu = 0.0; }
        else if gpu >= 0.0 { self.gpu += (gpu - self.gpu) * 0.35; }
        if self.pressure < 0.0 {
            // Wait for the resized target and delayed GPU samples to reflect the new workload.
            self.pressure = (self.pressure + elapsed).min(0.0);
            return;
        }

        let cpu_bound = self.cpu > 5.0;
        let gpu_bound = background && self.gpu > 2.6;
        let overloaded = self.frame > target * 1.17 || cpu_bound || gpu_bound;
        let headroom = self.frame < target * 1.07 && self.cpu < 3.5 && self.gpu < 1.7;
        self.pressure = if overloaded { (self.pressure + elapsed.min(50.0)).min(700.0) } else { 0.0 };
        self.recovery = if headroom { (self.recovery + elapsed).min(2400.0) } else { 0.0 };
        let before = (self.quality, self.resolution);
        if self.pressure >= 700.0 {
            if background && !cpu_bound && self.resolution > 0 { self.resolution -= 1; }
            else if self.quality > 1 { self.quality -= 1; }
            else if background && self.resolution > 0 { self.resolution -= 1; }
        } else if self.recovery >= 2400.0 {
            if self.quality < 4 { self.quality += 1; }
            else if background && self.resolution < 4 { self.resolution += 1; }
        }
        if before != (self.quality, self.resolution) {
            self.recovery = 0.0;
            self.pressure = -450.0;
        }
    }

    fn target(self, width: u32, height: u32) -> (u32, u32) {
        const PIXEL_BUDGET: f64 = 2560.0 * 1440.0;
        let scale = [0.50_f64, 0.625, 0.75, 0.875, 1.0][self.resolution];
        let bounded = scale.min((PIXEL_BUDGET / (f64::from(width) * f64::from(height))).sqrt());
        // Floor both dimensions to keep very large or wide windows inside the pixel budget.
        ((f64::from(width) * bounded).floor().max(1.0) as u32,
         (f64::from(height) * bounded).floor().max(1.0) as u32)
    }
}

static mut RESEARCH_BUDGET: [f64; 11] = [0.0; 11];

#[unsafe(no_mangle)]
pub extern "C" fn research_budget_buffer() -> *mut f64 { (&raw mut RESEARCH_BUDGET).cast() }

#[unsafe(no_mangle)]
pub extern "C" fn research_budget(mode: u32, elapsed: f64, cpu: f64, gpu: f64, fps: u32,
                                   width: u32, height: u32, sky: u32) {
    let output = research_budget_buffer().cast::<[f64; 11]>();
    let [frame, cpu_mean, gpu_mean, tier, resolution, pressure, recovery, ..] = unsafe { output.read() };
    let target = 1000.0 / f64::from(fps.max(10));
    let mut state = if frame > 0.0 && mode >= 5 {
        ResearchBudget { frame, cpu: cpu_mean, gpu: gpu_mean, quality: tier as usize,
                         resolution: resolution as usize, pressure, recovery }
    } else {
        let tier = if mode < 5 { mode as usize } else { 3 };
        ResearchBudget { frame: target, cpu: 0.0, gpu: 0.0, quality: tier,
                         resolution: tier, pressure: 0.0, recovery: 0.0 }
    };
    let background = sky != 0 && state.quality > 0;
    if mode >= 5 { state.sample(elapsed, cpu, gpu, target, background); }
    let pixels = if background { state.target(width, height) } else { (0, 0) };
    let motes = [12, 40, 68, 96, 124][state.quality];
    let soft_nodes = [0, 0, 48, 112, 224][state.quality];
    unsafe { output.write([state.frame, state.cpu, state.gpu, state.quality as f64, state.resolution as f64,
                            state.pressure, state.recovery, f64::from(pixels.0), f64::from(pixels.1),
                            f64::from(motes), f64::from(soft_nodes)]); }
}

#[unsafe(no_mangle)]
pub extern "C" fn research_zoom(scale: f64, wheel: f64) -> f64 {
    (scale * 1.17_f64.powf(wheel)).clamp(0.0001, 3.0)
}

fn research_camera(current: [f64; 3], target: [f64; 3], velocity: [f64; 2],
                   anchor: [f64; 2], dt: f64, mode: u32) -> [f64; 5] {
    if mode == 2 { return [target[0], target[1], target[2], 0.0, 0.0]; }
    let step = 1.0 - (-13.0 * dt).exp();
    let approach = |index: usize| {
        let delta = target[index] - current[index];
        if delta.abs() < 0.00001 { target[index] } else { current[index] + delta * step }
    };
    let damping = (-9.0 * dt).exp();
    let scale = approach(2);
    let mut output = [0.0, 0.0, scale, 0.0, 0.0];
    for i in 0..2 {
        output[i] = if mode == 1 {
            target[i] + anchor[i] * (1.0 / target[2] - 1.0 / scale)
        } else {
            approach(i) + velocity[i] * (1.0 - damping) / 9.0
        };
        let v = velocity[i] * damping;
        output[3 + i] = if v.abs() > 0.5 { v } else { 0.0 };
    }
    output
}

fn research_lod(scale: f64, previous: f64, dt: f64, reduced: bool) -> f64 {
    let target = if scale < 0.45 { (scale / 0.45).clamp(0.0, 1.0) }
        else if scale < 0.98 { 1.0 + (scale - 0.45) / 0.53 }
        else { 2.0 + ((scale - 0.98) / 0.7).clamp(0.0, 1.0) };
    if reduced || (previous - target).abs() < 0.015 { target }
    else { previous + (target - previous) * (1.0 - (-16.0 * dt).exp()) }
}

// Each client thread owns one WASM instance with private exchange memory. Calls consume their
// output before the next export runs. The JVM retains the camera so multiple terminals can coexist.
static mut RESEARCH_FRAME: [f64; 6] = [0.0; 6];
const RESEARCH_LAYOUT_BATCH: usize = 256;
static mut RESEARCH_LAYOUT: [f64; RESEARCH_LAYOUT_BATCH * 2] = [0.0; RESEARCH_LAYOUT_BATCH * 2];
static mut RESEARCH_CARTESIAN: [f64; RESEARCH_LAYOUT_BATCH * 2] = [0.0; RESEARCH_LAYOUT_BATCH * 2];

#[unsafe(no_mangle)]
pub extern "C" fn research_frame(x: f64, y: f64, scale: f64, tx: f64, ty: f64, target_scale: f64,
                                  vx: f64, vy: f64, ax: f64, ay: f64, dt: f64, lod: f64, mode: u32) -> *const f64 {
    let dt = dt.clamp(0.0, 0.1);
    let camera = research_camera([x, y, scale], [tx, ty, target_scale], [vx, vy], [ax, ay], dt, mode);
    let output = &raw mut RESEARCH_FRAME;
    unsafe {
        output.write([camera[0], camera[1], camera[2], camera[3], camera[4], research_lod(camera[2], lod, dt, mode == 2)]);
    }
    output.cast()
}

#[unsafe(no_mangle)]
pub extern "C" fn research_layout_buffer() -> *mut f64 { (&raw mut RESEARCH_LAYOUT).cast() }

#[unsafe(no_mangle)]
pub extern "C" fn research_layout(count: usize) -> *const f64 {
    let points = research_layout_buffer();
    let output = (&raw mut RESEARCH_CARTESIAN).cast::<f64>();
    for index in 0..count.min(RESEARCH_LAYOUT_BATCH) {
        unsafe {
            let point = points.add(index * 2);
            let (radius, angle) = (point.read(), point.add(1).read());
            let result = output.add(index * 2);
            result.write(radius * angle.cos());
            result.add(1).write(radius * angle.sin());
        }
    }
    output
}

fn research_timeline(elapsed_ms: f64, kind: u32, strength: f64) -> f64 {
    let duration = [720.0, 1230.0, 5200.0, 2600.0, 3500.0, 8800.0, 2700.0, 1100.0, 2100.0][kind.min(8) as usize];
    if strength <= 0.0 { 1.0 } else { (elapsed_ms / (duration * (0.5 + 0.5 * strength))).clamp(0.0, 1.0) }
}

static mut RESEARCH_SHOW: [f64; 11] = [0.0; 11];

fn cue_progress(time: f64, start: f64, end: f64) -> f64 {
    ((time - start) / (end - start)).clamp(0.0, 1.0)
}

fn ease(value: f64) -> f64 { value * value * (3.0 - 2.0 * value) }

// Phases: acquisition, verification, convergence, reveal, result, dialogue.
fn research_cues(elapsed: f64, kind: u32, strength: f64, roles: u32, target: u32) -> [f64; 11] {
    let moving = strength > 0.0;
    let complete = research_timeline(elapsed, kind, strength);
    let (verify, converge, reveal, result, dialogue) = match kind {
        1 | 8 => (0.06, 0.20, 0.49, 0.73, 1.0),
        6 => (0.05, 0.52, 0.66, 0.83, 1.0),
        2 => (0.07, 0.35, 0.59, 0.80, 1.0),
        3 => (0.12, 0.25, 0.43, 0.64, 0.70),
        4 => (0.12, 0.25, 0.44, 0.64, 0.73),
        5 => (0.10, 0.20, 0.63, 0.76, 0.85),
        _ => (0.04, 0.10, 0.30, 0.61, 1.0),
    };
    let external = (3..=5).contains(&kind);
    if !moving {
        return [if elapsed < 3500.0 { 0.99 } else { 1.0 }, if external { 5.0 } else { 4.0 },
                1.0, roles as f64, -1.0, 1000.0, 0.0, -1.0, 0.0, 0.0, 0.0];
    }
    let boundaries = [0.0, verify, converge, reveal, result, dialogue, 1.0];
    let phase = (1..=5).rev().find(|&index| complete >= boundaries[index] && boundaries[index] < 1.0).unwrap_or(0);
    let phase_progress = cue_progress(complete, boundaries[phase], boundaries[phase + 1]);
    let role = (cue_progress(complete, verify, converge) * roles as f64).floor();
    let reveal_from = if kind == 5 { converge } else { reveal };
    let reveal_until = if kind == 5 { reveal } else { result };
    let stages = if kind == 5 && complete < reveal_from { -2.0 }
        else if kind == 5 && complete < result {
            (cue_progress(complete, reveal_from, reveal_until) * (target + 1) as f64).floor().min(target as f64)
        } else { -1.0 };
    let fraction = if kind == 5 { cue_progress(complete, reveal, result) } else { cue_progress(complete, reveal, dialogue.min(result + 0.12)) };
    let wave = if (reveal..result).contains(&complete) { cue_progress(complete, reveal, result) } else { -1.0 };
    let peak = ease(cue_progress(complete, converge, reveal)) * (1.0 - ease(cue_progress(complete, reveal, result)));
    let dim = if kind == 2 || kind == 5 { peak * 0.52 } else if kind == 6 || kind == 8 { peak * 0.20 } else { 0.0 };
    let camera = match kind {
        2 if complete >= reveal => 3.0,
        8 if complete >= converge => 2.0,
        1 | 2 | 5 | 8 if complete >= verify => 1.0,
        4 if complete >= converge => 1.0,
        _ => 0.0,
    };
    let sound = if phase == 5 { 4.0 } else if complete >= result { 3.0 }
        else if complete >= reveal { 2.0 } else if complete >= verify { 1.0 } else { 0.0 };
    [complete, phase as f64, phase_progress, role, stages, (ease(fraction) * 1000.0).round(),
     peak, wave, dim, camera, sound]
}

#[unsafe(no_mangle)]
pub extern "C" fn research_show(elapsed: f64, kind: u32, strength: f64, roles: u32, target: u32) -> *const f64 {
    let output = &raw mut RESEARCH_SHOW;
    unsafe { output.write(research_cues(elapsed, kind, strength, roles, target)); }
    output.cast()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn research_budget_sheds_sustained_gpu_or_cpu_load_and_recovers_without_oscillation() {
        let initial = ResearchBudget { frame: 16.0, cpu: 2.0, gpu: 1.0, quality: 3,
                                       resolution: 3, pressure: 0.0, recovery: 0.0 };
        let mut gpu = initial;
        gpu.sample(85.0, 3.0, 3.8, 16.67, true);
        for _ in 0..30 { gpu.sample(16.67, 2.5, 1.0, 16.67, true); }
        assert_eq!((gpu.quality, gpu.resolution), (3, 3));
        for _ in 0..28 { gpu.sample(35.0, 3.0, 3.8, 16.67, true); }
        assert_eq!((gpu.quality, gpu.resolution), (3, 2));
        assert_eq!(gpu.target(1920, 1080), (1440, 810));
        for _ in 0..130 { gpu.sample(16.7, 2.0, 1.0, 16.67, true); }
        assert_eq!((gpu.quality, gpu.resolution), (3, 2));
        for _ in 0..115 { gpu.sample(16.7, 2.0, 1.0, 16.67, true); }
        assert_eq!((gpu.quality, gpu.resolution), (4, 2));
        for _ in 0..365 { gpu.sample(16.7, 2.0, 1.0, 16.67, true); }
        assert_eq!((gpu.quality, gpu.resolution), (4, 4));
        assert_eq!(gpu.target(3840, 2160), (2560, 1440));
        assert_eq!(gpu.target(1440, 2560), (1440, 2560));
        let mut cpu = initial;
        for _ in 0..28 { cpu.sample(35.0, 9.0, 0.6, 16.67, true); }
        assert_eq!((cpu.quality, cpu.resolution), (2, 3));
        for _ in 0..110 { cpu.sample(33.4, 2.0, 0.5, 33.33, true); }
        assert_eq!(cpu.quality, 3);
    }

    #[test]
    fn research_budget_only_cools_down_after_a_change_and_honors_high_refresh() {
        let mut floor = ResearchBudget { frame: 21.0, cpu: 8.0, gpu: 0.0, quality: 1,
                                         resolution: 3, pressure: 699.0, recovery: 0.0 };
        floor.sample(20.0, 8.0, -1.0, 16.67, false);
        assert_eq!(floor.pressure, 700.0);
        assert_eq!((floor.quality, floor.resolution), (1, 3));
        let mut ceiling = ResearchBudget { frame: 8.0, cpu: 1.0, gpu: 0.0, quality: 4,
                                          resolution: 2, pressure: 0.0, recovery: 2399.0 };
        ceiling.sample(8.0, 1.0, -1.0, 16.67, false);
        assert_eq!(ceiling.recovery, 2400.0);
        assert_eq!(ceiling.pressure, 0.0);
        ceiling.sample(8.0, 1.0, 0.0, 16.67, true);
        assert_eq!(ceiling.resolution, 3);
        assert_eq!(ceiling.pressure, -450.0);
        research_budget(3, 0.0, 0.0, 0.0, 240, 1920, 1080, 1);
        assert!((unsafe { research_budget_buffer().read() } - 1000.0 / 240.0).abs() < 1e-12);
    }

    #[test]
    fn layout_readback_does_not_overwrite_polar_inputs() {
        unsafe {
            let input = research_layout_buffer();
            input.write(6.0);
            input.add(1).write(std::f64::consts::FRAC_PI_2);
            let output = research_layout(1);
            assert!(output.read().abs() < 1e-12);
            assert_eq!(output.add(1).read(), 6.0);
            assert_eq!(input.read(), 6.0);
            assert_eq!(research_layout(1).add(1).read(), 6.0);
        }
    }

    #[test]
    fn research_ceremony_visits_each_role_and_stage_and_supports_reduced_motion() {
        let mut roles = [false; 8];
        let mut stages = [false; 15];
        let mut last_capacity = 0.0;
        for time in 0..8800 {
            let structural = research_cues(time as f64, 6, 1.0, 8, 12);
            if structural[1] == 1.0 { roles[structural[3] as usize] = true; }
            let ascension = research_cues(time as f64, 5, 1.0, 0, 14);
            if ascension[4] >= 0.0 { stages[ascension[4] as usize] = true; }
            assert!(ascension[5] >= last_capacity);
            last_capacity = ascension[5];
        }
        assert!(roles.into_iter().all(|seen| seen));
        assert!(stages.into_iter().all(|seen| seen));
        assert_eq!(last_capacity, 1000.0);
        assert_eq!(research_cues(100.0, 5, 0.0, 0, 14)[1], 5.0);
        assert_eq!(research_cues(3500.0, 2, 0.0, 8, 14)[0], 1.0);
    }

    #[test]
    fn workspace_zoom_remains_bounded_and_anchored() {
        assert_eq!(research_zoom(1.0, -100.0), 0.0001);
        assert_eq!(research_zoom(1.0, 80.0), 3.0);
        assert!((research_zoom(research_zoom(1.0, 1.0), -1.0) - 1.0).abs() < 1e-12);
        let frame = research_camera([0.0, 0.0, 1.0], [40.0, 20.0, 2.0], [0.0; 2], [80.0, 40.0], 0.016, 1);
        assert!((frame[0] + 80.0 / frame[2] - 80.0).abs() < 1e-9);
        assert!((frame[1] + 40.0 / frame[2] - 40.0).abs() < 1e-9);
        assert_eq!(research_camera([0.0; 3], [1.0, 2.0, 3.0], [10.0; 2], [0.0; 2], 0.016, 2),
                   [1.0, 2.0, 3.0, 0.0, 0.0]);
        assert!(research_lod(1.25, 1.5, 0.016, false) > 1.5);
        assert_eq!(research_timeline(320.0, 5, 0.0), 1.0);
        assert!(research_timeline(4800.0, 5, 1.0) < 1.0);
    }

    #[test]
    fn retarget_keeps_angle_velocity_and_acceleration() {
        let first = response(0.0, 0.0, 1.2, 22.0, DRIVE_RESPONSE);
        let next = response(first.value, first.input, 0.0, 0.0, DRIVE_RESPONSE);
        assert!((first.value - next.value).abs() < 1e-12);
        assert_eq!(first.input - first.value, next.input - next.value);
        assert_eq!(next.integral, 0.0);
        let stopped = response(first.value, first.input, 0.0, 130.0, DRIVE_RESPONSE);
        assert!(stopped.value < 0.001 && stopped.integral > 0.0);
        assert_eq!(response(first.value, first.input, 0.0, -30.0, DRIVE_RESPONSE).integral,
                   response(first.value, first.input, 0.0, -1.0, DRIVE_RESPONSE).integral);
        assert!((0.0..=1.0).contains(&envelope(-1.0, 0.0, 0.8, 0.0, 2)));
    }

    #[test]
    fn load_changes_do_not_restart_capture_and_quality_has_hysteresis() {
        assert_eq!(stage(1, 1.0, 1.0), 6);
        assert_eq!(stage(2, 1.0, 1.0), 7);
        assert_eq!(stage(0, 0.0, 0.5), 9);
        assert_eq!(stage(3, 0.1, 0.5), 8);
        assert_eq!(stage(6, 1.0, 1.3), 12);
        assert_eq!(stage(7, 1.0, 1.3), 13);
        assert_eq!(stage(u32::MAX, 0.02, 1.0), 0);
        assert_eq!(budget(17.5, 0.0, 0.0, 3), 2);
        assert_eq!(budget(16.0, 0.0, 0.0, 2), 2);
        assert_eq!(budget(13.0, 0.0, 0.0, 2), 3);
        assert!(detail(320.0, 1.4, 6, 4) < detail(320.0, 1.4, 0, 4));
    }

    #[test]
    fn delayed_packets_keep_position_and_velocity_while_return_flow_builds_continuously() {
        assert_eq!(reconcile(0.0, 2.0, -0.5, 0), 2.0);
        assert_eq!(reconcile(0.0, 2.0, -0.5, 1), -0.5);
        assert!(reconcile(60.0, 2.0, -0.5, 0).abs() < 0.001);
        assert_eq!(envelope(0.0, 1.0, 1.0, 0.0, 4), 0.0);
        assert!(envelope(8.0, 1.0, 1.0, 0.0, 4) > 0.8);
    }
}
