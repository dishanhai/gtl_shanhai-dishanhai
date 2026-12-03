# 寰宇联合世界观与术语

本页约束新增和修改的用户可见文本。历史来源、五大结局和集团创始的基准见[世界观基准](WORLDVIEW_CANON.md)，既有历史与学说见[文明与历史](CIVILIZATION.md)、[组织与协议](ORGANIZATIONS_AND_PROTOCOLS.md)及[基础理论](FUNDAMENTAL_THEORIES.md)。通用文明词汇见[三语术语表](LOCALIZATION_GLOSSARY.md)。知识索引一栏使用项目中已有的资源、界面和档案。

## 机构与系统边界

| 简体中文 / 繁體中文 | English | 内部标识 | 定义与适用场景 | 简称与歧义称谓 | 关联知识索引 |
| --- | --- | --- | --- | --- | --- |
| 寰宇联合集团 / 寰宇聯合集團 | Universe United Group | `UUG`、`UU-ORG-G`、品牌 `group` | 公共资源、集团制度、公共公告与协调。 | 上下文明确时可用「集团」；`Cosmos Union Group`、`Universal United` 仅供旧资产识别。 | [组织与协议](ORGANIZATIONS_AND_PROTOCOLS.md) |
| 寰宇联合集团·空想技术中心 / 寰宇聯合集團·空想技術中心 | Imagination Technology Center | `ITC`、`imagination_technology` | 技术理论、原初工业研究与归墟技术授权。 | 空想技术中心；避免 `Imaginary Technology Center`。 | [`gt_shanhai:guixu#mandate`](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/guixu.md) |
| 寰宇联合空想研究中心 / 寰宇聯合空想研究中心 | Universe United Fantasia Research Center | `UU-ORG-FR` | 文明档案另行登记的研究中心。 | 空想研究中心；勿与空想技术中心互换。 | [组织与协议](ORGANIZATIONS_AND_PROTOCOLS.md) |
| 寰宇联合重工 / 寰宇聯合重工 | Universe United Heavy Industries | `UUHI`、`UU-ORG-HI`、品牌 `heavy_industries` | 工程制造、设备手册、结构规范、培训及现场交付。 | 重工；旧 `CUHI` 品牌码可用于资产辨识。 | [工业与工程目录](INDUSTRIAL_SYSTEM.md) |
| 恒星工程部 / 恆星工程部 | Stellar Engineering Department | 品牌 `stellar_engineering`、`SED` | 已确认用于摘星工程署名。 | 「恒星工程事业部」「Stellar Engineering Division」为旧资源用名。 | [品牌登记](../../src/main/resources/assets/gt_shanhai/branding/cosmos_union/brand_registry.json) |
| 全域知识中枢 / 全域知識中樞 | Universal Knowledge Nexus | `UKN`、`gt_shanhai.ukn.*` | 知识索引、文档归档、检索及链接。 | 知识中枢、UKN；UGE 指富文本引擎，UKD 指资源机制。 | [UKN 档案主线](ukn-stellar-dossier-migration.md) |
| 科技树 / 科技樹 | Technology Tree | 终端 `evolution.tree`、`technologies` | 研究条件、前置依赖、执行进度和成果。 | 科技图谱指关系视图；科技树与科研工作台的其他功能有别。 | [科技树与成长](TECHNOLOGY_TREE.md) |

## 工程、指标与身份

