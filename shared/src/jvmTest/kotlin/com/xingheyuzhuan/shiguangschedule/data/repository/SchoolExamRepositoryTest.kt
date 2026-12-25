// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals

class SchoolExamRepositoryTest {
    @Test
    fun decodesZfSoftExamWithDateAndTimeInOneCell() {
        val json = """[{"course":"微积分Ⅰ","date":"2027-01-12(星期二) 09:00-11:00","time":"","room":"浙大城市学院教五305","seat":"12","details":[]}]"""
        val exams = decodeSchoolExams(json)!!
        val exam = exams.single()
        assertEquals("微积分Ⅰ", exam.course)
        assertEquals("2027-01-12", exam.date)
        assertEquals("09:00-11:00", exam.time)
        assertEquals("浙大城市学院教五305", exam.room)
        assertEquals("12", exam.seat)
    }

    @Test
    fun decodesExamDetailsForSecondaryInfo() {
        val json = """[{"course":"线性代数","date":"2027-01-12","time":"14:00-16:00","room":"教五305","seat":"35","details":[{"label":"学年","value":"2026-2027"},{"label":"考试方式","value":"闭卷"},{"label":"场地简称","value":"无简称"}]}]"""
        val exam = decodeSchoolExams(json)!!.single()
        assertEquals(3, exam.details.size)
        assertEquals("考试方式", exam.details[1].label)
        assertEquals("闭卷", exam.details[1].value)
    }

    @Test
    fun scriptCoversHiddenTablesAndMergedCells() {
        val script = com.xingheyuzhuan.shiguangschedule.ui.exams.EXAM_PAGE_SCRIPT
        // 简化断言：脚本必须含 expandTable / scanCards / iframe 递归
        kotlin.test.assertTrue("expandTable" in script)
        kotlin.test.assertTrue("scanCards" in script)
        kotlin.test.assertTrue("iframe,frame" in script)
    }
}
