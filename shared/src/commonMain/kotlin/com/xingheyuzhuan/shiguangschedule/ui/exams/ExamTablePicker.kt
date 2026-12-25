// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.ui.exams

import androidx.compose.runtime.Composable

/**
 * 选择教务导出的考试表格文件（.xlsx / .csv），解析为「行 × 单元格」文本矩阵。
 *
 * 回调参数 rows 为 null 表示用户取消或解析失败。
 * 返回 null 表示当前平台不支持文件选择。
 */
@Composable
internal expect fun rememberExamTablePicker(
    onPicked: (fileName: String, rows: List<List<String>>?) -> Unit
): (() -> Unit)?
