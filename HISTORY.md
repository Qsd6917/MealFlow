# 食序变更历史

## 2026-12-19 · 1.6.0 P2 · 容器校准、营养成分表、条码闭环与参考库扩充

- **个人容器校准**：新增 `PersonalPortions`（`personal_portions.json`）及「食物库」顶栏校准弹窗，优先覆盖默认份量估算，纳入 `DataExportManager` ZIP 备份与合并恢复。
- **包装营养成分表解析与条码闭环**：新增 `NutritionLabelParser` 与 `PersonalBarcodes`（`personal_barcodes.json`），`OpenFoodFactsClient.lookupBarcode` 对接 `v2/product` 接口；「常用」页输入 8–14 位条码未命中时直接引导粘贴营养表并绑定保存。
- **离线参考库扩充（仅本地 `.gitignore`）**：合并台湾 FDA 官方开放食品营养成分资料集（`InfoId=20`，去重净增 2,184 条），本机 `food_ref.json` 达 **6,378 条**（713.8 KB）。

## 2026-12-19 · 1.6.0 P0/P1 · 食物库与智能记餐升级

- **统一查询优先级与中文别名字典**：新增 `IngredientParser.resolveFood`（`输入标注 > 个人食物库（收藏优先） > 参考食物库 > pantry 离线兜底`），统一清单导入与「常用」搜索规则；`FoodReferenceDb` 内置 23 组常用别名及高频拼音/首字母映射。
- **鲜/干高差提示与一键切换**：新增 `FoodReferenceDb.findAmbiguityCandidates` 检测高差条目（如香菇、木耳、虾仁），在 `IngredientSheet` 展开卡片时提供 `FlowRow` 快捷切换 chip。
- **常用非标准份量换算**：`IngredientParser` 扩展 `根/盒/碗/片/茶匙/汤匙` 等单位与 `commonPortions` 参考克重表（别名感知）。
- **数据安全**：`DataExportManager` 纳入 `custom_food_ref.json` 的 ZIP 备份与合并恢复。
- **参考库分类浏览**：`FoodLibraryScreen` 新增 `参考库` 标签页与横向分类 `FilterChip`（`FoodReferenceDb.categories` / `browseByCategory`），`FoodLibraryViewModel.logMeal` 自动复用或入库 `id == 0L` 的参考条目。

## 2026-12-19 · 1.5.0（8）

- **清单导入与 AI 解析重做**：新增 `IngredientParser.parseStructured` 支持多行结构化菜谱（`菜名：`、项目符号/编号列表、`kcal/100g` 与 `kcal/g`、汇总/来源行过滤）；`AiFoodAnalyzer` 增加 `FoodItem.dish` 结构化分组与 `analyzeIngredientList` 超长清单分段合并；重写 `AddMealViewModel.preview` 保护用户包装标注与体积单位。
- **首页日期切换**：`HomeViewModel` 支持 `shiftDate`/`goToToday` 与按日查看（查看历史日期不覆盖今日目标快照），`HomeScreen` 顶栏改为 `‹ M月D日 ›` 切换器并支持「回今天」。
- **食物库与在线搜索**：新增只读 `FoodReferenceDb`（支持自定义 JSON/CSV 参考库导入与清空；本地打包的 `food_ref.json` 保持在 `.gitignore` 中）；新增 `OpenFoodFactsClient` 接入新版 `search.openfoodfacts.org/search` 接口（避开旧 `cgi/search.pl` 的 `HTTP 503`），支持「常用」页在线搜索包装食品。
- **趋势与备份增强（借鉴 `Sanotsu/free-fitness`）**：趋势页新增 SHA-256 指纹缓存的「AI 饮食复盘」卡片（`max_tokens=1500`、截断不缓存、`review_v2_` 缓存键与「重新生成」按钮）及「餐食相册」横向缩略图流；`DataExportManager` / 设置页新增 `ImportScope` 分模块导入与合并模式。
- **真机修复**：修复 `MealRepository.upsert` 更新返回 `-1L` 导致外键失败、`PortionLogDialog`/`RecipeLogDialog` 快捷按钮竖排、参考库 `id=0L` 导致 `LazyColumn` 重复 key 闪退、`PortionLogDialog` 组合菜误显示 `(100g)` 及 `IngredientDraft.toggleKj()` 单位换算；清空清单输入框默认占位文字。
- **治理配置**：完成 `docs/agents/` 与 `STATUS.md` Delete-zone 配置，并在 `Qsd6917/MealFlow` 补齐分诊标签。详见 [STATUS.md](STATUS.md)。

## 2026-12-18 · 1.5.0（8）

- 以 NutriTracker 的 60fae82 为基础完成个人版改造。早期名称为一餐记（YiCanJi），后更名为食序（MealFlow），沿用安装包 ID 以支持覆盖升级。
- 早期真机反馈集中在底部遮挡、清单入口重复点击和食材平铺。后续将清单放入记餐页，增加餐次折叠、组合菜品、份量及确认预览。
- 针对长清单返回 finish_reason=length，调整请求、有限重试和本地回退。移除识别后直接入库的分支。
- [公开源码提交 ea1663b](https://github.com/Qsd6917/MealFlow/commit/ea1663beb69022ff65331321a4c5dd68c8748d3a)。验收范围与待办见 [STATUS.md](STATUS.md)。
