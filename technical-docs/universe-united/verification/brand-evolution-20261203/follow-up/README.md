# 文明视觉与开屏复验

## Forge 构建与交互

JDK 21 与 Forge 47.4.16。发行包 `gt_shanhai-4.9.5.Alpha.4.jar` 的 SHA-256 为 `41548B51161E8C28B919BA6D5479454485B3987E6972CF025B074D88DCF2E2A4`，与隔离实例安装件一致。

- `check releaseJar` 和 `verifyModJar` 通过。JVM 3,143 项通过、1 项跳过，Rust 8 项与 26 个结构包通过。三语扫描零错误。首次整仓构建遇到样板缓存舱调用私有方法，隔离源码快照又遇到同期样板接口类型差异。共享代码更新后，最终包直接由当前工作区构建。[构建原始输出](brand-full-review-build-rerun.log) · [发行包检查](brand-full-review-verify.log) · [三语扫描](brand-full-review-guidance.log)
- 1440 × 900、GUI Scale 2、简体中文和隔离存档。35 项客户端断言覆盖键盘进入观星台、星图平移与撤销、分支返回保留位置、标准与完整版、工程版、低动效、创世纪纪念模式、静音、跳过、资源重载及以太相引擎铭牌。隔离存档保存完成，进程退出。ModernFix 退出时报告 BufferBuilder 清理警告，先前候选也有同类记录。[实机断言](forge-assertions.txt)
- [16 秒开屏实录](https://raw.githubusercontent.com/dishanhai/gtl_shanhai-dishanhai/6f91a8c2e79d94e89c955b8fc369a2641c42a519/technical-docs/universe-united/verification/brand-evolution-20261203/follow-up/starfire-forge.mp4) 由 320 张客户端原始帧按实际[采集时间](film-timing.csv)编排为 30 FPS。后期拼入同一发行 JAR 的原创 OGG，实机音轨在运行时通过 OpenAL 播放状态验证。

主菜单按钮复验另开客户端。首轮在操作按钮前遇到 `glfw.dll` 访问冲突，Java 栈停在 `RenderSystem.limitDisplayFPS`。第二轮用同一发行 JAR 并仅在测试 JVM 中排除该方法的 JIT 编译，完成启动后，桌面控制被用户停止。公告按钮及返回路径仍待复验，本轮启动的隔离进程均已退出。

## 截图与 SVG

- [深空观星台](brand-observatory.png) · [知识中枢全域星图](brand-knowledge-atlas.png) · [归墟分支](brand-guixu-atlas.png) · [重载后星图](brand-atlas-after-reload.png)
- [创世纪纪念模式](brand-genesis-archives.png) · [品牌墙](brand-brand-wall.png) · [控制器正面铭牌](brand-world-plate.png) · [机控铭牌](brand-industrial-plate.png)
- [全域和四张分支集合徽记](collections.png) 由 JSVG 2.2.0 以 512 × 512 离屏渲染。全域集合为 16 个徽记，直属部门集合为 7 个，恒星、空想与归墟分支分别为 2、6、4 个。五张图均检查 1024 坐标系、SVG 语义 ID、成员及可见绘制结果。

## 资源体积与帧时间

发行 JAR 内五份集合 SVG 与源码逐字节一致，ZIP 条目通过完整性检查。新增分支及全域 SVG 修改增加 23,509 B 压缩数据，Markdown 档案增加 1,363 B 压缩数据。[JAR 条目对照](brand-full-review-package.csv)

| 同机采样，P95 | 先前候选 | 本轮候选 |
| --- | ---: | ---: |
| 完整开屏 CPU | 1.067 ms | 1.587 ms |
| 完整开屏 GPU | 0.401 ms | 0.713 ms |
| 录制期间整帧起始间隔 | 19.157 ms | 44.317 ms |

两轮都包含录制读回，整帧采样分别覆盖 1,382 和 473 帧。本轮帧间隔中位为 33.056 ms，先前候选为 10.367 ms。进程负载及画面调度未锁定为单变量，仍需以固定窗口焦点、限帧、画质和相同素材采样复核。长时间显存和缓存回收另行验证。[采样明细](profile-summary.csv)
