// 二次开发修改：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseWithWeeks
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlot
import com.xingheyuzhuan.shiguangschedule.data.model.schedule_style.BorderTypeProto
import com.xingheyuzhuan.shiguangschedule.data.model.schedule_style.ScheduleModeProto
import com.xingheyuzhuan.shiguangschedule.ui.theme.LocalIsDarkTheme
import org.jetbrains.compose.resources.stringResource
import shiguangschedule.shared.generated.resources.Res
import shiguangschedule.shared.generated.resources.label_course_other_week

/**
 * 在连续英文单词（≥4 个英文字母，如 Python、English）前后插入换行，
 * 让英文独占一行、中文照常逐字折行，避免窄列里把 Python 拆成「Pyth / on」。
 * 经 HTML 对比实验验证：U+FEFF 零宽字符在窄列下仍会被拆，整词换行效果最好。
 */
private fun keepAsciiWordsTogether(text: String): String {
    if (text.isEmpty()) return text
    val withBreaks = Regex("""([A-Za-z]{4,})""").replace(text) { m ->
        "\n${m.value}\n"
    }
    // 合并多余换行，去掉首尾换行
    return Regex("""\n{2,}""").replace(withBreaks, "\n").trim('\n')
}

@Composable
fun CourseBlock(
    courseWrapper: CourseWithWeeks,
    isVisualDemoted: Boolean,
    style: ScheduleGridStyleComposed,
    timeSlots: List<TimeSlot>,
    modifier: Modifier = Modifier,
    isFloating: Boolean = false // 标记当前块是否处于长按选中/悬浮状态
) {
    val course = courseWrapper.course
    val isDarkTheme = LocalIsDarkTheme.current

    // 颜色适配
    val coursePalette = style.courseColorMaps.getOrNull(course.colorInt) ?: style.courseColorMaps.firstOrNull()
    val theme = MaterialTheme.colorScheme
    val useMutedColors = isVisualDemoted && !isFloating
    val courseColor = (if (isDarkTheme) coursePalette?.dark else coursePalette?.light)
        ?: theme.primaryContainer
    val currentAlpha = if (isFloating) 0.95f else style.courseBlockAlpha
    val blockColor = when {
        useMutedColors -> theme.surfaceContainer
        isDarkTheme -> courseColor
        else -> lerp(courseColor, theme.surface, 0.34f)
    }.copy(alpha = currentAlpha)
    val textColor = when {
        useMutedColors -> theme.onSurfaceVariant
        style.courseTextColor != null -> style.courseTextColor
        isDarkTheme -> theme.onSurface
        else -> lerp(courseColor, theme.onSurface, 0.78f)
    }
    val accentColor = when {
        useMutedColors -> theme.outlineVariant
        isDarkTheme -> lerp(courseColor, Color.White, 0.46f)
        else -> lerp(courseColor, theme.onSurface, 0.32f)
    }

    // 字体大小（紧凑风格：字号再缩小一档，让 Python 等英文单词能完整落在一列内）
    val titleSize = (10 * style.fontScale).sp
    val s10 = (8.5f * style.fontScale).sp

    // 核心分支逻辑：判断 24小时模式 与 节次模式 的时间文本渲染
    val customStartTime = course.customStartTime
    val customEndTime = course.customEndTime
    val customTimeString = if (customStartTime != null && customEndTime != null) "$customStartTime - $customEndTime" else null
    val isCustomTimeCourse = customTimeString != null

    val timeTextToShow = if (style.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
        // 24小时绝对时间轴模式：全部课程都显示起止时间
        if (isCustomTimeCourse) {
            customTimeString
        } else {
            val startSlot = timeSlots.find { it.number == course.startSection }
            val endSlot = timeSlots.find { it.number == course.endSection }
            if (startSlot != null && endSlot != null) "${startSlot.startTime} - ${endSlot.endTime}" else null
        }
    } else {
        // 传统节次模式：只有自定义课程显示起止时间；普通节次课程只有在开启展示开始时间时才显示开始时间
        if (isCustomTimeCourse) {
            customTimeString
        } else if (style.showStartTime) {
            timeSlots.find { it.number == course.startSection }?.startTime
        } else {
            null
        }
    }

    // 边框样式配置
    val borderColor = if (isFloating) Color(0xFF2196F3) else MaterialTheme.colorScheme.outline
    val borderWidth = if (isFloating) 2.dp else 1.dp
    val borderAlpha = if (isFloating) 1.0f else style.courseBlockAlpha
    val shape = RoundedCornerShape(style.courseBlockCornerRadius)

    val borderModifier = when (style.borderType) {
        BorderTypeProto.BORDER_TYPE_SOLID -> {
            Modifier.border(borderWidth, borderColor.copy(alpha = borderAlpha), shape)
        }
        BorderTypeProto.BORDER_TYPE_DASHED -> {
            Modifier.drawBehind {
                val strokeWidth = borderWidth.toPx()
                val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 10f), 0f)
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    color = borderColor.copy(alpha = borderAlpha),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth, pathEffect = dashPathEffect)
                )
            }
        }
        else -> {
            if (isFloating) Modifier.border(borderWidth, borderColor, shape) else Modifier
        }
    }

    val horizontalAlignment = if (style.textAlignCenterHorizontal) Alignment.CenterHorizontally else Alignment.Start
    val verticalArrangement = if (style.textAlignCenterVertical) Arrangement.Center else Arrangement.Top
    val textAlign = if (style.textAlignCenterHorizontal) TextAlign.Center else TextAlign.Start

    // 选中捏起时，增加三维物理阴影
    val floatingShadowModifier = if (isFloating) {
        Modifier.shadow(elevation = 8.dp, shape = shape, clip = false)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(floatingShadowModifier)
            .fillMaxSize()
            .then(borderModifier)
            .clip(shape)
            .background(color = blockColor)
            .drawBehind {
                val inset = style.courseBlockInnerPadding.toPx()
                val markerWidth = (size.width - 2 * inset).coerceIn(0f, 12.dp.toPx())
                if (!useMutedColors && markerWidth > 0f && size.height >= 40.dp.toPx()) {
                    drawRoundRect(
                        color = accentColor.copy(alpha = currentAlpha),
                        topLeft = Offset(inset, 7.dp.toPx()),
                        size = Size(markerWidth, 3.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                }
            }
    ) {
        // 课程文字内容容器
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(top = if (useMutedColors) 2.dp else 4.dp)
                .padding(style.courseBlockInnerPadding),
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = verticalArrangement
        ) {
            if (useMutedColors) {
                Text(
                    text = stringResource(Res.string.label_course_other_week),
                    fontSize = s10,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (timeTextToShow != null) {
                Text(
                    text = timeTextToShow,
                    fontSize = s10,
                    color = textColor.copy(alpha = 0.8f),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = textAlign,
                    style = TextStyle(lineHeight = 1.em)
                )
            }

            Text(
                text = keepAsciiWordsTogether(course.name.substringBefore(" | ")),
                fontSize = titleSize,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                // 紧凑课表风格：尽量折行填满卡片，超出的由卡片边界裁剪（类似主流课表 App）
                maxLines = 24,
                overflow = TextOverflow.Ellipsis,
                softWrap = true,
                textAlign = textAlign,
                style = TextStyle(lineHeight = 1.05.em)
            )

            if (!style.hideTeacher) {
                val teacher = course.teacher
                if (teacher.isNotBlank()) {
                    Text(text = teacher, fontSize = s10, color = textColor, textAlign = textAlign, overflow = TextOverflow.Ellipsis, style = TextStyle(lineHeight = 1.em))
                }
            }

            if (!style.hideLocation) {
                val position = course.position
                if (position.isNotBlank()) {
                    val prefix = if (style.removeLocationAt) "" else "@"
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = keepAsciiWordsTogether("$prefix$position"),
                        fontSize = s10,
                        color = textColor.copy(alpha = 0.9f),
                        textAlign = textAlign,
                        maxLines = 12,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(lineHeight = 1.05.em)
                    )
                }
            }
        }

    }
}
