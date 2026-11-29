# 数据定义、扩展与兼容

## 当前档案资源格式

客户端在 Forge 资源准备阶段读取 `assets/<namespace>/engineering/civilization/<chapter>.json`，每个文件一个可翻页章节。使用资源包优先级覆盖同路径文件，第三方按自己的命名空间新增章节。基础章按文件名排序，其余章随后按路径排序。同一语义使用稳定编号，翻译键由资源命名空间与本地键派生。

```json
{
  "entries": [
    {"code":"UU-CIV-FANTASIA", "key":"civilization", "status":"PUBLIC", "gate":"PUBLIC"}
  ]
}
```

`code` 是条目公开编号，跨章唯一。`key` 为小写字母、数字和下划线，组合为 `<namespace>.civilization.entry.<key>` 及 `.body`。章节使用 `<namespace>.civilization.chapter.<chapter>`，正文空行开始新段。`status` 记录档案状态，接受 `PUBLIC ARCHIVED RESEARCH THEORY VERIFIED INCOMPLETE PARTIAL UNKNOWN`。`gate` 读取真实终端证据。

| Gate | 验证依据 |
| --- | --- |
| `PUBLIC` | 公开资料。 |
| `FORMED` | 已同步结构成型，或该终端已有批次完成记录。 |
| `EXTRACTED` | 当前终端同步到实际完成批次。 |
| `LINKED` | 归墟摘星共鸣处于 `working`。链路离线后可再次连接阅览。 |
| `LEGACY` | 已同步玩家个人领取记录。 |

空文件、重复编号、未知状态、错误字段及解析错误记录至客户端日志。错误章节可独立排除。应用重载后替换完整列表，按资源 ID 尽可能保留所选章节。当前可见门槛属于档案呈现，数据包本体公开。未来涉及真实权限的服务端秘档需使用投影或请求接口。永久发现和跨终端共享按后续统一档案服务处理。

## 主数据归属

| 数据 | 当前或下一消费入口 |
| --- | --- |
| 文明时代、历史、理论、机构、协议、档案 | 当前章节 JSON 及标准 `lang`。当时代或协议参与实际验收时，服务端引入独立的稳定 ID 与条件。 |
| 产品、工程分类、产品关系 | `engineering/catalog.json` 保留既有产品、组织和系列。文明档案编号不参与物品注册和迁移。 |
| 星源、设备四级、科技节点、依赖、加成 | `data/gt_shanhai/star_lifter/evolution.json` 为现有运行配置。文明级新增领域确有运行需求时增加各自的服务端数据条目，并引用现有定义。 |
| 传承、事件状态与发放 | `StellarLegacy` 和已存世界账本，档案数据只负责显示。其他真实事件按其现有的授权和存档来源接入。 |
| 主题、SVG、Shader、动画 | 品牌与动态资源由客户端资源系统及项目已有 UUK/SHBUI 接口管理。后续接入真实消费者时配置所需的资源 ID 与主题映射。 |
| 多语言 | `assets/gt_shanhai/lang/{zh_cn,zh_tw,en_us}.json`。业务使用 ID、枚举、测量值与授权回执。 |

GTSH 持有机器、配方、数据包、服务端进度及领域遥测。SHBUI/UUK 持有公共布局、命中、主题过渡、矢量缓存与 UI 资源生命周期。SHCLIB/ULK 持有可复用的核心接口。Java 处理 Forge、GTCEu、原版生命周期与 JEI/Jade 接入，Kotlin 处理档案、状态与交互，Rust 用于实测必要的数值和几何热点，Shader 负责 GPU 视觉。共享接口先验证提供方版本，再验证 GTSH 消费方。

新增服务端节点需具备稳定命名空间、可检测环的依赖、引用完整性、非负有限代价和明确生效条件。资源重载使用上一版有效快照与唯一版本提交语义。存档字段增加时读取旧版本默认和必要迁移，热加载避免重新发放既已领取事件。第三方可以添加档案与现有配方，涉及实际研究、跨域运算或修改收益时由服务端验证。
