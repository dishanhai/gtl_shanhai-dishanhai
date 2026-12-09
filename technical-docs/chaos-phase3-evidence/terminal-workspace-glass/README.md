# 混沌演算：玻璃工作台复验

基线为草稿 PR #78 的 `c57390c170d6107d33bc11b8fca4f4d98773c028`。旧 JAR SHA-256 为
`fcfb19a1b48d41ce6fbc4c85e5246b31b946276f8f1538e4c192162001ed35b5`。

## 源码与决策

- 实机旧版存在固定左栏与默认右栏；实际绘制虽像浮层，中央视口仍永久让出左右宽度，320×240 更明显。总览、诊断和观测有多个重复状态出口。启停成功共用「服务器已接受启用设置」，因此停止也显示启用。
- 放弃首轮建议的固定顶导航。采用普通 Chat 二次排版建议里的临时列表：左上角的集团识别、当前页和下拉符号共享一个入口，八个模块只在打开时出现；选页或 Escape 后退出并回焦。保留数字 1–8 快捷键。
- 各页按内容组织：总览留给真实主机模型，实际阶段与局部条件独立，底部是实际运行数值与启停、观测；观测不默认开参数；诊断先给结论、实际位置与证据，已有事件照实展示，没有项目时不伪造。条件详解、结构/任务/资源保留原数据。只有实时异常位置精确落在代码已知部件时才显示定位入口。
- 主按钮用共享场景上的银边、冷白粗体和明暗区分，不再用青色填充。次按钮减弱材质、只读字段不伪装成控件，警示用琥珀/红。复用已有空间材质采样、轻量和减少动效路径，不另建全屏模糊；不改任何天体颜色、GLSL、Rust 或机器生产逻辑。
- 点击控制时仍用既有确认、序列、服务端授权和状态版本；匹配回执保留原发送动作。确认启动和确认停止的文本不同，既不声称开始生产，也不声称已经停稳。拒绝、超时及未确认保留独立语义。

## 验证入口

用已有 Forge 1.20.1 的 `OrbitalAccess` 固定存档模板，以新的目标目录运行，不要指向正在使用的游戏实例：

```text
python -B tools/chaos/terminal_ui_forge.py TEMPLATE NEW_OUTPUT GT_SHANHAI_JAR SHBUI_RUNTIME_JAR SHCLIB_RUNTIME_JAR --interactive --workspace --width 1440 --height 900 --scale 2
python -B tools/chaos/terminal_ui_forge.py TEMPLATE SECOND_NEW_OUTPUT GT_SHANHAI_JAR SHBUI_RUNTIME_JAR SHCLIB_RUNTIME_JAR --interactive --workspace --width 640 --height 480 --scale 2
```

启动前后按同旧存档模板分别复制；简中、标准 LDR、同 RTX 4060 Laptop、同一控制器入口，设备数据以实际服务端快照为准。640×480 为物理尺寸，GUI 2 的逻辑尺寸为 320×240。独立 FBO 与原生游戏窗口截图分别记录。单次 SHDT 采样不是显示端 FPS；不承诺整机加载加速、Oculus 光影包兼容或 GPU 重负载提升。
