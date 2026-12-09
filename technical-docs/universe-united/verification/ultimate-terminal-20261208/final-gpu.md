# Render performance

Target: 120 FPS (8.333 ms/frame). Budget checks use raw GPU frame timings and separate present/display interval checks.

## Frame cadence (FPS)

No present/display intervals captured. GPU execution times are not FPS.

## Expensive GPU stages

Ranked per scene and sample type. Budget share compares one stage's typical cost with the target frame budget. Stages may overlap or nest; shares do not add up to a frame.

| Scene | Rank | Stage | Data | n | Typical ms | P95 ms | Budget share |
| --- | ---: | --- | --- | ---: | ---: | ---: | ---: |
| live | 1 | StarLifter.Chaos.World3D | sample mean | 3225 | 1.979 | 3.516 | 23.8% |
| live | 2 | StarLifter.UltimateTerminal.Backdrop | sample mean | 2519 | 0.830 | 1.798 | 10.0% |
| live | 3 | StarLifter.WorldSubmission | sample mean | 3225 | 0.485 | 1.790 | 5.8% |
| live | 4 | StarLifter.CoronaDepthCopy | sample mean | 2958 | 0.461 | 1.782 | 5.5% |
| live | 5 | StarLifter.StarLifterUI.SceneColor | sample mean | 38 | 0.275 | 0.337 | 3.3% |
| live | 6 | StarLifter.StarLifterUI.GlassBlur | sample mean | 38 | 0.138 | 0.897 | 1.7% |
| live | 7 | StarLifter.CoronaVolume | sample mean | 2958 | 0.026 | 0.022 | 0.3% |
| live | 8 | StarLifter.DynamicRings | sample mean | 3225 | 0.026 | 0.029 | 0.3% |
| live | 9 | StarLifter.StarLifterUI.ScenePresent | sample mean | 184 | 0.025 | 0.019 | 0.3% |
| live | 10 | StarLifter.Collectors | sample mean | 2972 | 0.005 | 0.005 | 0.1% |
| live | 11 | StarLifter.RibbonDraw | sample mean | 2972 | 0.004 | 0.004 | 0.0% |
| live | 12 | StarLifter.SersEquipment | sample mean | 2972 | 0.003 | 0.004 | 0.0% |
| live | 13 | StarLifter.UltimateTerminal.ItemTooltip | sample mean | 160 | 0.002 | 0.003 | 0.0% |
| live | 14 | StarLifter.UltimateTerminal.Item | sample mean | 2427 | 0.002 | 0.002 | 0.0% |
| live | 15 | StarLifter.CollectorCurves | sample mean | 2972 | 0.001 | 0.001 | 0.0% |
| live | 16 | StarLifter.StellarSurface | sample mean | 2958 | 0.001 | 0.001 | 0.0% |
| live | 17 | StarLifter.CollectorParticles | sample mean | 2930 | 0.001 | 0.001 | 0.0% |

## GPU timings

Raw rows show sample median/p95. Probe summaries may already be averages or medians; their p95 is not inferred. Pass times may overlap and are not added.

| Scene | Metric | Kind | n | Median ms | P95 ms | Over budget | Baseline Δ ms |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: |
| live | StarLifter.Chaos.World3D | Pass | 3225 | 1.793 | 3.516 | — | -0.178 |
| live | StarLifter.CollectorCurves | Pass | 2972 | 0.001 | 0.001 | — | +0.000 |
| live | StarLifter.CollectorParticles | Pass | 2930 | 0.001 | 0.001 | — | +0.000 |
| live | StarLifter.Collectors | Pass | 2972 | 0.004 | 0.005 | — | -0.001 |
| live | StarLifter.CoronaDepthCopy | Pass | 2958 | 0.205 | 1.782 | — | -0.206 |
| live | StarLifter.CoronaVolume | Pass | 2958 | 0.019 | 0.022 | — | +0.000 |
| live | StarLifter.DynamicRings | Pass | 3225 | 0.026 | 0.029 | — | +0.000 |
| live | StarLifter.RibbonDraw | Pass | 2972 | 0.003 | 0.004 | — | +0.000 |
| live | StarLifter.SersEquipment | Pass | 2972 | 0.003 | 0.004 | — | +0.000 |
| live | StarLifter.StarLifterUI.GlassBlur | Pass | 38 | 0.016 | 0.897 | — | +0.000 |
| live | StarLifter.StarLifterUI.SceneColor | Pass | 38 | 0.269 | 0.337 | — | +0.000 |
| live | StarLifter.StarLifterUI.ScenePresent | Pass | 184 | 0.016 | 0.019 | — | +0.001 |
| live | StarLifter.StellarSurface | Pass | 2958 | 0.001 | 0.001 | — | +0.000 |
| live | StarLifter.UltimateTerminal.Backdrop | Pass | 2519 | 0.635 | 1.798 | — | — |
| live | StarLifter.UltimateTerminal.Item | Pass | 2427 | 0.001 | 0.002 | — | — |
| live | StarLifter.UltimateTerminal.ItemTooltip | Pass | 160 | 0.002 | 0.003 | — | — |
| live | StarLifter.WorldSubmission | Pass | 3225 | 0.196 | 1.790 | — | -0.273 |

Baseline matching: 14/17 current series matched. A match uses the same scene, metric and kind. Use identical hardware, resolution and workload.
