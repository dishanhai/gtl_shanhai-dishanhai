# Motion and UI quality

Source: GTSH-Forge-terminal · runtime · sampling: callback · capture-relative-monotonic. Target: 120 FPS (8.333 ms).

Callback and application frame-start cadence are not displayed FPS. No cross-clock correlation is performed. Stalls and local freezes are diagnostic candidates, not automatically CI failures. Visual judgment still requires human review.

## Coverage

Planned cases executed: 11/11. No full-project coverage is inferred.
- button-press: 1 executions; required checks not verified in every execution: []
- danger: 1 executions; required checks not verified in every execution: []
- material: 1 executions; required checks not verified in every execution: []
- nav-indicator: 1 executions; required checks not verified in every execution: []
- opening: 1 executions; required checks not verified in every execution: []
- page-transition: 1 executions; required checks not verified in every execution: []
- reduced-motion: 1 executions; required checks not verified in every execution: []
- repeat-slider: 1 executions; required checks not verified in every execution: []
- scroll: 1 executions; required checks not verified in every execution: []
- toggle: 1 executions; required checks not verified in every execution: []
- tooltip-entry: 1 executions; required checks not verified in every execution: []

## Executions

### button-press (button-press)

Observation: **motion-observed** · 111 samples · 0 explicit gaps.
Sample intervals: 110, P95 10.273 ms, P99 11.111 ms, max 11.145 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 29749.345–30511.644 ms on capture clock
- press-and-release: pass

### danger (danger)

Observation: **motion-observed** · 112 samples · 0 explicit gaps.
Sample intervals: 111, P95 10.274 ms, P99 11.111 ms, max 11.605 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 27534.206–28201.998 ms on capture clock
- single-warning-and-setting: pass

### material (material)

Observation: **expected-stillness** · 112 samples · 0 explicit gaps.
Sample intervals: 111, P95 10.490 ms, P99 10.755 ms, max 11.422 ms.
Sample stall candidates: 0.
Local freeze candidates: 0.
- material-change: pass

### nav-indicator (nav-indicator)

Observation: **motion-observed** · 112 samples · 0 explicit gaps.
Sample intervals: 111, P95 10.704 ms, P99 12.384 ms, max 12.464 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 19391.868–20109.038 ms on capture clock
- pointer-hit: pass

### opening (opening)

Observation: **motion-observed** · 106 samples · 0 explicit gaps.
41.278 ms before the first sample; this part of the window was not observed.
Sample intervals: 105, P95 10.517 ms, P99 11.710 ms, max 30.047 ms.
Sample stall candidates: 1.
- 18044.259–18074.306 ms on capture clock
Local freeze candidates: 1.
- 18263.373–18949.270 ms on capture clock
- hand-entry: pass

### page-transition (page-transition)

Observation: **motion-observed** · 112 samples · 0 explicit gaps.
Sample intervals: 111, P95 10.101 ms, P99 10.292 ms, max 10.699 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 22831.731–23572.050 ms on capture clock
- keyboard-guide: pass

### reduced-motion (reduced-motion)

Observation: **expected-stillness** · 109 samples · 0 explicit gaps.
Sample intervals: 108, P95 10.314 ms, P99 11.403 ms, max 29.860 ms.
Sample stall candidates: 0.
Local freeze candidates: 0.
- snaps-transition: pass

### repeat-slider (repeat-slider)

Observation: **motion-observed** · 112 samples · 0 explicit gaps.
Sample intervals: 111, P95 10.071 ms, P99 10.248 ms, max 10.962 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 25124.194–25883.162 ms on capture clock
- setting-returned: pass

### scroll (scroll)

Observation: **motion-observed** · 112 samples · 0 explicit gaps.
Sample intervals: 111, P95 10.657 ms, P99 12.252 ms, max 13.788 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 21795.036–22419.547 ms on capture clock
- moves-viewport: pass

### toggle (toggle)

Observation: **motion-observed** · 110 samples · 0 explicit gaps.
Sample intervals: 109, P95 10.281 ms, P99 12.019 ms, max 27.951 ms.
Sample stall candidates: 1.
- 26548.250–26576.201 ms on capture clock
Local freeze candidates: 2.
- 26304.313–26548.250 ms on capture clock
- 26576.201–27041.248 ms on capture clock
- setting-returned: pass

### tooltip-entry (tooltip-entry)

Observation: **motion-observed** · 107 samples · 0 explicit gaps.
56.379 ms before the first sample; this part of the window was not observed.
Sample intervals: 106, P95 10.222 ms, P99 11.151 ms, max 11.727 ms.
Sample stall candidates: 0.
Local freeze candidates: 1.
- 20562.871–21262.226 ms on capture clock
- native-item-hover: pass

Quality checks: 11 passed, 0 failed, 0 skipped.

Checks failed or unexpected static motion: 0. Coverage or observation gaps: 0.
