// 二次开发修改：浙大城市学院「城院课表」定制，详见项目根目录 NOTICE.md。
// 基于 crh2007530/brave-timetable-universal（Apache-2.0，Copyright 2025 XingHeYuZhuan）。
package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.xingheyuzhuan.shiguangschedule.data.model.SchoolHistoryModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single
import school_index.Adapter
import school_index.AdapterCategory
import school_index.School
import school_index.SchoolIndex

/**
 * 学校数据仓库。
 * 职责：处理内部存储中 Protobuf 学校索引文件的读取、解析与响应式流派发。
 */
@Single
class SchoolRepository(
    private val fileSystem: FileSystem,
    @Named("FilesDir") private val filesDir: Path
) {

    // 定义需要在一级菜单中显示的教务类别
    private val RELEVANT_MENU_CATEGORIES = setOf(
        AdapterCategory.BACHELOR_AND_ASSOCIATE,
        AdapterCategory.POSTGRADUATE,
        AdapterCategory.GENERAL_TOOL
    )

    // 用于触发文件重新加载信号的通知流
    private val _reloadSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * 手动触发仓库重新解析 Protobuf（例如更新仓库文件成功后调用）
     */
    fun refresh() {
        _reloadSignal.tryEmit(Unit)
    }

    /**
     * 核心加载函数：从内部存储文件读取 Protobuf 索引。
     */
    private suspend fun loadIndex(): SchoolIndex? {
        return withContext(Dispatchers.IO) {
            val internalPath = filesDir / "repo/index/school_index.pb"

            if (!fileSystem.exists(internalPath)) {
                println("错误：Protobuf 索引文件未找到: $internalPath")
                return@withContext null
            }

            try {
                fileSystem.source(internalPath).use { source ->
                    return@withContext SchoolIndex.ADAPTER.decode(source.buffer())
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    /**
     * 【响应式核心】提供学校列表的观察 Flow。
     * 当收到 `refresh()` 信号或初始化时，自动读取本地文件并发射最新学校数据。
     */
    fun getSchoolsFlow(): Flow<List<School>> {
        return _reloadSignal
            .onStart { emit(Unit) } // 首次订阅时立即触发一次加载
            .map {
                getSchools()
            }
            .distinctUntilChanged()
    }

    /**
     * 获取学校列表。
     * 本校专属定制：只保留浙大城市学院，隐藏内置 500+ 高校库中的其他学校。
     */
    suspend fun getSchools(): List<School> = listOf(HZCU_SCHOOL)

    companion object {
        /** 浙大城市学院专属条目（列表与搜索均只显示这一所学校）。 */
        val HZCU_SCHOOL = School(
            id = "HZCU",
            name = "浙大城市学院",
            initial = "Z",
            resource_folder = "HZCU",
            adapters = listOf(
                Adapter(
                    adapter_id = "HZCU_01",
                    adapter_name = "浙大城市学院教务系统",
                    category = AdapterCategory.BACHELOR_AND_ASSOCIATE,
                    asset_js_path = "",
                    import_url = "https://ijw.hzcu.edu.cn/",
                    description = "教学管理信息服务平台（正方），支持内置浏览器抓取课表",
                    maintainer = "WorkBuddy",
                )
            ),
        )
    }

    /**
     * 【二级页面数据】根据学校 ID 获取其所有的适配器列表。
     */
    suspend fun getAdaptersForSchool(schoolId: String): List<Adapter> {
        if (schoolId == HZCU_SCHOOL.id) return HZCU_SCHOOL.adapters
        return withContext(Dispatchers.IO) {
            val index = loadIndex()
            val school = index?.schools?.find { it.id == schoolId }
            return@withContext school?.adapters ?: emptyList()
        }
    }

    /**
     * 辅助方法：通过 ID 获取单个学校对象
     */
    suspend fun getSchoolById(id: String): School? {
        if (id == HZCU_SCHOOL.id) return HZCU_SCHOOL
        return withContext(Dispatchers.IO) {
            val index = loadIndex()
            return@withContext index?.schools?.find { it.id == id }
        }
    }
}

/**
 * 用户记录仓库
 */
@Single
class SchoolHistoryRepository(
    @Named("SchoolHistory") private val dataStore: DataStore<Preferences>
) {
    val historyFlow: Flow<SchoolHistoryModel> = dataStore.data.map { prefs ->
        SchoolHistoryModel.fromPreferences(prefs)
    }

    /**
     * 保存上次选择的学校
     */
    suspend fun saveLastSchool(category: AdapterCategory, school: School) {
        dataStore.edit { prefs ->
            val keys = SchoolHistoryModel.getKeysForCategory(category)
            prefs[keys.first] = school.id
            prefs[keys.second] = school.name
            prefs[keys.third] = school.resource_folder
        }
    }

    /**
     * 清除历史记录
     */
    suspend fun clearHistory(category: AdapterCategory) {
        dataStore.edit { prefs ->
            val keys = SchoolHistoryModel.getKeysForCategory(category)
            prefs.remove(keys.first)
            prefs.remove(keys.second)
            prefs.remove(keys.third)
        }
    }
}