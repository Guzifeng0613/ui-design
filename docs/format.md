# FramePad 交换格式 v1

ZIP 根目录包含两个 UTF-8 文件。

| 文件 | 用途 |
| --- | --- |
| `index.html` | 可独立离线运行的预览，含样式、交互脚本和嵌入的完整设计数据 |
| `design.json` | 可重新导入的工程数据，包括设计提示词、交互图和自适应约束 |

导入时只读取 JSON，HTML 可缺省。未知条目或重复条目将被拒绝。导入的副本使用新的项目 ID，所有页面、组件和位置提示的 ID 及关联保持原样。提示词与悬停文案均在交付包中可见，请勿填写密钥等敏感内容。

## 读取坐标

以设计画布左上为原点，向右、向下为正，单位为逻辑 px。编辑缩放倍数、平板密度、窗口偏移和浏览器适配缩放都不计入。弹窗和滑窗以自己的画布为局部坐标系。

- 顶层 `format = framepad`，`version = 1`，`unit = px`，`origin = top-left`。另有 `id`、`name`、`startPageId` 和 `pages[]`。
- 每页有 `id`、`name`、`type`、`width`、`height`、`prompt`、`edges` 和 `boxes[]`。页面类型为 SCREEN、DIALOG、PANEL。首页必须是 SCREEN。
- 每个框有 `id`、`pageId`、`kind`、`label`、`prompt`、`hint`、`locked`、`x`、`y`、`width`、`height`、`layout` 和 `interaction`。排列顺序即绘制顺序，数组末端在上层。所有 ID 跨整个项目唯一。
- `NOTE` 是位置标注，仅在编辑和标注模式显示。`HOTSPOT` 是可交互的透明区域。`prompt` 表达设计意图，`hint` 表达预览时的提示。
- `edges` 从 LEFT、RIGHT、TOP、BOTTOM 映射到滑窗 ID。未绑定的边省略。
- `interaction` 含 `action`、`targetPageId`、`edge`、`description`。GO 指向 SCREEN，OPEN 指向 DIALOG，SLIDE 指向 PANEL。NONE、BACK、CLOSE 的目标是空字符串。`edge` 仅在 SLIDE 中生效。弹窗居中，侧滑窗铺满高度，上下滑窗铺满宽度。浮层内的框按浮层实际尺寸解析。
- HTML 中 `script#design` 的 `textContent` 可直接交给 `JSON.parse`。当前渲染的每个 `.box` 有 `data-id`、`data-page-id`、`data-x`、`data-y`、`data-width`、`data-height`、`data-prompt` 和 `data-action`。这些是当前逻辑尺寸下的值。遍历全部页面请读内嵌 JSON。

## 动态框

`layout` 记录建立约束时的 `canvasWidth`、`canvasHeight`、`x`、`y`、`width`、`height` 以及 `horizontal`、`vertical` 两个独立规则。横向和纵向分别计算，下表中原画布长 B、新画布长 N、原位置 P、原长度 L。

| 规则 | 新位置 | 新长度 |
| --- | --- | --- |
| SCALE 按比例 | P × N / B | L × N / B |
| START 贴左或贴上 | P | L |
| END 贴右或贴下 | P + N − B | L |
| CENTER 居中偏移 | P + (N − B) / 2 | L |
| STRETCH 保持两侧边距 | P | L + N − B |

长度限制在 1 至 N，位置限制在 0 至 N 减去新长度。每次都从参考值重新计算，反复改画布不会积累截断误差。单独修改某个轴的规则只更新该轴的参考值。直接调整框的位置或大小会重新建立参考矩形。约束逐框生效，不会自动把多列重排为单列。

如果从外部修改 JSON，请同步更新参考布局与当前几何，回读会校验二者。工程限制为 100 个页面和浮层、共 3,000 个框、8 MiB JSON。每段提示词最多 4,000 个 UTF-16 单元。
