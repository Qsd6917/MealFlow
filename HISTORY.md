# 食序变更历史

## 2026-12-23 · R8 与小组件隐患修复、趋势 90 天/7 日均重、模板管理、孤立照片清理、自动备份与相机三模式

- **R8 混淆与桌面小组件隐患修复**：补齐 `FoodRefEntry`、`BarcodeFoodEntry`、`PersonalPortion`、`DishTemplateEntry`、`NutritionLabelAiResult` 的 `@SerializedName` 与 `proguard-rules.pro` `-keep` 规则（Release R8 `mapping.txt` 复核通过）；`NutriTrackerWidget` 接入 `waterGoalAuto` 与 `WaterGoalCalc.effectiveGoalMl`。
- **趋势页 90 天周期与 7 日移动平均体重**：新增 `近90天` 周期、`CalorieBarChart` 密集柱宽自适应、`WeightLineChart` 叠加自然日 7 天滑动窗口均线与热量缺口对照，并融入 AI 饮食复盘摘要。
- **常用模板轻量管理与孤立照片清理**：新增 `DishTemplates`（置顶/隐藏/重命名，纳入 ZIP 备份与回滚）与 `DishTemplateManageDialog`；新增 `OrphanPhotoCleaner` 与设置页两步扫描确认清理入口（保护活跃/归档引用与待确认任务）。
- **定时自动本地备份**：新增 `AutoBackupWorker`（支持每天/3天/7天/14天、保留 3/5/10 份、SAF 外部目录或应用专属目录兜底、立即备份与严格正则滚动清理）。
- **相机扫条码与拍营养成分表**：引入离线 `zxing-core`，升级 `CameraCaptureScreen` 支持 `拍餐食 / 扫条码 / 营养表` 三模式与相册识别条码，新增 `AiFoodAnalyzer.analyzeNutritionLabel` 识别包装营养成分表并回填绑定条码。
- 新增 8 项单元测试；77 项单元测试、隔离 Debug 构建、Release R8 构建与小米真机覆盖安装均通过。

## 2026-12-23 · 记餐页与组合菜品换算、复用与展示修复（#3）

- 统一 `DishSnapshot` 的 `isVirtualWholePortion` / `formatIntakeAmount` 辅助，同步修复记餐页 `MealIntakeCard`、日记页 `DiaryIntakeCard`、趋势餐食相册详情与「近期常吃」的百分比 / `ml` 展示与 `ingredientScale` 等比折算。
- 新增 `IngredientDraft.toggleWhole()` 互转每百单位/整份；新增 `AddMealViewModel.draftsFromDish()` 在复用历史菜品时恢复成品重量、按真实克重保留微量营养素并转为每百单位联动换算、还原未计项名称与提示；AI 估算项同步保留微量营养素并按 `per100` 联动；`saveDraft` 事务内补写 `TrackedDay` 目标快照。
- 修复 `IngredientSheet` 删除展开卡片时下一项误展开的索引错位，补齐「实际食用 g · 可选」输入框布局与越界校验提示。
- 新增 3 项单元测试和 1 项内存 Room 回归测试；隔离构建、69 项单测、小米真机覆盖安装及 8 项隔离仪器测试全部通过。

## 2026-12-20 · 食材份量、食谱引用和合并恢复

- 修改清单菜品食材时保留已吃比例或成品克数。普通食谱按实际摄入量展示明细，避免多份重复折算。保留食材微量营养素，修改重量时同步换算。
- 删除食物前同时检查食谱和摄入引用，其他食物仍在使用的图片保留。编辑时默认只改本次，主动勾选同步会更新食物库和所有引用记录。
- 合并恢复按餐食、运动、饮水记录各自的内容和次数补缺。相同时间和数值的克、毫升记录分开匹配。
- AI 确认保存期间阻止重复提交，食物、摄入及当日目标在同一事务内写入，保存失败保留待确认内容。

## 2026-12-20 · AI 识别纠错、餐食编辑防误改与参考库显示修复

- **#1 AI 识别结果确认弹窗人工纠错**：支持新增、删减（含删除最后一项）、点击名称改名实时匹配食物库并引用营养值（含微量营养素）；未命中提示并支持 `kcal / kJ` 手动建立、可选写入个人食物库。
- **#2 餐食编辑防误改食物库与自动换算**：默认不覆写食物库模板（仅改份量/餐次/日期只更新 `Intake`，改定义未勾选同步时另存归档快照）；子项按 `per100` 无漂移自动重算热量与三大营养素；新增 `kcal / kJ` 与「每 100g / 按当前份量」双向切换。
- **#4 食物库参考库显示修复**：搜索框占位符单行防换行，繁体分类名（如 `魚貝類`）映射简体中文，列表底部增加安全留白。
- **#5 清单「复用」动态排序**：结合近 30 天记录按频率、当前餐次与时间加权排序。
- **#6 科学饮水目标**：新增 `WaterGoalCalc`（体重 30–35 ml/kg + 性别/年龄微调，50 ml 取整），默认自动推荐、支持手动覆盖与恢复推荐，全局同步并纳入备份恢复。
- **#7 体育活动库扩充**：对齐小米运动健康扩充至 150+ 条 / 8 大分类（含 19 组中文别名），新增分类筛选栏与「最近」快捷栏。
- **#8 分层返回键修复**：统一系统返回与左上角箭头层级，首页 `rememberSaveable` 保留「饮水与运动」展开状态。
- **#9 餐食相册详情卡片**：支持 `HorizontalPager` 左右滑动切换、大图放大、三大营养素占比条、食材明细折算及「查看当天 / 编辑记录」跳转。
- **#10 全量单行占位符与底部留白修复**：全仓库审查并统一单行输入框占位符 `maxLines = 1 + TextOverflow.Ellipsis`，精简过长搜索提示语，补齐记餐搜索列表底部安全留白。
- 本仓库 `gh` 默认目标已修正为 `Qsd6917/MealFlow`。59 项单元测试通过，已覆盖安装至小米真机。

## 2026-12-19 · 食序 06-B2 标志定稿

采用用户选定的椭圆碗口、圆点与非对称圆弧。矢量源文件及 2048 px 图标位于 images/mealflow.svg 和 images/mealflow.png。同步更新 Android 自适应图标、各密度资源和首页。

## 2026-12-19 · 记餐与备份恢复回归修复

- 记餐复用已保存的食物 ID，条码读写移至 IO 线程。营养表按份量折算每 100 g，区分英文总脂肪和饱和脂肪。
- 备份恢复按食物内容匹配，分块解压到暂存目录，数据库事务失败时补偿恢复附加文件、缓存与设置。新增 5 项本地测试和 3 项设备回归测试，修正原有测试包名断言。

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