| 简体中文 / 繁體中文 | English | 内部标识 | 定义与适用场景 | 简称与歧义称谓 | 关联知识索引 |
| --- | --- | --- | --- | --- | --- |
| 摘星者 / 摘星者 | Star Harvester | `gt_shanhai:star_lifter` | 恒星解构及资源采集设施。 | 摘星者；`Star Lifter` 仅用于历史识别，注册 ID 保留。 | [`gt_shanhai:star_lifter`](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/star_lifter.md) |
| 摘星工程 / 摘星工程 | Project Star Harvester | 工程目录 `project: star_lifter` | 以恒星采集设施及关联技术为对象的工程项目。 | 上下文清楚时可用「工程」；设备名称使用「摘星者」。 | [`gt_shanhai:guixu#stellar`](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/guixu.md) |
| 星环 / 星環 | Stellar Ring | `ring`、`ring_1` 等结构分区 ID | 设备结构中的环形分区。 | 界面可写「第 1 环」；勿与能源环路、整机或认证等级混用。 | [`gt_shanhai:star_lifter#structure`](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/star_lifter.md) |
| 恒星储量 / 恆星儲量 | Stellar Reserve | `SU`、`remaining` | 可采集的恒星资源储量，分层展示时应注明范围。 | 同屏已定义时可用「储量」；勿与恒星研究点、设施内部缓存混用。 | [工业与工程目录](INDUSTRIAL_SYSTEM.md) |
| 恒星研究点 / 恆星研究點 | Stellar Research Points | `SRP` | 恒星研究消耗与获得的点数单位。 | SRP；有项目上下文时可用「科研点」，多项目场景写全称。 | [科技树与成长](TECHNOLOGY_TREE.md) |
| 科技研究 / 科技研究 | Research | `technologies`、节点 ID | 根据条件推进节点并取得研究成果。 | 研究、科研；「研究阶段」避免与结构等级、运行阶段混用。 | [科技树与成长](TECHNOLOGY_TREE.md) |
| 结构认证 / 結構認證 | Structural Certification | `certification_<stage>`；部件 `cert_<role>_<stage>` | 核验工程节点与实体结构要求，提供显示当下时效的凭证。 | 在工程认证面板可用「认证」；与扫描、设备阶段晋升、运行授权分别表述。 | [工程认证](../stellar-engineering-certification.md) |
| 归墟工程 / 歸墟工程 | Project Guixu | `guixu`、`ITC-GX-*` | 空想技术中心授权的跨维度工业工程。 | 归墟；具体设备使用各自名称，例如「归墟视界枢核」。 | [`gt_shanhai:guixu`](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/guixu.md) |
| 以太相引擎 / 以太相引擎 | Aetherophasic Engine | `gt_shanhai:aetherophasic_engine_preview` | 成型后可执行以太相跃迁配方；交付产物后，设备显示最近一次成功结算的世界刻。 | 结构查看界面使用「结构预览」；`_preview` 是兼容用注册名。单次结算只说明该设备在当前会话中的处理结果。 | [`gt_shanhai:aetherophasic_engine#overview`](../../src/main/resources/assets/gt_shanhai/guide/documents/zh_cn/aetherophasic_engine.md) |
| 员工 / 員工；新入职员工 / 新入職員工 | Employee; New Employee | 无权限标识 | 正式组织关系、入职、工程实践及常规致谢。 | 操作步骤省略主语；「玩家」只用于现实操作语境。 | [叙事与写作规范](NARRATIVE_STYLE_GUIDE.md) |
| 联合者 / 聯合者 | Fellow member | 无权限标识 | 文明归属、重要叙事与重大贡献称谓。 | 重要场合使用；避免借称谓授予等级或权限。 | [叙事与写作规范](NARRATIVE_STYLE_GUIDE.md) |

英文 `Project Star Harvester` 沿用工程档案译名，`Fellow member` 为本规范采用的身份译名。注册名、存储键、资料原有代码、工程编号及跨路径引用依实现使用，名称变更不能用作重命名依据。

## 历史术语与文明实体

本节新增的逐光史和对冲纪元英文译名为项目暂定译名。集团、既有工程、理论及公开称谓继续使用已登记的译名。

