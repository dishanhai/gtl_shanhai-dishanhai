# 文化事件数据包与服务端 API

Forge 1.20.1 在启动和 `/reload` 时读取 `data/<命名空间>/culture/events/<路径>.json`，每个文件定义一个事件。同路径使用数据包优先级。单条定义格式错误或 ID 冲突时，服务端记录文件、来源和原因，并继续加载其余条目。

默认发行和 `originalResourcesJar` 都使用 EECC 编译的 `data/gt_shanhai/easter_eggs.bin`。内置事件的 ID、字段与已有存档沿用文化系统契约。

数据包作者仍使用原来的 JSON 路径和格式。外部数据包可覆盖同路径事件或新增事件；移除覆盖后执行 `/reload`，内置事件会恢复。[BIN 格式和编译任务](../easter-egg-compiler.md)随源码维护，源文件仍在 [`src/main/eastereggs/server/`](../../src/main/eastereggs/server/)。

## 事件定义

```json
{
  "schema_version": 1,
  "category": "research",
  "department": "fantasy_technology",
  "rarity": "special",
  "scope": "player",
  "once": true,
  "trigger": {
    "type": "example_research_receipt",
    "target": "prototype_accepted"
  },
  "conditions": [
    { "type": "attribute", "key": "sample_count", "operator": ">=", "value": 3 }
  ],
  "presentation": {
    "type": "terminal_notification",
    "title": "example.culture.receipt.title",
    "content": "example.culture.receipt.content",
    "duration_ticks": 100,
    "dismissible": true
  },
  "actions": [
    { "type": "unlock_archive", "id": "example:prototype_notes" }
  ]
}
```

示例使用扩展包自己的命名空间与翻译键。游戏内入口应在真实操作成功后发送 `example_research_receipt`，并传入实测样本数。为标题、正文和署名补充对应语言资源后，客户端可独立调整展示文案。

| 字段 | 规则 |
| --- | --- |
| `schema_version`、`id` | 当前版本为 1。省略 ID 时用 `<命名空间>:<路径>`，改名时保留已有的显式 ID 可延续存档记录。 |
| `trigger.type`、`trigger.target` | 类型必填。指定目标时精确匹配，省略目标时接收此类别的全部合法目标。 |
| `category`、`department` | 类别默认沿用触发类型。部门必填，署名使用 `gt_shanhai.culture.department.<department>` 对应的翻译。 |
| `rarity`、`weight`、`probability`、`priority`、`pool` | 默认为 `daily`、1、该稀有度基础概率、0、触发类型。概率范围 0 至 1。 |
| `scope`、`once` | 范围可为 `player`、`device` 或 `world`。普通事件默认玩家范围、允许重复。唯一事件默认整个存档一次。设备范围依据维度和设备坐标识别。 |
| `cooldown_ticks`、`group`、`group_cooldown_ticks` | 重复事件默认有 1200 刻冷却。可为同一玩家的不同事件设置共同冷却，组冷却默认沿用事件冷却。 |
| `presentation` | `title` 和 `content` 为翻译键。可传 `icon`、`animation`、`sound`、`duration_ticks` 和 `dismissible`。展示受客户端偏好控制。 |
| `actions` | `unlock_archive` 和 `unlock_achievement` 接受有命名空间的 ID。档案与成就的展示信息由客户端目录提供。 |

内置稀有度依次为 `daily`（10%）、`special`（1%）、`rare`（0.1%）、`very_rare`（0.01%）、`legendary`（0.001%）、`fantasy`（0.0001%）和 `unique`（符合条件即触发）。兼容别名 `common`、`uncommon`、`epic`。每个有效操作中，同一个池先挑选满足条件的最高优先级和稀有度层。每层按权重选择一个候选，只对选中的候选掷一次概率。未命中可尝试下一层，同池每次最多触发一个条目。文化随机数独立于原版与设备使用的随机数。

## 条件和连续记录

全部条件通过后，事件才进入随机候选。设备位置应来自已经核验的控制器或实体上下文。

