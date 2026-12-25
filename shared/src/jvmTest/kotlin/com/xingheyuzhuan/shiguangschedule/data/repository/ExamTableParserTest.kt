// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExamTableParserTest {
    private val headers = listOf(
        "学年", "学期", "课程名称", "考试时间", "考试地点", "考试校区", "课程代码", "重修标记",
        "考试名称", "备注", "教学班名称", "开课学院", "教学班组成", "校区", "考试方式", "场地简称", "考试座号",
    )

    private fun row(
        course: String, dateTime: String, room: String, seat: String,
        code: String, teachingClass: String, college: String, members: String = "电信2603;电信2604",
        examName: String = "2026-2027学年第1学期期末考试",
    ) = listOf(
        "2026-2027", "1", course, dateTime, room, "浙大城市学院", code, "否",
        examName, "", teachingClass, college, members, "浙大城市学院", "", "无简称", seat,
    )

    @Test
    fun parsesZfSoftExportedExamTable() {
        val rows = listOf(
            headers,
            row("线性代数", "2027-01-17(08:10-10:10)", "教五305", "35", "101177", "(2026-2027-1)-101177-C26022-2", "理学基础教育中心"),
            row("微积分Ⅰ", "2027-01-16(08:10-10:10)", "教五606", "32", "A01001", "(2026-2027-1)-A01001-C25076-2", "理学基础教育中心"),
            row("计算思维与人工智能", "2027-01-15(10:40-12:40)", "理4-220", "54", "A01035", "(2026-2027-1)-A01035-C12556-2", "计算机与计算科学学院"),
            row("大学英语3级", "2027-01-14(10:40-12:40)", "教三505", "7", "A08081", "(2026-2027-1)-A08081-J09023-1", "外国语学院", members = "2026"),
            row("思想道德与法治", "2027-01-12(15:40-17:10)", "理4-420", "65", "A41001", "(2026-2027-1)-A41001-C21128-3", "马克思主义学院"),
        )
        val exams = parseSchoolExamsFromRows(rows)
        assertEquals(5, exams.size)
        exams.forEach {
            assertTrue(it.date.startsWith("2027-01-"), "${it.course} 日期")
            assertTrue(":" in it.time, "${it.course} 时间")
            assertTrue(it.room.isNotBlank(), "${it.course} 地点")
            assertTrue(it.seat.isNotBlank(), "${it.course} 座号")
            assertTrue(it.details.isNotEmpty(), "${it.course} 次要信息")
        }
        val first = exams.first()
        assertEquals("线性代数", first.course)
        assertEquals("2027-01-17", first.date)
        assertEquals("08:10-10:10", first.time)
        assertEquals("教五305", first.room)
        assertEquals("35", first.seat)
        // 次要列进入 details，核心列不重复进入
        assertTrue(first.details.any { it.label == "开课学院" && it.value == "理学基础教育中心" })
        assertTrue(first.details.any { it.label == "课程代码" && it.value == "101177" })
        assertTrue(first.details.none { it.label == "课程名称" || it.label == "考试座号" })
    }

    @Test
    fun keepsMidtermRowsMarkedNotPublished() {
        val rows = listOf(
            headers,
            row("计算思维与人工智能", "未放开不可查", "未放开不可查", "未放开不可查", "A01035",
                "(2026-2027-1)-A01035-C12556-2", "计算机与计算科学学院",
                examName = "2026-2027学年第1学期期中考试"),
        )
        val exam = parseSchoolExamsFromRows(rows).single()
        assertEquals("计算思维与人工智能", exam.course)
        assertEquals("", exam.date)
        assertEquals("", exam.time)
        assertEquals("", exam.room)
        assertEquals("", exam.seat)
        assertTrue(exam.details.any { it.label == "考试名称" && it.value.contains("期中考试") })
    }

    @Test
    fun parsesCsvWithQuotes() {
        val csv = "课程名称,考试时间,考试地点,考试座号\n" +
            "\"微积分Ⅰ\",2027-01-16(08:10-10:10),教五606,32\n"
        val rows = parseCsvRows(csv)
        val exam = parseSchoolExamsFromRows(rows).single()
        assertEquals("微积分Ⅰ", exam.course)
        assertEquals("教五606", exam.room)
        assertEquals("32", exam.seat)
    }
}