| 简体中文 | 繁體中文 | English | 档案含义 |
| --- | --- | --- | --- |
| 蓝星文明 | 藍星文明 | Blue Star Civilization | 五个世界线共享历史起点，后续身份与成果分别记录。 |
| 蓝星统合体 | 藍星統合體 | Blue Star Collective | 大反冲世界线产生的前空想时代文明。其组织与制度细节待确认。 |
| 理世会 | 理世會 | Council of Order | 古早高等文明建立的旧秩序统合体。「理事会」属于口述异称。 |
| 环宇宙联合阵线；环宇联合 | 環宇宙聯合陣線；環宇聯合 | Circumuniversal United Front | 理世会控制下的旧秩序组织。中文简称使用「环」。 |
| 泛文明命运共同体 | 泛文明命運共同體 | Pan-Civilizational Community of Shared Destiny | 跨文明共同体，建立并委托集团开展常设工程。集团中文简称使用「寰宇联合」。 |
| 看门人 | 看門人 | Gatekeepers | 理世会培养的奇迹时代文明。 |
| 正宇宙 | 正宇宙 | Positive Universe | 经历周期性诞生、演化、崩灭与恢复。 |
| 反宇宙 | 反宇宙 | Negative Universe | 不参与正宇宙同样的轮回，绝对稳定性未知。 |
| 宇宙中心 | 宇宙中心 | cosmic center | 桥的出入口所在区域，具备特定宇宙工程位置。 |
| 桥 | 橋 | the Bridge | 正反宇宙之间的有限通行路径，物理结构未知。 |
| 门 | 門 | the Gate | 看门人在宇宙中心建设的通行限制设施。 |
| 超重元素 | 超重元素 | superheavy elements | 逐光相关技术档案使用的物质名称。 |
| 重物质 | 重物質 | heavy matter | 逐光相关资源表述。与超重元素的技术关系待确认。 |
| 宇宙对冲 | 宇宙對沖 | cosmic counteraction | 对正反宇宙的演化及基础规律的干预，条件依分支确定。 |
| 对冲纪元 | 對沖紀元 | Counteraction Era | 星火萌生相关结局开启的历史纪元，涵盖集团的原创创始历史。 |
| 后奇迹时代 | 後奇蹟時代 | Post-Miracle Era | 逐光启航时期的蓝星文明所处技术时代。 |
| 前空想时代 | 前空想時代 | Pre-Fantasia Era | 创世纪、大反冲各自进入的技术时代。 |
| 空想时代 | 空想時代 | Fantasia Era | 既有 GTSH 译名。星火后期蓝星文明与集团所属的技术水平。 |
| 超宇宙统一理论 | 超宇宙統一理論 | Transuniversal Unified Theory | 沿用既有译名与 `TUT`。验证记录须归于实际世界线。 |
| 空想模式 | 空想模式 | Fantasia Mode | 大反冲路线启动的具体模式。 |
| 模式五 | 模式五 | Mode Five | 大反冲路线的准备状态与操作模式称谓。 |
| 时间回溯协议 | 時間回溯協議 | Time Reversal Protocol | 大撕裂路线的最后自救机制；历史资料记录其启动与返回起点。 |
| 大撕裂 | 大撕裂 | Great Rip | 依据上下文区分宇宙现象与结局 `great_rip`。 |
| 万态平衡·大冻结·创世纪 | 萬態平衡·大凍結·創世紀 | Balance of All States · Great Freeze · Genesis | 全共生对冲成功的结局 `genesis`。现有 `Genesis` 还用于 GTSH 的独立资产与协议。 |
| 逆向坍缩·大反冲 | 逆向坍縮·大反沖 | Reverse Collapse · Great Recoil | 收割对冲成功的结局 `great_recoil`。星火中的阵营说法单独归档。 |
| 桥与门 | 橋與門 | Bridge and Gate | 全共生逃离，通往星火的世界线 `bridge_and_gate`。 |
| 门与桥 | 門與橋 | Gate and Bridge | 收割逃离，加入旧秩序的世界线 `gate_and_bridge`。 |
| 订正者 | 訂正者 | Correctors | 环宇宙联合阵线部署的计划执行者。 |
| 执火人 | 執火人 | Firekeepers | 星火历史中的角色称谓。 |
| 拂晓 | 拂曉 | Dawn | 发表坍缩之日前期陈述的 AI 辅助官。 |
| 星之子 | 星之子 | Star Children | 与跨文明深层意识链接相关。 |
| 星火意志 | 星火意志 | Starfire Will | 涉及意识与文明共同意志的概念。 |
| 星之火 | 星之火 | Fire of the Stars | 档案用于描述文明意志汇聚与延续。 |
| 心之火 | 心之火 | Fire of the Heart | 保留原作使用语境，具体关系待确认。 |
| 希望壁垒 | 希望壁壘 | Hope Barrier | 又称壁垒星环「希望」，星火世界线的二十四面螺旋天体工程。 |
| 星瀚协议 | 星瀚協議 | Starhaven Protocol | 创世纪路线已确认的追随文明。 |
| 共联世界 | 共聯世界 | Allied Worlds | 创世纪路线已确认的追随文明。 |
| 守望者 | 守望者 | Watchers | 创世纪路线已确认的追随文明。 |
| 无限演化宣言 | 無限演化宣言 | Declaration of Unlimited Evolution | 对冲纪元后的原创长期纲领。 |

新英译获确认后更新三语正文、标题与索引。档案、锚点和世界线标识随数据协议保持稳定。

## 需确认的设定

- 已确认恒星工程部可署名摘星工程。它与寰宇联合重工之间的具体组织层级和日常汇报关系待设定确认。文案署名沿用已明确的层级。
- 以太相引擎的正式研发归属、历史节点、理论、施工里程碑与工程投产状态待确认。配方结算可按设备实测表述，文明里程碑须有独立的权威记录。
- 新历史、技术时代划分、人员职级、理论机制和文明事件须先定位已有依据。待确认事项写入变更专案，并记录当前证据能够支持的最小表述。
