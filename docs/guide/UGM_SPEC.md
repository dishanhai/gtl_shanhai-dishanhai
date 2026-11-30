# UGM 语法 · 摘星者迁移版

文档以 UTF-8 存放在 `assets/<namespace>/guide/documents/<locale>/<path>.md`。例如 `assets/gt_shanhai/guide/documents/zh_cn/star_lifter.md` 的 ID 是 `gt_shanhai:star_lifter`。Minecraft 资源包优先级决定同路径来源。缺少当前语言时使用英文内容。客户端通过资源重载更新文档。

## 富文本 Span 和区块

`[内容]{属性}` 将 CommonMark 行内节点包在 UGM Span 中。方括号内允许强调、转义、普通链接、绑定和嵌套 Span。`]{` 必须相邻。

```text
span       = "[" inline-content "]" attributes
attributes = "{" { whitespace name "=" (quoted | bare) } whitespace "}"
name       = lower-letter { lower-letter | digit | "_" | "-" }
quoted     = double-quoted | single-quoted
```

属性之间用空白分隔，可换行。引号内可以反斜杠转义引号本身和反斜杠。未加引号的布尔值和十进制值以相应类型读取。同一个属性只允许出现一次。属性错误会记录文档行号并保留正文。反引号内的内容遵循 CommonMark 原有行为。

```markdown
[寰宇联合 **重工**]{class="department" color="$theme.accent"}

:::uge:richtext {
  color="$theme.text.secondary"
  align="center"
}

区块正文使用该区块的样式。[重点]{bold=true}

:::
```

样式字段为 `class`、`color`、`font`、`weight`、`bold`、`italic`、`underline`、`strike`、`obfuscated`、`decoration` 和 `align`。`class` 为空白分隔的类名，后面的类覆盖前面的类。`font` 接收命名空间 ID。`weight` 接收 100–900，原生后端以 600 为粗体阈值。`decoration` 接收 `underline`、`strikethrough` 或 `none`。`align` 在区块上接收 `left`、`center` 或 `right`。支持 `#RRGGBB`、`$theme.<名称>` 和布尔条件颜色 `"{{ stellar.running ? theme.success : theme.warning }}"`。

主题 YAML 来自 `assets/<namespace>/guide/text_themes/<path>.yaml`。全局主题先应用，文档的 `theme` 或 `department` 选择部门主题，文档前置元数据里的 `colors` 和 `styles` 再覆盖相同键。`<path>/high_contrast.yaml` 在 UUK 高对比模式下覆盖对应资源主题。外层样式继承到子节点，子节点先应用命名类，再应用行内属性。

`action`、`target` 和 `tooltip` 可标注交互范围。档案注册 `document.open`、`model.open`、`demo.open` 和 `link.open`。文档和章节按知识库授权检查，模型指向当前设备，外链沿用 Minecraft 链接设置及确认对话框。

`@item`、`@block`、`@fluid`、`@entity` 参与同一行布局。`@rich` 接受兼容的 UUK 标记并在编译时生成 UUK 节点。在摘星者档案，`compact` 可以将数值缩写为 `9.223E18`，右键对应数值复制原始十进制值。正文支持拖选、Shift 扩选、Ctrl+A 和 Ctrl+C。正文中的链接仅在布局后的文字或行内对象范围内响应。

## Markdown 和元数据

