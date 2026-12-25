# 开源来源与二次开发标注（NOTICE）

## 1. 本项目性质

本项目是**浙大城市学院专属课表 App「城院课表」**，属于在下列开源项目基础上的**二次开发 / 衍生作品（Derivative Work）**，并非完全原创。

## 2. 上游开源项目署名

| 层级 | 项目 | 作者 / 版权 | 仓库 | 许可证 |
|---|---|---|---|---|
| 直接上游（抖音博主开源项目） | Brave 课表 · 全国高校通用定制版 `brave-timetable-universal` | crh2007530（项目内声明 Copyright (C) 2025 XingHeYuZhuan） | <https://github.com/crh2007530/brave-timetable-universal> | Apache License 2.0 |
| 上游基础框架 | 拾光课程表 `ShiguangSchedule` | XingHeYuZhuan | <https://github.com/ShiGuangSchedule/shiguangschedule> | Apache License 2.0 |
| 教务适配数据 | `shiguang_warehouse` | ShiGuangSchedule | <https://github.com/ShiGuangSchedule/shiguang_warehouse> | MIT |

完整 Apache License 2.0 文本见根目录 `LICENSE`；其余第三方组件与许可见 `CREDITS.md`、`THIRD_PARTY_NOTICES.md`。

本项目遵循 Apache-2.0 第 4 条：保留原许可证与版权/署名声明，标注修改文件，并附带本 NOTICE 文件。

## 3. 二次开发内容（本人贡献）

### 3.1 本校配置与品牌定制
- `school.json`：配置浙大城市学院（`hzcu`）、应用名「城院课表」、教务入口 `https://ijw.hzcu.edu.cn/`、信息门户 `http://my.hzcu.edu.cn/`、图书馆 `https://lib.hzcu.edu.cn/`；移除不必要快捷入口；
- `hzcu-bundle.json`：输出可供同学免编译导入的本校配置包；
- 使用本地工具链（JDK 21 + Android SDK + Gradle）编译出 arm64 / armv7 / x86_64 三个架构的 APK。

### 3.2 本校教务适配与功能增强（相对上游的代码修改）
1. **课表抓取增强**（`UniversalCourseImport.kt`）：支持隐藏表格、div 网格、iframe 递归、整页文本兜底；修复多段周次（如 `1-3周,5-9周,11-17周`）只解析第一段的问题；增加课程名粘连串清洗（拆分课程名、教师、地点）；
2. **选校页精简**（`SchoolRepository.kt`、`SchoolSelectionListScreen.kt`）：隐藏 500+ 内置高校，只保留「浙大城市学院」，点击进入本校教务抓取页；
3. **考试抓取与展示**（`ExamPageScript.kt`、`MyExamsScreen.kt`、`SchoolExamRepository.kt`、`ExamTableParser.kt`、`ExamTablePicker.kt`）：适配本校正方 `/kwgl/` 考试页的无分隔符拼接行，新增按科目块/拼接行解析出考试时间、考场、座号；考试卡片主区展示关键信息、次要信息折叠；新增「清空当前考试信息」与「导入考试表格（Excel/CSV）」功能；
4. **内置本校作息**（`CourseTableRepository.kt`）：按校历修正第 6–12 节上课时间（第 6 节 13:30–14:15 等）；
5. **今日课表天气**（`WeatherApi.kt`、`WeatherHeroCard.kt`）：将天气坐标由默认西安改为杭州市拱墅区 `30.3195, 120.1425`，并显示城市标签；
6. **课程卡片排版**（`CourseBlock.kt`）：字号调小、放开课程名折行行数、英文单词整体换行，窄列中完整显示课程信息；
7. **今日页与天气特效交互修复**（`TodayScheduleScreen.kt`、`WeatherEffect.kt`）：修复下雨特效覆盖层拦截触摸导致点击失效的问题；
8. **测试补充**（`UniversalCourseImportTest.kt`、`SchoolExamRepositoryTest.kt`、`ExamTableParserTest.kt`、`WeatherApiTest.kt`）：为周次多段解析、课程名清洗、考试解析、Excel 导入与天气坐标补充单元测试。

上述修改文件均已在文件头部加上修改说明注释，便于对照上游来源。

## 4. 免责声明

本作品仅用于课程学习与校园自用，未用于商业用途。课表与考试数据均在本地解析，不上传第三方服务器。上游开源项目的原有版权与署名归原作者所有。
