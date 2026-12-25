// 二次开发新增：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.data.weather

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WeatherApiTest {
    @Test
    fun usesGongshuDistrictHangzhouCoordinates() {
        val url = WeatherApi.url(7)
        assertTrue(url.contains("latitude=30.3195&longitude=120.1425"), "天气坐标应为杭州市拱墅区：$url")
        assertTrue(url.contains("timezone=Asia%2FShanghai"))
        assertEquals("杭州市拱墅区", WeatherApi.CITY_LABEL)
    }
}