| `conditions[].type` | 参数 |
| --- | --- |
| `interaction_count` | `value` 是合法操作计数阈值，`operator` 默认为 `>=`。同一玩家的触发类型与目标在整个存档内独立计数，重复操作受间隔限制。 |
| `attribute` | `key` 和 `value` 比较当前操作的真实属性。`operator` 默认为 `==`，数值支持 `!=`、`<`、`<=`、`>`、`>=`，并精确处理整数。服务端提供 `world_day`、`day_time` 和 `weather`。天气取值为 `clear`、`rain`、`thunder`。 |
| `dimension` | `value` 为维度 ID。 |
| `date` | `value` 为服务端日历的 `MM-dd`。 |
| `event_triggered`、`event_missing` | `id` 为已定义事件 ID，`scope` 默认为 `player`。可串联玩家历史、当前设备历史或存档历史。 |

## Java、Kotlin 与 KubeJS

可通过 `com.dishanhai.gt_shanhai.common.culture.CultureEvents` 从服务端游戏入口发送经过核验的信号。

```java
CultureEvents.emit(player, "example_research_receipt", "prototype_accepted",
        verifiedControllerPosition, Map.of("sample_count", acceptedSampleCount));
```

无设备和附加属性时，可调用三个参数的 `emit(player, type, target)`。设备事件只有在完成真实状态变化后才调用 `emitNearby(level, position, radius, type, target, attributes)`，由服务端选择范围内最近的有效玩家。调用均使用真实 `ServerPlayer`，玩家、设备和进度校验由各业务入口负责。

服务端 KubeJS 可使用相同 API。以下函数由脚本自己的有效操作回执调用。

```js
const CultureEvents = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.CultureEvents')
const ServerMap = Java.loadClass('java.util.Map')

function publishAcceptedPrototype(player, verifiedPosition, acceptedSampleCount) {
  CultureEvents.emit(player, 'example_research_receipt', 'prototype_accepted',
    verifiedPosition, ServerMap.of('sample_count', acceptedSampleCount))
}
```

服务器代码可通过 `hasArchive(player, id)` 和 `hasAchievement(player, id)` 查询个人收藏。客户端网络只接受当前连接账户的展示快照和新发现，客户端请求只包含读取动作。技术分享和科研的实际奖励继续使用各自的正式回执。

## 存档与管理

服务端规则保存在当前存档的 `serverconfig/gt_shanhai-culture.toml`。默认启用文化事件、实体联动、员工关怀和隐藏交互。默认有效操作间隔为 20 游戏刻。概率倍率用于随机条目，概率为 1 的确定事件仍由实际条件和总开关控制。

`data/gt_shanhai_culture.dat` 保持独立版本，并批量保存操作计数、发现次数、首次和最近刻度、冷却、去重范围、成就和档案。一次结算中新增收藏与命中记录写入同一份快照。写盘失败保留上一个完整快照，服务器可在后续保存周期重试。异常退出可能回到之前的完整快照。无法解读的原存档以只读方式保留。历史同步最多携带最近 128 项可解读文化事件，并发送完整的个人成就与档案收藏集合。

| 管理命令 | 用途 |
| --- | --- |
| `/gtsh_culture list [page]` | 分页列出事件 ID。 |
| `/gtsh_culture show <id>` | 显示概率、范围、条件和收藏动作。 |
| `/gtsh_culture why <id> [device]` | 以当前玩家和可选设备位置检查已知条件、操作间隔和冷却。未执行的业务操作没有属性回执，相关条件会显示未通过。 |
| `/gtsh_culture preview <id>`、`preview_rarity <rarity>` | 在当前客户端预览事件，独立于正式结算。 |
| `/gtsh_culture roll <id> <trials>` | 用固定种子重复指定事件的单次概率，最多十万次。 |
| `/gtsh_culture history`、`export` | 检查个人历史，或把诊断写入当前世界目录。 |

调试命令需要管理员权限等级 2，且服务端需开启 `adminDiagnostics`。Forge 性能分析器可查看 `gt_shanhai.culture`、`gt_shanhai.culture.nearest_player`、`conditions_and_selection`。
