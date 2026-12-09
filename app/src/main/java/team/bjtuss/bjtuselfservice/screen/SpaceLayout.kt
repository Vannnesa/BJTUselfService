package team.bjtuss.bjtuselfservice.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.graphics.vector.ImageVector
import team.bjtuss.bjtuselfservice.RouteManager

data class SpaceApp(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String,
    val shortName: String = title.take(2),
)

sealed interface SpaceEntry {
    val id: String

    data class App(override val id: String) : SpaceEntry

    data class Folder(
        override val id: String,
        val name: String,
        val appIds: List<String?>,
    ) : SpaceEntry
}

data class SpaceLayout(val slots: List<SpaceEntry?>) {
    val entries: List<SpaceEntry> get() = slots.filterNotNull()
}

object SpaceCatalog {
    val apps = listOf(
        SpaceApp("grade", "成绩", "成绩、均分与变动", Icons.Default.School, RouteManager.Grade),
        SpaceApp("schedule", "课程表", "本周课程安排", Icons.Default.CalendarMonth, RouteManager.CourseSchedule, "课表"),
        SpaceApp("exams", "考试安排", "考试时间与地点", Icons.Default.EventNote, RouteManager.ExamSchedule, "考试"),
        SpaceApp("homework", "作业", "待办、提交与成绩", Icons.Default.Assignment, RouteManager.HomeWork, "作业"),
        SpaceApp("courseware", "课件", "课程资源库", Icons.Default.Folder, RouteManager.Courseware, "课件"),
        SpaceApp("building", "教室人数评估", "空闲教室与实时人数", Icons.Default.Apartment, RouteManager.Building, "教室"),
        SpaceApp("random", "随机自习", "随机挑一间当前空闲教室", Icons.Default.Casino, RouteManager.RandomClassroom, "随机"),
        SpaceApp("reservations", "教室预约", "查看和取消自习预约", Icons.Default.EventAvailable, RouteManager.ClassroomReservations, "预约"),
        SpaceApp("map", "校园地图", "北京校区建筑与地点", Icons.Default.Map, RouteManager.CampusMap, "地图"),
        SpaceApp("other", "其他功能", "成绩单、邮箱订阅等", Icons.Default.Apps, RouteManager.OtherFunction),
    )

    private val byId = apps.associateBy { it.id }
    fun app(id: String): SpaceApp? = byId[id]

    fun defaultLayout(): SpaceLayout = SpaceLayout(apps.map { SpaceEntry.App(it.id) })
}

fun SpaceLayout.appCount(): Int = entries.sumOf { entry ->
    when (entry) {
        is SpaceEntry.App -> 1
        is SpaceEntry.Folder -> entry.appIds.size
    }
}
