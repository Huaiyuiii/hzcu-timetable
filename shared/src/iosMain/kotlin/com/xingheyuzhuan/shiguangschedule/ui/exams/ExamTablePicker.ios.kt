// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.ui.exams

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberExamTablePicker(
    onPicked: (fileName: String, rows: List<List<String>>?) -> Unit
): (() -> Unit)? = null
