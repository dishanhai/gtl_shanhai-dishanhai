# 恒星工程入职引导 · UUHI-STC-ORI

## 入口与进度

首次进入摘星者科研工作台会显示欢迎页。控制终端、工作台工具栏、左侧工程导航和现场知识中枢的摘星者专题均可重新打开引导。玩家可选完整或快速课程，暂停、跳过或关闭首次提示，已完成的科研由服务端同步数据识别。查看知识中枢资料后，可沿现场工作台入口返回原步骤。

十章课程涵盖设备结构、科研和科技图谱、并行、现代化、结构认证、阶段晋升及实习。交互步骤使用真实按钮语义、节点选择及共用的三维结构预览。教学高亮随视图布局调整，工作台继续接收普通操作。课堂试算取设备当前理论上限，输入值仅存在于界面。

[课程引擎](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarOrientation.kt)以账户 UUID 保存本机培训档案，保存完成和跳过的步骤、当前步骤、首次提示偏好、课程版本、结业时间及设备目标。设备目标使用站点专属的恒星 UUID，进度按稳定的步骤 ID 读取，课程新增时延续已有档案。培训档案与科研、存档实体和网络权限独立，结业仅写入培训档案。

## 工程导航与授课资料

[工作台](../src/main/kotlin/com/dishanhai/gt_shanhai/common/machine/starlifter/StellarResearchWorkspace.kt)从现有网络快照读取研发进度、队列、结构报价和实时认证结果。推荐晋升时先检查协议及其缺失依赖，再查看物理结构、认证和 SRP。导航可以定位对应节点、从认证节点进入三维诊断或固定当前阶段目标。当前阶段已授权时，可进入候选科研或重新验证认证。实习须观察到新的服务端科研、认证或晋升结果。

课程的 `knowledgeReference` 指向摘星者知识中枢的现有锚点。设备现场使用知识中枢的返回入口恢复培训。课程、标题及描述分别由 [课程 JSON](../src/main/resources/assets/gt_shanhai/stellar_orientation/course.json) 和语言资源定义。界面沿用 UUK 工作台控件、输入命中、动效设置、三维资源与声音。

## 整合包扩展

课程资源位于 `assets/<namespace>/stellar_orientation/*.json`。KubeJS 可通过客户端资源事件提供同路径 JSON。每个文件声明正整数 `version` 和 `steps` 数组，步骤 ID 在课程内唯一。自定义文件可补充或替换步骤配置。定义字段包括章节、翻译键、前置步骤、UI 语义锚点、完成谓词、推荐科技、证书、知识中枢锚点、下一步、回退、显示和动效选项。可用完成谓词包括手动确认、真实控件操作、真实节点选择、已研究科技、实时工程认证及实习结果。无效课程链接和环状依赖会反馈到资源加载日志，默认课程仍可加载。

```javascript
ClientEvents.highPriorityAssets(event => {
    event.add('kubejs:stellar_orientation/ring_maintenance', {
        version: 2,
        steps: [{
            id: 'ring_maintenance',
            chapter: 11,
            title: 'kubejs.orientation.maintenance.title',
            description: 'kubejs.orientation.maintenance.body',
            prerequisites: ['construction'],
            knowledgeReference: 'structure',
            optional: true
        }]
    })
})
```

自定义标题和正文由资源包语言文件提供。JSON 文件扩展名由 KubeJS 的 JSON 资源接口添加。

## 实现范围

培训档案保存在本机客户端，跨客户端使用需要各自的档案。自定义科技或控件失效时，工作台提示目标不可用，玩家可返回培训或跳过步骤。模型使用现有拾取与结构预览，工程现场的方块异常继续由现有结构诊断负责。结业记录显示培训状态，动画沿用工作台启动及高亮效果。

## 验证

- Forge 47.4.16 正式包构建通过，摘星者与知识中枢相关 JVM 测试 184 项、Rust 测试 8 项通过。课程测试覆盖十章、快速路线、无效引用、前置与流程环、进度保留和设备目标隔离。
- [实机夹具](../src/test/kubejs/stellar_orientation_client.js)验证老存档首次打开、跳过和重开、选择快速培训、知识中枢打开并返回原步骤、实际三维模型拾取、识别已研究科技及 GUI 缩放 2／4。磁盘备份读回当前步骤 `graph`、已完成 `induction`、`structure` 和 `research`。
- 重启 Forge 客户端并保留培训档案。首次提示按保存的偏好保持关闭，工具栏打开后恢复图谱课程，退出课程后可通过分支栏打开工程导航。
