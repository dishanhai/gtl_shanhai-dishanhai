# OpenGL 程序 BIN 缓存

默认关闭。需要对比时，在客户端 JVM 参数中加 `-Dgtsh.glProgramCache=true`。
游戏目录 `cache/gt_shanhai/gl-programs/` 内每个程序一个本机 `.bin`；可以删除，不影响存档或资源。文件不会进入发布包，也不会替换显卡驱动自己的缓存。

接入摘星者和 Genesis 加载画面、黑洞收容渲染、黑白洞 HDR 后处理与白洞粒子计算。缓存键包含完整 GLSL、输入输出绑定、GPU 和驱动标识。文件损坏、键不匹配、驱动拒绝或不支持程序二进制时，按原来的 GLSL 路径编译。此机制不改变每帧渲染逻辑，也没有接管 Minecraft 的 ShaderInstance 加载。

复测：`gradle shaderProgramCacheGpuProbe`。探针用 12 个实际程序验证生成、命中、源码变化和损坏重建；分别记录首次编译并写入、驱动已热身时 GLSL 重建与 BIN 读取的耗时，不计入整游戏启动时间。