CommonMark 解析器负责标题、段落、列表、引用、代码、链接等语法。启用了 GFM 表格、任务列表、删除线和脚注扩展。原始 HTML 以普通文本解释。IR 保留图片节点及其替代文本，目前摘星者的工程图片和模型由现有原生档案组件绘制。[CommonMark Java](https://github.com/commonmark/commonmark-java)

文件开头可写由两行 `---` 包围的 YAML。 `id` 若提供，须和资源路径生成的 ID 一致。`title` 为非空字符串，缺省时使用首个标题。`tags` 和 `aliases` 为字符串序列。`department`、`archive`、`knowledge_level` 和 `classification` 由应用解释。摘星者公开档案使用目录编号 `UUHI-STC-001`、部门 `gt_shanhai:heavy_industries` 和 `K3` 知识等级。

标题末尾的 `{#anchor}` 声明跨语言稳定的章节 ID。内部链接可使用 `#anchor` 或 `gt_shanhai:star_lifter#anchor`。未指定 ID 时从标题生成。HTTP 和 HTTPS 链接遵循客户端的网页链接设置，并在打开前显示确认。

## 扩展

```ebnf
component-inline = "@" , name , "[" , payload , "]" ;
binding          = "{{" , path , [ "|" , format ] , "}}" ;
container        = fence , namespace , ":" , name , [ parameters ] , LF ,
                   markdown , fence , LF ;
parameters      = "{" , { key , "=" , value , whitespace } , "}" ;
value           = quoted-string | decimal | "true" | "false" | word ;
fence           = ":::" , { ":" } ;
```

内联组件省略命名空间时使用 `uge`。`\]` 和 `\\` 可写入参数本体。常规 Markdown 反斜杠可阻止识别内联组件。代码跨度和围栏代码块保留原样。容器在同一行接受类型化参数，引号内可转义同种引号与反斜杠。容器内部嵌入 Markdown，嵌套时内层使用更多冒号，闭合行必须匹配本层数量。编译器报告无效参数、未知组件、重复锚点和未闭合容器，并保留源行号。

| 语法 | 摘星者应用 |
| --- | --- |
| `@lang[translation.key]` | 从现有语言表读取档案正文 |
| `@item[namespace:path]`、`@block[namespace:path]` | 读取注册对象的本地化名称 |
| `@doc[namespace:path#anchor]` | 跳转到文档及章节 |
| `{{ stellar.reserve \| number }}` | 格式化机器会话中的精确遥测 |
| `@rich[...]` | 在 Markdown 行中嵌入 UUK 被动标记，标记中的右方括号写为 `\]` |
| `:::uge:callout {title="…" type="info"}` | 带标题的正文区块 |
| `:::ukn:archive-header` | 档案封签与部门标识 |
| `:::gt_shanhai:engineering {view="structure"}` | 打开现有三维工程视图 |

工程视图还接受 `organization`、`materials`、`recipe`、`records`、`research`、`civilization`。其中材料和配方直接进入正文，运行记录和科研入口要求机器会话。数据绑定当前支持 `stellar.state`、`stellar.batches`、`stellar.reserve`、`stellar.parallel` 和 `stellar.research`。文本没有脚本、反射或命令执行入口。

```markdown
**恒星剩余储量** · @rich[[token=cosmos:state.active\][value=cosmos:stellar.reserve;number;—\][/token\]]
```

上述内联标记在资源重载时编译。遥测更新使用原文档中的数据引用，原文继续保留 Markdown 格式和语义样式。链接与脚注复用排版几何，可通过键盘或鼠标触发。

## 上下文索引

在文档的 YAML 头部加入 `indexes`。同一个对象可以关联多个档案或章节。以下示例指向摘星者实际注册的磁耦合外壳。

```yaml
indexes:
  - type: block
    target: gt_shanhai:star_lifter_magnet
    category: engineering
    priority: 100
    anchor: magnetic-coupling
```

`type` 支持 `item`、`block`、`block_entity`、`machine`、`recipe`、`entity`、`fluid`、`tag`、`structure`、`technology`、`research`、`semantic`、`component` 和 `scene`。扩展类型可使用带命名空间的 ID。匹配来自客户端解析器和第三方解析器提供的键。省略 `anchor` 时打开文档，省略 `priority` 时使用 0。锚点可指向标题或带 `id` 的块组件。选择器合并重复的文档与锚点组合，保留较高优先级。客户端入口仅公开未标记密级或标记为 `public` 的文档。

第三方模组可调用 `GuideContextApi.registerContextResolver` 提供悬停、界面绑定或世界上下文，也可调用 `registerKnowledgeIndex` 登记额外索引。显式返回无索引的已识别目标仍会占据当前优先级。解析器在客户端线程上运行。

## 导图与流程图

思维导图将 Markdown 列表转成节点关系。`layout="radial"` 使用径向布局，`layout="tree"` 使用分层布局。节点末尾的 `{#anchor}` 关联同一文档中的对应章节。

```markdown
:::uge:mindmap {id="stellar_map" title="摘星者结构"}
- 摘星者 {#overview}
  - 磁耦合组件 {#magnetic-coupling}
:::
```

`uge:flowchart` 接受围栏内的 Mermaid `flowchart LR`，支持矩形节点、判定节点、有向边和边标签。也可直接声明原生图数据。

```yaml
:::uge:flowchart {id="stellar_power" direction="LR"}
graph:
  nodes:
    - id: power
      type: decision
      label: 供电充足？
    - id: work
      label: 推进配方
      anchor: process
  edges:
    - from: power
      to: work
      label: 是
:::
```

图组件提供正文入口与 `/ukn namespace:path#component_id` 深链接。布局通过一次 JNI 批量调用在后台生成。图工作区支持平移、缩放、节点定位、折叠及全屏。流程图是工艺说明。

## 交互教学

```markdown
:::uge:interactive-demo {id="stellar_capture_demo" scenario="gt_shanhai:stellar_capture"}
:::
```

摘星者常规采集场景要求注册的恒星采集配方。玩家可驱动教学状态机并回退模拟步骤。正文与深链接共用场景。
