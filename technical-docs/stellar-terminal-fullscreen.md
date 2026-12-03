# 摘星者控制终端全屏

本文记录首版全屏方案。独立工作台见[全屏工作台专项](stellar-terminal-workbench-20261201.md)，上一个投影布局版本见[控制终端 2.0](stellar-terminal-2.0-20261201.md)。

控制终端右上角的展开按钮会把当前面板放大至窗口可用区域。再次点击该按钮或按 Esc 回到普通大小，保留当前页签、容器和物品栏。预览工具栏继续提供全屏观测。

## 实现

- `StarLifterTerminalDisplay` 按原生面板及可见 GT 控件计算等比例布局。它使用 UUK 的 `ViewportTransform`，以同一坐标变换处理绘制、裁剪、鼠标和拖动。
- `StarLifterTerminalDisplayMixin` 在现有 LDLib 容器内应用变换。物品栏继续使用原生 Slot 与服务端容器。开启或退出全屏时沿用终端的物品栏交互检查。
- `StarLifterTerminalView` 提供入口，并将观测与科技树的动画锚点映射到屏幕位置。三维预览会按终端的当前放大倍率调整缓冲区分辨率。
- 全屏期间收起 JEI 与 EMI 的容器覆盖层，退出后恢复。配方按钮仍可打开配方界面。

## 验证入口

- `StarLifterTerminalDisplayTest` 覆盖宽屏、窄屏、较高 GUI 缩放和物品格坐标往返。
- `src/test/kubejs/star_lifter_terminal_display_client.js` 从真实主机打开终端，检查全屏入口、恒星页切换、GUI 缩放调整、原生物品槽取放以及 Esc 恢复。

## 验证结果

- Forge 47.4.16 发行包构建成功，摘星者全屏、启动动画、科研、认证及实训相关 JVM 测试共 40 项通过。
- 隔离客户端从真实主机进入全屏，成功切换恒星页、拖动三维预览、在 GUI 缩放 2 和 4 下保持容器，取出并放回真实物品，按 Esc 回到同一终端及页签。夹具记录 10 条通过。
- 发行产物为 `build/libs/gt_shanhai-4.9.5.Alpha.4.jar`，SHA-256 为 `47DBCEA85A01260A962927208F804270FC165005D6C6F45AB554F3C5EFEF5830`。隔离测试副本与发行产物哈希相同。
