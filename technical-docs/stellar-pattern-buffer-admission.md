# 山海机器的样板总成接入限制

Forge 1.20.1 山海多方块只允许通过星律样板总成和星律样板代理接入样板输入。普通物品、流体仓与装配矩阵的 ME 样板核心按各机器原有结构规则接入。

## 停工与诊断

- [结构检查](../src/main/java/com/dishanhai/gt_shanhai/mixin/StellarPatternBufferStructureMixin.java)在 GTCEu 找到匹配结构后核对匹配到的部件。只要有不兼容的总成或代理，本次成型失败。已成型机器改装时沿原生结构失效流程停工。替换为允许的部件后，沿原生成型流程恢复。
- [旧存档复查](../src/main/java/com/dishanhai/gt_shanhai/mixin/StellarPatternBufferLoadMixin.java)在启用限制时，为加载后仍标记成型的控制器安排一次 GTL 的正常结构复查。
- [服务端告警](../src/main/java/com/dishanhai/gt_shanhai/common/machine/part/StellarPatternBufferAdmission.java)向距控制器或冲突部件 32 格内的玩家发送提示音和聊天告警。告警指出控制器坐标、冲突总数和首个部件。红框持续 15 秒，单次最多标出 256 个位置。相同冲突的自动结构复查不会重复发出告警，右击控制器可重看。
- [物品提示](../src/main/java/com/dishanhai/gt_shanhai/client/StellarPatternBufferAdmissionTooltip.java)在安装前显示接入说明。简中、繁中和英文均有文案。限制提示使用条件句，避免客户端根据本地配置误报专服状态。
- [归墟视界枢核手册](../src/main/resources/assets/gt_shanhai/guides/gt_shanhai/guide/machine/guixu_vision_core.md)已同步接入限制、告警入口和兼容开关。
- [客户端配置注册](../src/main/java/com/dishanhai/gt_shanhai/GTDishanhaiMod.java)将包含 Cloth Config 界面引用的设置限定在客户端初始化。首轮专服在该设置的静态初始化处被 Forge 的专服侧类加载检查中断。

## 配置

在游戏或专服的 `config/gt_shanhai/gt_shanhai-common.toml` 中调整。修改后重启实例。设为 `false` 可在旧存档过渡期间恢复原生结构准入。

```toml
[recipe_type_pattern_buffer]
requireStellarPatternBuffer = true
```

## 验证

- Forge `compileJava` 和隔离输出目录中的 `reobfJar` 均通过。指引文案检查零错误，文案检查器的 6 项单测通过。
- Forge 47.4.16 隔离专服的[验收脚本](../src/test/kubejs/stellar_pattern_buffer_admission_acceptance.js)通过。零点光子转换器接入普通输入总线后成型，换入小型 ME 和库存 ME 样板总成后停工并返回冲突数量及坐标。星律与超级样板代理混接时停工，换上星律代理后恢复。关闭开关后小型 ME 样板总成能重新接入。专服退出码为 0。
- 旧存档复验通过。将带小型 ME 样板总成且标记为成型的控制器存盘，在限制开启时重新加载。机器自动停工，结构错误指向实际总成坐标，专服退出码为 0。最终测试 JAR 的 SHA-256 为 `7ce3a7f08732664d5542c5e5537365e4d8a1370e40831e71eb275268ed0318e9`。
- 聊天告警、提示音、红框和物品 Tooltip 需用 Forge 客户端复验。
