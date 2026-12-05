"use strict";

(() => {
  const phases = [
    {
      id: "dormant", name: "休眠", duration: 2.4,
      detail: "阵列维持静默，保留少量观测信标。",
      energy: .07, lattice: .14, paths: .025, rebuild: .01, sync: .05, warp: 0, order: 0, gold: 0, fault: 0
    },
    {
      id: "initializing", name: "初始化", duration: 3.5,
      detail: "核心校准参考时标，近端信标开始应答。",
      energy: .37, lattice: .45, paths: .12, rebuild: .22, sync: .28, warp: .04, order: 0, gold: 0, fault: 0
    },
    {
      id: "modeling", name: "模型构建", duration: 5,
      detail: "演算晶格重排，建立初始条件与分支。",
      energy: .60, lattice: .94, paths: .42, rebuild: .98, sync: .44, warp: .12, order: 0, gold: 0, fault: 0
    },
    {
      id: "chaos", name: "混沌演算", duration: 7,
      detail: "概率路径持续分裂、汇合。失配的路径逐步衰减。",
      energy: .83, lattice: .86, paths: .92, rebuild: .67, sync: .62, warp: .28, order: .05, gold: 0, fault: 0
    },
    {
      id: "deep", name: "深度演算", duration: 7,
      detail: "引力链路将远端阵列纳入同一轮校验。",
      energy: .96, lattice: .94, paths: 1, rebuild: .43, sync: 1, warp: .61, order: .17, gold: 0, fault: 0
    },
    {
      id: "converging", name: "结果收束", duration: 6,
      detail: "分支沿共同约束逐渐对齐，有效路径向结果节点收束。",
      energy: .69, lattice: .76, paths: .81, rebuild: .15, sync: .77, warp: .20, order: .98, gold: .66, fault: 0
    },
    {
      id: "complete", name: "演算完成", duration: 0,
      detail: "推演结束。淡金节点保留本轮模拟结果。",
      energy: .36, lattice: .46, paths: .47, rebuild: .04, sync: .25, warp: 0, order: 1, gold: .85, fault: 0
    },
    {
      id: "unstable", name: "演算失稳", duration: 0,
      detail: "部分模拟链路失去同步。可回到中断前的阶段。",
      energy: .61, lattice: .78, paths: .28, rebuild: .94, sync: .44, warp: .83, order: 0, gold: 0, fault: 1
    }
  ];
  const channels = ["energy", "lattice", "paths", "rebuild", "sync", "warp", "order", "gold", "fault"];
  const dormant = 0;
  const converging = 5;
  const complete = 6;
  const unstable = 7;
  const terminal = document.getElementById("terminal");
  const chrome = document.getElementById("chrome");
  const viewport = document.getElementById("viewport");
  const timeline = document.getElementById("timeline");
  const name = document.getElementById("phase-name");
  const detail = document.getElementById("phase-detail");
  const status = document.getElementById("status");
  const play = document.getElementById("play");
  const fault = document.getElementById("fault");
  const scenario = document.getElementById("scenario");
  const quality = document.getElementById("quality");
  const observe = document.getElementById("observe");
  const restore = document.getElementById("restore");
  const reduced = window.matchMedia("(prefers-reduced-motion: reduce)");
  const scene = ChaosScene.create(viewport, document.getElementById("plate"),
    document.getElementById("optic"), document.getElementById("signals"), queueFrame);

  let active = 3;
  let elapsed = 0;
  let transport = "manual";
  let checkpoint = null;
  let observing = false;
  let time = 0;
  let transitionAge = Infinity;
  let settleWhilePaused = false;
  let starting = phases[active];
  let shown = phases[active];
  let clock = null;
  let lastDraw = -Infinity;
  let dirty = true;
  let scheduled = 0;
  let idleTimer = 0;

  const buttons = phases.map((phase, i) => {
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = phase.name;
    button.addEventListener("click", () => selectPhase(i));
    timeline.append(button);
    return button;
  });

  function tone(index) {
    if (index === unstable) return "fault";
    return index >= converging ? "gold" : "ice";
  }

  function updateControls() {
    const phase = phases[active];
    terminal.dataset.phase = phase.id;
    name.textContent = phase.name;
    detail.textContent = phase.detail;
    status.dataset.tone = tone(active);
    for (let i = 0; i < buttons.length; i++) {
      const button = buttons[i];
      button.setAttribute("aria-pressed", String(active === i));
      button.dataset.tone = tone(i);
      button.style.setProperty("--progress", "0");
    }
    play.disabled = active === unstable;
    play.textContent = { running: "暂停回放", paused: "继续回放", manual: active === complete ? "重新播放" : "播放序列" }[transport];
    fault.textContent = active === unstable ? "恢复演算" : "模拟失稳";
    updateProgress();
  }

  function updateProgress() {
    const duration = phases[active].duration;
    const progress = duration > 0 && transport !== "manual" ? elapsed / duration : Number(active === complete);
    buttons[active].style.setProperty("--progress", String(Math.min(1, progress)));
  }

  function selectPhase(index) {
    if (index === unstable) {
      if (active !== unstable) enterFault();
      return;
    }
    transport = "manual";
    checkpoint = null;
    activate(index, 0);
  }

  function activate(index, offset) {
    starting = shown;
    transitionAge = 0;
    settleWhilePaused = transport === "paused";
    elapsed = offset;
    active = index;
    dirty = true;
    updateControls();
    queueFrame();
  }

  function enterFault() {
    checkpoint = { active, elapsed, transport };
    transport = "manual";
    activate(unstable, 0);
    if (document.activeElement === play) fault.focus();
  }

  function togglePlay() {
    if (active === unstable) return;
    if (transport === "running") {
      transport = "paused";
      updateControls();
      return;
    }
    if (transport === "paused") {
      transport = "running";
      updateControls();
      queueFrame();
      return;
    }
    transport = "running";
    activate(dormant, 0);
  }

  function toggleFault() {
    if (active !== unstable) {
      enterFault();
      return;
    }
    const resume = checkpoint;
    checkpoint = null;
    transport = resume.transport;
    activate(resume.active, resume.elapsed);
  }

  function setSceneQuality() {
    scene.applyQuality(quality.value, reduced.matches);
    terminal.dataset.quality = reduced.matches ? "still" : quality.value;
    dirty = true;
    queueFrame();
  }

  function setObservation(enabled) {
    observing = enabled;
    chrome.hidden = enabled;
    restore.hidden = !enabled;
    terminal.dataset.view = enabled ? "observe" : "terminal";
    if (enabled) {
      window.scrollTo(0, 0);
    } else {
      observe.focus({ preventScroll: true });
    }
    dirty = true;
    queueFrame();
  }

  function queueFrame() {
    if (document.hidden || scheduled) return;
    clearTimeout(idleTimer);
    idleTimer = 0;
    scheduled = requestAnimationFrame(frame);
  }

  function activity() {
    const phase = phases[active];
    if (!scene.interval) return phase;
    const duration = active === converging ? 4.6 : active === unstable ? .8 : 1.45;
    const blend = ChaosScene.smooth(transitionAge / duration);
    if (blend === 1) return phase;
    return Object.fromEntries(channels.map((key) => [key, ChaosScene.mix(starting[key], phase[key], blend)]));
  }

  function frame(now) {
    scheduled = 0;
    if (document.hidden) return;
    const delta = clock === null ? 0 : Math.min((now - clock) * .001, .15);
    clock = now;
    const interval = scene.interval;
    if (transport !== "paused") time += delta;
    if (transport !== "paused" || settleWhilePaused) transitionAge += delta;
    if (shown === phases[active]) settleWhilePaused = false;

    if (transport === "running") {
      elapsed += delta;
      if (elapsed >= phases[active].duration) {
        const next = active + 1;
        const remainder = elapsed - phases[active].duration;
        if (next === complete) transport = "manual";
        activate(next, remainder);
      } else {
        updateProgress();
      }
    }

    const repaint = dirty || scene.invalidated;
    const sinceDraw = now - lastDraw;
    if (repaint || (interval && (transport !== "paused" || settleWhilePaused) && sinceDraw >= interval)) {
      shown = activity();
      scene.render(time, Number.isFinite(sinceDraw) ? Math.min(sinceDraw * .001, .12) : .12, shown, Number(scenario.value), repaint);
      lastDraw = interval && Number.isFinite(sinceDraw) && !repaint ? now - (sinceDraw % interval) : now;
      dirty = false;
    }

    if (interval && (transport !== "paused" || settleWhilePaused)) {
      queueFrame();
    } else if (transport === "running" && !scheduled) {
      idleTimer = window.setTimeout(queueFrame, 100);
    } else if (!scheduled) {
      clock = null;
    }
  }

  play.addEventListener("click", togglePlay);
  fault.addEventListener("click", toggleFault);
  observe.addEventListener("click", () => setObservation(true));
  restore.addEventListener("click", () => setObservation(false));
  viewport.addEventListener("click", () => { if (observing) setObservation(false); });
  quality.addEventListener("change", setSceneQuality);
  reduced.addEventListener("change", setSceneQuality);
  scenario.addEventListener("change", () => {
    if (active === unstable) {
      checkpoint = { active: dormant, elapsed: 0, transport: checkpoint.transport };
      dirty = true;
      queueFrame();
    } else if (transport !== "manual" || active === complete) {
      activate(dormant, 0);
    } else {
      dirty = true;
      queueFrame();
    }
  });
  document.addEventListener("visibilitychange", () => {
    clock = null;
    if (document.hidden) {
      cancelAnimationFrame(scheduled);
      clearTimeout(idleTimer);
      scheduled = 0;
      idleTimer = 0;
    } else {
      dirty = true;
      queueFrame();
    }
  });
  window.addEventListener("keydown", (event) => {
    if (event.repeat || event.altKey || event.ctrlKey || event.metaKey ||
        (event.target instanceof Element && event.target.closest("select, input, textarea, [contenteditable=true]"))) return;
    if (event.key.toLowerCase() === "h" || (observing && event.key === "Escape")) {
      event.preventDefault();
      setObservation(!observing);
    }
  });

  updateControls();
  setSceneQuality();
})();
