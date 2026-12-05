"use strict";

const ChaosScene = (() => {
  const width = 1600;
  const height = 900;
  const core = [891, 394];
  const relays = [
    [433, 333], [267, 451], [583, 265], [744, 495],
    [1201, 254], [1383, 463], [1415, 185], [1268, 674], [91, 345]
  ];
  const quality = {
    full: { fps: 60, pixels: 2400, dust: 104, branches: 20, layers: 3, optic: true },
    balanced: { fps: 40, pixels: 1700, dust: 64, branches: 14, layers: 2, optic: true },
    low: { fps: 24, pixels: 1050, dust: 24, branches: 8, layers: 1, optic: false },
    still: { fps: 0, pixels: 1250, dust: 0, branches: 8, layers: 1, optic: false }
  };
  const ice = [158, 208, 231];
  const gold = [218, 195, 143];
  const rose = [214, 155, 141];
  const mix = (a, b, t) => a + (b - a) * t;
  const color = (rgb, alpha) => `rgba(${rgb.join(",")},${Math.max(0, Math.min(1, alpha))})`;
  const palette = (a, b, t) => a.map((v, i) => Math.round(mix(v, b[i], t)));
  const wrap = (x) => x - Math.floor(x);
  const smooth = (x) => {
    const t = Math.max(0, Math.min(1, x));
    return t * t * (3 - 2 * t);
  };

  function samples(seed, count, sample) {
    let value = seed;
    const random = () => {
      value = (Math.imul(value, 1664525) + 1013904223) >>> 0;
      return value / 4294967296;
    };
    return Array.from({ length: count }, (_, i) => sample(random, i));
  }

  const dust = samples(10867, 104, (r) => [r() * width, r() * height, r(), r()]);
  const branchSeeds = samples(251121, 20, (r, i) => ({
    junction: i % 4, spread: (r() - .5) * 2, length: 90 + r() * 155,
    period: 3.8 + r() * 4, delay: r(), returnPath: i < 4
  }));
  const network = [
    [8, 1, 22], [1, 0, 39], [0, 2, -20], [2, 3, -27], [1, 3, 37],
    [3, -1, -28], [4, -1, 49], [6, 4, 30], [6, 5, 48], [5, -1, -54], [5, 7, 31]
  ];
  const models = [
    { angle: -.37, fan: 1.0, remote: 1.0, bias: [21, -4] },
    { angle: -.86, fan: .80, remote: .84, bias: [-16, 5] },
    { angle: .54, fan: .68, remote: .78, bias: [-10, 5] },
    { angle: -.09, fan: .80, remote: 1.12, bias: [40, -13] },
    { angle: .83, fan: 1.17, remote: .87, bias: [10, 23] }
  ];

  function lens(canvas, plate) {
    const gl = canvas.getContext("webgl", { alpha: false, antialias: false, depth: false, powerPreference: "low-power" });
    if (!gl) return null;

    function compile(type, source) {
      const shader = gl.createShader(type);
      gl.shaderSource(shader, source);
      gl.compileShader(shader);
      if (gl.getShaderParameter(shader, gl.COMPILE_STATUS)) return shader;
      gl.deleteShader(shader);
      return null;
    }

    const vertex = compile(gl.VERTEX_SHADER, `
      attribute vec2 position;
      varying vec2 uv;
      void main() {
        uv = position * vec2(.5, -.5) + .5;
        gl_Position = vec4(position, 0., 1.);
      }
    `);
    const fragment = compile(gl.FRAGMENT_SHADER, `
      precision mediump float;
      varying vec2 uv;
      uniform sampler2D artwork;
      uniform vec2 fit;
      uniform vec2 sway;
      uniform vec4 signal;
      void main() {
        vec2 p = (uv - .5) * fit + .5;
        vec2 local = (p - vec2(.557, .438)) * vec2(1.7778, 1.);
        float r = length(local);
        float nearSteel = smoothstep(.14, .86, p.y - p.x * .44);
        float midLattice = 1. - smoothstep(.13, .48, r);
        float falloff = .24 + .75 * midLattice + 1.55 * nearSteel;
        vec2 ray = p + sway * falloff;
        float envelope = smoothstep(.025, .09, r) * (1. - smoothstep(.13, .33, r));
        float tide = sin(r * 49. - signal.x * 1.67);
        ray += local * vec2(.64, 1.) * envelope * tide * signal.y * .033;
        vec3 base = texture2D(artwork, ray).rgb;
        float cavity = exp(-dot(local, local) * 79.);
        vec3 energy = mix(vec3(.52, .80, .94), vec3(.91, .76, .48), signal.z);
        float pulse = .77 + .23 * sin(signal.x * 2.8);
        vec3 grade = base * (.91 + .09 * signal.w);
        float coldEmission = smoothstep(.025, .19, base.b - base.r) * cavity * signal.z;
        grade = mix(grade, dot(grade, vec3(.21, .72, .07)) * vec3(1.04, 1., .89), coldEmission);
        gl_FragColor = vec4(grade + energy * cavity * pulse * signal.w * .055, 1.);
      }
    `);
    if (!vertex || !fragment) {
      if (vertex) gl.deleteShader(vertex);
      if (fragment) gl.deleteShader(fragment);
      return null;
    }

    const program = gl.createProgram();
    gl.attachShader(program, vertex);
    gl.attachShader(program, fragment);
    gl.linkProgram(program);
    gl.deleteShader(vertex);
    gl.deleteShader(fragment);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
      gl.deleteProgram(program);
      return null;
    }
    gl.useProgram(program);
    const buffer = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
    const position = gl.getAttribLocation(program, "position");
    gl.enableVertexAttribArray(position);
    gl.vertexAttribPointer(position, 2, gl.FLOAT, false, 0, 0);
    const texture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, texture);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    try {
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, plate);
      if (gl.getError() !== gl.NO_ERROR) throw new Error("Artwork upload failed");
    } catch {
      gl.deleteTexture(texture);
      gl.deleteBuffer(buffer);
      gl.deleteProgram(program);
      return null;
    }
    const fit = gl.getUniformLocation(program, "fit");
    const sway = gl.getUniformLocation(program, "sway");
    const signal = gl.getUniformLocation(program, "signal");
    const aspect = plate.naturalWidth / plate.naturalHeight;
    return (time, x, y, activity) => {
      const viewAspect = canvas.width / canvas.height;
      gl.viewport(0, 0, canvas.width, canvas.height);
      gl.uniform2f(fit, Math.min(1, viewAspect / aspect), Math.min(1, aspect / viewAspect));
      gl.uniform2f(sway, -x / width, -y / height);
      gl.uniform4f(signal, time, activity.warp, activity.gold, activity.energy);
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    };
  }

  function cubic(curve, t) {
    const u = 1 - t;
    return [
      u * u * u * curve[0][0] + 3 * u * u * t * curve[1][0] + 3 * u * t * t * curve[2][0] + t * t * t * curve[3][0],
      u * u * u * curve[0][1] + 3 * u * u * t * curve[1][1] + 3 * u * t * t * curve[2][1] + t * t * t * curve[3][1]
    ];
  }

  function stroke(ctx, curve, rgb, alpha, lineWidth = 1) {
    ctx.beginPath();
    ctx.moveTo(...curve[0]);
    ctx.bezierCurveTo(...curve[1], ...curve[2], ...curve[3]);
    ctx.strokeStyle = color(rgb, alpha);
    ctx.lineWidth = lineWidth;
    ctx.stroke();
  }

  function point(ctx, x, y, radius, rgb, alpha) {
    ctx.beginPath();
    ctx.arc(x, y, radius, 0, Math.PI * 2);
    ctx.fillStyle = color(rgb, alpha);
    ctx.fill();
  }

  function glow(ctx, x, y, radius, rgb, alpha) {
    const halo = ctx.createRadialGradient(x, y, 0, x, y, radius);
    halo.addColorStop(0, color(rgb, alpha));
    halo.addColorStop(1, color(rgb, 0));
    ctx.fillStyle = halo;
    ctx.fillRect(x - radius, y - radius, radius * 2, radius * 2);
  }

  function pulse(ctx, curve, phase, rgb, alpha) {
    const head = cubic(curve, phase);
    const tail = cubic(curve, Math.max(0, phase - .046));
    ctx.beginPath();
    ctx.moveTo(...tail);
    ctx.lineTo(...head);
    ctx.strokeStyle = color(rgb, alpha * .65);
    ctx.lineWidth = 1.35;
    ctx.stroke();
    point(ctx, ...head, 1.3, rgb, alpha);
  }

  function gravityLinks(ctx, time, activity, model, rgb, tier) {
    const last = network.length - (tier === quality.low ? 4 : 0);
    for (let i = 0; i < last; i++) {
      const [from, to, bend] = network[i];
      const a = relays[from];
      const b = to < 0 ? core : relays[to];
      const curve = [a, [mix(a[0], b[0], .31), mix(a[1], b[1], .31) + bend],
        [mix(a[0], b[0], .78), mix(a[1], b[1], .78) + bend * .64], b];
      const late = smooth(activity.sync * model.remote * 1.55 - i / network.length * .55);
      const cycle = wrap(time * (.26 + activity.energy * .23) - i * .126);
      const arrival = smooth((cycle - .77) / .19) * (1 - smooth((cycle - .95) / .05));
      const cut = activity.fault > 0 && i % 3 === 1 ? 1 - activity.fault * .88 : 1;
      const live = late * cut;
      stroke(ctx, curve, rgb, .12 * live, .85);
      if (live > .04) pulse(ctx, curve, cycle, rgb, .62 * live * Math.sin(cycle * Math.PI));
      if (to >= 0 && live > .04) glow(ctx, ...b, 12, rgb, (.05 + arrival * .42) * live);
    }
    relays.forEach(([x, y], i) => {
      const blink = .62 + .38 * Math.sin(time * (.64 + i * .08) + i * 1.5);
      point(ctx, x, y, 1.05, rgb, .08 + blink * activity.sync * .40);
    });
  }

  function lattice(ctx, time, activity, rgb, layers) {
    const faces = [[0, 2, 4], [2, 1, 4], [1, 3, 4], [3, 0, 4],
      [2, 0, 5], [1, 2, 5], [3, 1, 5], [0, 3, 5]];
    const basis = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]];
    for (let level = layers - 1; level >= 0; level--) {
      const size = [33, 58, 89][level] * (1 + Math.sin(time * .68 + level) * .12 * activity.rebuild);
      const yaw = .41 + level * 1.3 + time * (.058 + level * .008) + activity.rebuild * Math.sin(time * .91 + level) * .58;
      const pitch = .58 + level * .67 + time * .032;
      const cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
      const vertices = basis.map(([x, y, z]) => {
        const horizontal = x * cy + z * sy;
        const depth = -x * sy + z * cy;
        const vertical = y * cp + depth * sp;
        const dz = depth * cp - y * sp;
        const perspective = size / (1 - dz * .18);
        return [core[0] + horizontal * perspective, core[1] + vertical * perspective, dz];
      });
      const sorted = faces.map((face) => face.map((i) => vertices[i]))
        .sort((a, b) => a.reduce((sum, v) => sum + v[2], 0) - b.reduce((sum, v) => sum + v[2], 0));
      sorted.forEach((face, i) => {
        ctx.beginPath();
        ctx.moveTo(face[0][0], face[0][1]);
        ctx.lineTo(face[1][0], face[1][1]);
        ctx.lineTo(face[2][0], face[2][1]);
        ctx.closePath();
        ctx.fillStyle = color(rgb, activity.lattice * (i > 3 ? .032 : .010));
        ctx.fill();
        ctx.lineWidth = i > 3 ? .8 : .48;
        ctx.strokeStyle = color(rgb, activity.lattice * (i > 3 ? .32 : .08));
        ctx.stroke();
      });
      vertices.forEach(([x, y, z]) => point(ctx, x, y, 1.25, rgb, activity.lattice * (.22 + z * .11)));
    }
  }

  function probability(ctx, time, activity, model, rgb, count, staticFrame) {
    const junctions = Array.from({ length: 4 }, (_, i) => {
      const a = i * Math.PI * .5 + model.angle;
      const size = mix(92, 57, activity.order);
      return [core[0] + Math.cos(a) * size, core[1] + Math.sin(a) * size * .66];
    });
    const result = [core[0] + model.bias[0], core[1] + model.bias[1]];
    for (let i = 0; i < count; i++) {
      const seed = branchSeeds[i];
      const cycle = wrap(time / seed.period + seed.delay);
      const envelope = staticFrame ? .68 : smooth(cycle / .22) * (1 - smooth((cycle - .58) / .41));
      const order = activity.order;
      const incident = seed.junction * Math.PI * .5 + model.angle;
      const angle = incident + seed.spread * model.fan * mix(.97, .13, order) + Math.sin(time * .7 + i) * (1 - order) * .09;
      const length = mix(seed.length, 90 + seed.junction * 13, order);
      const junction = junctions[seed.junction];
      const dx = Math.cos(angle) * length;
      const dy = Math.sin(angle) * length * .72;
      const bend = seed.spread * mix(73, 8, order);
      const far = [junction[0] + dx, junction[1] + dy];
      const converge = activity.order > .76 && !seed.returnPath ? smooth((1 - order) / .24) : 1;
      const opacity = activity.paths * converge * (seed.returnPath ? .90 : envelope);
      if (opacity < .01) continue;
      const lost = i % 4 === 2 && !seed.returnPath;
      const end = lost ? [far[0] + bend, far[1] + bend * .49] : result;
      const curve = [junction, [junction[0] + dx * .64, junction[1] + dy * .34 + bend],
        [far[0] - dy * .6, far[1] + dx * .24], end];
      stroke(ctx, curve, rgb, opacity * (seed.returnPath ? .45 : .29), seed.returnPath ? 1.1 : .75);
      if (!staticFrame && activity.energy > .12) {
        const pass = wrap(cycle * 2 + seed.delay);
        pulse(ctx, curve, pass, rgb, opacity * .80 * Math.sin(pass * Math.PI));
      }
    }
    junctions.forEach(([x, y], i) => {
      const stem = [core, [mix(core[0], x, .32), core[1] + (i - 1.5) * 13], [mix(core[0], x, .71), y], [x, y]];
      stroke(ctx, stem, rgb, .31 * activity.paths);
      point(ctx, x, y, 1.45, rgb, .54 * activity.paths);
    });
    if (activity.gold > .08) {
      glow(ctx, ...result, 27, gold, .33 * activity.gold);
      glow(ctx, ...result, 8, gold, .30 * activity.gold);
      point(ctx, ...result, 2.65, gold, .84 * activity.gold);
    }
  }

  function create(viewport, plate, optic, signals, invalidate) {
    const ctx = signals.getContext("2d");
    let paintLens = null;
    let canLoad = false;
    let tier = quality.balanced;
    let moving = true;
    let targetX = 0, targetY = 0, swayX = 0, swayY = 0;
    let dirty = true;

    function applyQuality(name, reduceMotion) {
      moving = name !== "still" && !reduceMotion;
      tier = moving ? quality[name] : quality.still;
      dirty = true;
    }

    function resize() {
      const w = Math.max(1, viewport.clientWidth);
      const h = Math.max(1, viewport.clientHeight);
      const dpr = Math.min(window.devicePixelRatio || 1, tier.pixels / Math.max(w, h));
      const px = Math.max(1, Math.round(w * dpr));
      const py = Math.max(1, Math.round(h * dpr));
      if (signals.width !== px || signals.height !== py) {
        for (const canvas of [signals, optic]) {
          canvas.width = px;
          canvas.height = py;
        }
      }
    }

    function markDirty() {
      dirty = true;
      invalidate();
    }

    plate.addEventListener("load", () => { canLoad = false; markDirty(); });
    new ResizeObserver(markDirty).observe(viewport);
    window.addEventListener("pointermove", (event) => {
      if (event.pointerType === "touch") return;
      const box = viewport.getBoundingClientRect();
      targetX = (event.clientX / box.width - .5) * 7;
      targetY = Math.max(-3, Math.min(3, ((event.clientY - box.top) / box.height - .5) * 6));
    }, { passive: true });
    document.addEventListener("pointerleave", () => { targetX = 0; targetY = 0; });
    optic.addEventListener("webglcontextlost", (event) => {
      event.preventDefault();
      paintLens = null;
      optic.classList.remove("ready");
    });
    optic.addEventListener("webglcontextrestored", () => { canLoad = false; markDirty(); });

    function render(time, delta, activity, scenario, force) {
      if (!dirty && !force && !moving) return;
      if (dirty) {
        resize();
        dirty = false;
      }
      let useOptic = tier.optic;
      if (useOptic && !canLoad && plate.complete && plate.naturalWidth) {
        paintLens = lens(optic, plate);
        canLoad = true;
      }
      useOptic = useOptic && Boolean(paintLens);
      const damping = moving ? 1 - Math.exp(-4 * delta) : 1;
      swayX = mix(swayX, moving ? targetX + Math.sin(time * .13) * 1.9 : 0, damping);
      swayY = mix(swayY, moving ? targetY + Math.sin(time * .15) * 1.25 : 0, damping);
      optic.classList.toggle("ready", useOptic);
      if (useOptic) paintLens(time, swayX, swayY, activity);

      ctx.setTransform(1, 0, 0, 1, 0, 0);
      ctx.clearRect(0, 0, signals.width, signals.height);
      const scale = Math.max(signals.width / width, signals.height / height);
      ctx.setTransform(scale, 0, 0, scale, (signals.width - width * scale) / 2, (signals.height - height * scale) / 2);
      const rgb = palette(palette(ice, gold, activity.gold), rose, activity.fault * .64);
      const model = models[scenario];
      for (let i = 0; i < tier.dust; i++) {
        const [x, y, depth, phase] = dust[i];
        const drift = depth * depth;
        const offset = wrap(x / width - time * (.00034 + drift * .0014)) * width;
        point(ctx, offset + swayX * (1 + drift * 2), y + swayY * (1 + drift * 2),
          .38 + drift * 1.04, ice, (.08 + drift * .25) * (.62 + .38 * Math.sin(time * .87 + phase * 7)));
      }
      ctx.save();
      if (useOptic) ctx.translate(swayX * .45, swayY * .45);
      gravityLinks(ctx, time, activity, model, rgb, tier);
      ctx.restore();
      ctx.save();
      if (useOptic) ctx.translate(swayX * .99, swayY * .99);
      glow(ctx, ...core, activity.energy * 26 + 12, rgb, .25 * activity.energy);
      lattice(ctx, time, activity, rgb, tier.layers);
      probability(ctx, time, activity, model, rgb, tier.branches, !moving);
      ctx.restore();
    }

    return {
      applyQuality, render,
      get interval() { return tier.fps ? 1000 / tier.fps : 0; },
      get invalidated() { return dirty; }
    };
  }

  return { create, mix, smooth };
})();
