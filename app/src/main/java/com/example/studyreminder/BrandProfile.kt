package com.example.studyreminder

import android.content.Context
import android.os.Build
import java.util.Locale

enum class BrandFamily(val id: String) {
    XIAOMI("xiaomi"),
    HUAWEI("huawei"),
    HONOR("honor"),
    OPPO("oplus"),
    VIVO("vivo"),
    SAMSUNG("samsung"),
    GENERIC("generic")
}

data class BrandHint(
    val key: String,
    val title: String,
    val description: String
)

data class BrandProfile(
    val family: BrandFamily,
    val familyName: String,
    val systemName: String,
    val deviceName: String,
    val forceFullScreen: Boolean,
    val hints: List<BrandHint>
) {
    val id: String = family.id
}

object BrandProfileDetector {

    fun detect(context: Context): BrandProfile {
        val maker = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.ROOT)
        val miuiVersion = prop("ro.miui.ui.version.name")
        val hyperVersion = prop("ro.mi.os.version.name").ifBlank { prop("ro.mi.os.version.code") }
        val family = when {
            maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco") ||
                miuiVersion.isNotBlank() || hyperVersion.isNotBlank() -> BrandFamily.XIAOMI
            maker.contains("honor") -> BrandFamily.HONOR
            maker.contains("huawei") -> BrandFamily.HUAWEI
            maker.contains("oppo") || maker.contains("oneplus") || maker.contains("realme") -> BrandFamily.OPPO
            maker.contains("vivo") || maker.contains("iqoo") -> BrandFamily.VIVO
            maker.contains("samsung") -> BrandFamily.SAMSUNG
            else -> BrandFamily.GENERIC
        }
        val familyName = when (family) {
            BrandFamily.XIAOMI -> "小米 / Redmi / POCO"
            BrandFamily.HUAWEI -> "华为"
            BrandFamily.HONOR -> "荣耀"
            BrandFamily.OPPO -> "OPPO / 一加 / realme"
            BrandFamily.VIVO -> "vivo / iQOO"
            BrandFamily.SAMSUNG -> "三星"
            BrandFamily.GENERIC -> "其他 Android 设备"
        }
        val systemName = when (family) {
            BrandFamily.XIAOMI -> if (hyperVersion.isNotBlank()) "HyperOS" else if (miuiVersion.isNotBlank()) "MIUI" else "小米 Android"
            BrandFamily.HUAWEI, BrandFamily.HONOR -> "HarmonyOS / EMUI"
            BrandFamily.OPPO -> "ColorOS"
            BrandFamily.VIVO -> "OriginOS"
            BrandFamily.SAMSUNG -> "One UI"
            BrandFamily.GENERIC -> "Android ${Build.VERSION.RELEASE}"
        }
        val deviceName = listOf(Build.MANUFACTURER, Build.MODEL)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()
        val forceFullScreen = family in setOf(
            BrandFamily.XIAOMI, BrandFamily.HUAWEI, BrandFamily.HONOR,
            BrandFamily.OPPO, BrandFamily.VIVO
        )
        return BrandProfile(
            family = family,
            familyName = familyName,
            systemName = systemName,
            deviceName = deviceName,
            forceFullScreen = forceFullScreen,
            hints = hintsFor(family)
        )
    }

    private fun hintsFor(family: BrandFamily): List<BrandHint> = when (family) {
        BrandFamily.XIAOMI -> listOf(
            BrandHint(
                "miui_float",
                "悬浮通知（横幅）",
                "在 应用通知管理 → 律学表 → 悬浮通知 中开启。若有隐藏方式，选择“不隐藏”。"
            ),
            BrandHint(
                "miui_permissions",
                "后台弹出界面 / 锁屏显示",
                "在 其他权限 中允许“后台弹出界面”“显示悬浮窗”“锁屏显示”，全屏强提醒才能从后台/锁屏弹出。"
            ),
            BrandHint(
                "miui_autostart",
                "自启动 / 省电策略",
                "允许自启动；省电策略设为“不限制”。建议同时锁定最近任务。"
            ),
            BrandHint(
                "miui_filter",
                "通知过滤",
                "若通知管理里有“通知过滤”或“重要通知”，把律学表设为重要/不过滤。"
            )
        )
        BrandFamily.HUAWEI, BrandFamily.HONOR -> listOf(
            BrandHint(
                "huawei_notify",
                "横幅通知 / 锁屏通知",
                "在 应用通知管理 中允许“横幅通知”“锁屏通知”“响铃”。"
            ),
            BrandHint(
                "huawei_startup",
                "应用启动管理",
                "将律学表设为手动管理：允许自启动、关联启动、后台活动。"
            ),
            BrandHint(
                "huawei_battery",
                "省电策略 / 休眠保持",
                "关闭“智能省电”等限制，允许后台活动；多任务界面下拉锁定律学表。"
            )
        )
        BrandFamily.OPPO -> listOf(
            BrandHint(
                "oppo_notify",
                "横幅通知 / 锁屏通知",
                "在 应用通知管理 中允许按钮横幅、锁屏通知和响铃。"
            ),
            BrandHint(
                "oppo_battery",
                "耗电管理 / 自启动",
                "允许完全后台行为、自启动；关闭智能省电限制。"
            ),
            BrandHint(
                "oppo_recent",
                "最近任务锁定",
                "在多任务界面下拉锁定律学表，减少后台被清理。"
            )
        )
        BrandFamily.VIVO -> listOf(
            BrandHint(
                "vivo_notify",
                "横幅通知 / 锁屏通知",
                "在 应用通知管理 中允许横幅通知、锁屏通知和声音。"
            ),
            BrandHint(
                "vivo_bg",
                "自启动 / 后台高耗电",
                "i管家 → 应用管理 → 权限管理 → 自启动：允许；电池 → 后台耗电管理：允许后台高耗电。"
            )
        )
        BrandFamily.SAMSUNG -> listOf(
            BrandHint(
                "samsung_notify",
                "通知类别横幅",
                "在 设置 → 通知 → 律学表 → 通知类别 中确认重要/高优先级，并打开横幅与锁屏通知。"
            ),
            BrandHint(
                "samsung_battery",
                "后台使用限制",
                "设置 → 电池 → 后台使用限制：把律学表加入“从不休眠的应用”。"
            )
        )
        BrandFamily.GENERIC -> listOf(
            BrandHint(
                "generic_notify",
                "横幅 / 锁屏通知",
                "在 系统设置 → 应用 → 律学表 → 通知 中允许横幅、锁屏通知与响铃。"
            ),
            BrandHint(
                "generic_battery",
                "自启动 / 电池优化",
                "允许自启动，并把电池优化设为“不限制”。不同系统的入口名称可能略有不同。"
            )
        )
    }

    private fun prop(key: String): String = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val getter = clazz.getMethod("get", String::class.java)
        getter.invoke(null, key) as? String ?: ""
    }.getOrDefault("")
}

/** One-time brand defaults applied to the app's own settings. */
object BrandDefaults {
    fun applyIfNeeded(context: Context): BrandProfile {
        val profile = BrandProfileDetector.detect(context)
        if (AppPrefs.appliedBrandProfile(context) == profile.id) return profile
        if (profile.forceFullScreen) {
            val repo = TaskRepository(context).also { it.ensureSeeded() }
            val tasks = repo.getTasks()
            if (tasks.any { !it.fullScreen }) {
                repo.saveTasks(tasks.map { it.copy(fullScreen = true) })
            }
        }
        // In-app settings that have safe defaults for every brand.
        AppPrefs.setKeeperEnabled(context, true)
        AppPrefs.markBrandProfileApplied(context, profile.id)
        return profile
    }
}
