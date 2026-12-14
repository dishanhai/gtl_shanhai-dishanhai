# 千载星辰、星律云端样板库与全息菜单：Forge 1.20.1 联调

## 从旧版本迁移

基线为 `fc9d4119`。千载星辰新增四层球壳、控制舱、发电和合成配方、科研链路、运行终端、Jade 题签及世界加载场景。网络协议从 42 更新为 43，客户端与服务端请一起升级。请先在存档副本验证，不要用不同版本的客户端和服务端测试功能。

在新检出中执行 `bash .github/prepare-gtl.sh`，或从[开发交付流程](development-delivery.md)的共享库准备入口执行。脚本按 SHA-256 校验以下公开输入；已有文件不匹配时停止，不覆盖。

- 运行依赖：[GTLAdditions 3.6.9Custom-fix1](https://github.com/Dragonators/GTLAdditions/releases/tag/v3.6.9Custom-fix1)、[GTLCore 1.2.3.3-fix5](https://github.com/Dragonators/GTLAdditions/blob/00ea0b0e41da7cc328df24692960ffd87844cc25/libs/gtlcore-1.2.3.3-fix5.jar)。按前者的模组清单配齐依赖，包括双端 SGJourney 0.6.55 和客户端 Embeddium ≥ 0.3.19、Oculus ≥ 1.7.0、Fusion ≥ 1.3.16。
- 未带 fix1 的 3.6.9Custom 仅用于旧版输入谓词回归。不要将它与 fix1 一起安装。
- 保留本仓的 KotlinForForge 4.12.0 Jar-in-Jar 打包。单靠上游内含的 4.11 不满足本模组的 `[4.12,5)` 要求。SH-Better-UI 和 SH-Common-Lib 继续独立安装。

## 复核入口

结构蓝图、方块资源和三语指引已作静态检查。正式构建使用 `.github/build-forge.sh` 的 `fullTest`、打包和两份 `verifyModJar`。结构检查和打包均不能代替下列现场复验：

- [ ] 在相同的存档副本、视角、语言和 GUI Scale 下记录原版与候选 JAR 的实际加载版本及画面。分别检查 320×240、480×270、640×480、960×540 逻辑窗口，复核页面切换、读数、键盘焦点、三语长文本、Jade 和加载场景。
- [ ] 固定帧与相机，对比关闭玻璃、启用玻璃和源纹理不可用三种情况。检查遮罩外像素、罩内折射、选层拾取和父渲染目标恢复；区分离屏、Forge 与 Oculus 光影实测。
- [ ] 主机切换模式和启停分别观察服务端回读与实际配方推进；多发射仓共享算力，核对摘星者科研接收舱断线和重连的结算。
- [ ] 星律云端样板库：校验并发取回、背包不足、拆机重载后不丢失不重复；对同库多人预览测服务端耗时。
- [ ] 全息菜单：核对不同视角下投影与命中一致、拖动取消、编辑确认、键盘导航和朗读。记录实际回执，不以预览代替提交。
