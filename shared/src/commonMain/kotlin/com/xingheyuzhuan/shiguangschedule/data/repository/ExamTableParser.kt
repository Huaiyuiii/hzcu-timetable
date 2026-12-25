// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.data.repository

/**
 * 从教务导出的考试安排表格（Excel/CSV 转成的「行 × 单元格」文本矩阵）解析考试信息。
 *
 * 适用「导出」功能导出的宽表，例如浙大城市学院正方教务的 17 列：
 * 学年 | 学期 | 课程名称 | 考试时间 | 考试地点 | 考试校区 | 课程代码 | 重修标记 | 考试名称 | 备注 |
 * 教学班名称 | 开课学院 | 教学班组成 | 校区 | 考试方式 | 场地简称 | 考试座号
 *
 * 不依赖列顺序，只按表头语义取「课程名称 / 考试时间 / 考试地点 / 考试座号」作为主页展示字段，
 * 其余列全部进入 details 供展开查看。
 */
internal fun parseSchoolExamsFromRows(rows: List<List<String>>): List<SchoolExam> {
    if (rows.isEmpty()) return emptyList()
    // 表头行：前 15 行里找含「课程名称/课程名/考试科目」的行
    val headerIndex = rows.take(15).indexOfFirst { row -> row.any { isCourseHeader(it) } }
    if (headerIndex < 0) return emptyList()
    val headers = rows[headerIndex].map { it.trim() }

    val courseCol = headers.indexOfFirst { isCourseHeader(it) }
    val dateTimeCol = headers.indexOfFirst { it.contains("考试日期时间") || it.contains("考试时间") || it.contains("考试安排") || it.contains("时间") }
    val dateCol = headers.indexOfFirst { it.contains("日期") && it.contains("考试") }
    val roomCol = headers.indexOfFirst {
        it.contains("考试地点") || it.contains("考场") || it.contains("考试教室") || it.contains("考试场地") || it == "地点"
    }
    val seatCol = headers.indexOfFirst { it.contains("座号") || it.contains("座位") }

    val coreCols = setOf(courseCol, dateTimeCol, dateCol, roomCol, seatCol).filter { it >= 0 }.toSet()

    val result = mutableListOf<SchoolExam>()
    for (row in rows.drop(headerIndex + 1)) {
        val course = row.getOrElse(courseCol) { "" }.trim()
        if (course.isBlank()) continue
        // 跳过明显表头/汇总行
        if (isCourseHeader(course) || course.matches(Regex("""^(合计|总计|共\d+.*|序号)$"""))) continue

        var date = ""
        var time = ""
        val rawDateTime = row.getOrElse(dateTimeCol) { "" }.trim().takeIfNotUnknown().orEmpty()
        if (rawDateTime.isNotBlank()) {
            // 形如 2027-01-17(08:10-10:10) / 2027-01-17 08:10-10:10 / 2027-01-17(第1场)
            val dateMatch = Regex("""20\d{2}[-/.年]\d{1,2}[-/.月]\d{1,2}日?""").find(rawDateTime)
            val timeMatch = Regex("""\d{1,2}:\d{2}\s*[-–—~～至到]\s*\d{1,2}:\d{2}""").find(rawDateTime)
            date = dateMatch?.value.orEmpty().replace('/', '-').replace('.', '-')
            time = timeMatch?.value.orEmpty().trim()
        }
        if (date.isBlank()) {
            val rawDate = row.getOrElse(dateCol) { "" }.trim().takeIfNotUnknown().orEmpty()
            Regex("""20\d{2}[-/.年]\d{1,2}[-/.月]\d{1,2}日?""").find(rawDate)?.let {
                date = it.value.replace('/', '-').replace('.', '-')
            }
        }

        val room = row.getOrElse(roomCol) { "" }.trim().takeIfNotUnknown().orEmpty()
        val seat = row.getOrElse(seatCol) { "" }.trim().takeIfNotUnknown().orEmpty()

        // 其余列收进 details（含「未放开不可查」原值，让用户知道学校还没公布）
        val details = buildList {
            for (i in headers.indices) {
                if (i in coreCols) continue
                val label = headers[i]
                val value = row.getOrElse(i) { "" }.trim()
                if (label.isBlank() || value.isBlank()) continue
                if (Regex("""^(序号|操作|选择|勾选)$""").matches(label)) continue
                add(ExamDetail(label, value.take(300)))
            }
        }

        if (date.isBlank() && time.isBlank() && room.isBlank() && seat.isBlank() && details.isEmpty()) continue

        result += SchoolExam(
            course = course.take(200),
            date = date,
            time = time,
            room = room,
            seat = seat,
            details = details,
        )
    }
    // 合并重复（同一课程同一天同一时段）
    return result.distinctBy { listOf(it.course, it.date, it.time, it.room, it.seat).joinToString("|") }
}

/** 教务用「未放开不可查 / 无简称 / 未公布」等占位文字表示暂无数据。 */
private fun String.takeIfNotUnknown(): String? =
    takeIf { it.isNotBlank() && !Regex("""^(未放开不可查|未开放|不可查|暂无|无简称|-|—)$""").matches(it) }

private fun isCourseHeader(text: String): Boolean {
    val t = text.replace(Regex("""[\s*＊:：()（）]"""), "")
    return t == "课程名称" || t == "课程名" || t == "考试科目" || t == "考试课程" || t == "科目名称" || t == "科目"
}

/**
 * 解析 CSV 文本为二维矩阵（支持引号包裹、逗号/Tab 分隔）。
 */
internal fun parseCsvRows(text: String, delimiter: Char? = null): List<List<String>> {
    val raw = text.trimStart('\uFEFF')
    if (raw.isBlank()) return emptyList()
    val sep = delimiter ?: if (raw.lineSequence().take(1).firstOrNull()?.contains('\t') == true) '\t' else ','
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val cell = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < raw.length) {
        val c = raw[i]
        when {
            inQuotes && c == '"' && i + 1 < raw.length && raw[i + 1] == '"' -> { cell.append('"'); i++ }
            c == '"' -> inQuotes = !inQuotes
            !inQuotes && c == sep -> { row.add(cell.toString().trim()); cell.clear() }
            !inQuotes && (c == '\n' || c == '\r') -> {
                if (c == '\r' && i + 1 < raw.length && raw[i + 1] == '\n') i++
                row.add(cell.toString().trim()); cell.clear()
                if (row.any { it.isNotBlank() }) rows.add(row.toList())
                row.clear()
            }
            else -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) {
        row.add(cell.toString().trim())
        if (row.any { it.isNotBlank() }) rows.add(row.toList())
    }
    return rows
}
