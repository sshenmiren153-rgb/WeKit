package dev.ujhhgtg.wekit.features.items.beautify

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ujhhgtg.wekit.R
import dev.ujhhgtg.wekit.features.core.ClickableFeature
import dev.ujhhgtg.wekit.features.core.FeatureCategoryIds
import dev.ujhhgtg.wekit.preferences.WePrefs
import dev.ujhhgtg.wekit.preferences.WePrefs.Companion.prefOption
import dev.ujhhgtg.wekit.ui.content.AlertDialogContent
import dev.ujhhgtg.wekit.ui.content.Button
import dev.ujhhgtg.wekit.ui.content.DefaultColumn
import dev.ujhhgtg.wekit.ui.content.TextButton
import dev.ujhhgtg.wekit.ui.utils.showComposeDialog
import dev.ujhhgtg.wekit.utils.WeLogger
import dev.ujhhgtg.wekit.utils.android.showToast
import dev.ujhhgtg.wekit.utils.fs.KnownPaths
import dev.ujhhgtg.wekit.utils.fs.asAndroidUri
import dev.ujhhgtg.wekit.utils.fs.createDirsSafe
import dev.ujhhgtg.wekit.utils.nul
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.deleteIfExists
import kotlin.io.path.div
import kotlin.io.path.exists

/**
 * 主题商店：内置免费主题一键应用（全局壁纸 + 消息气泡）。
 *
 * 框架移植自 WCX 的 ThemeStore（Johnny520/WCX，GPL-3.0），按 WeKit 框架重写：
 * WCX 版壁纸/气泡为 APK 内置图片素材；本版素材全部为代码现场生成的原创渐变壁纸
 * 与圆角气泡（不含任何第三方 IP / 付费素材），应用时写入模块数据目录，
 * 复用既有「应用全局背景」与「自定义消息气泡」两项功能生效，重启微信后保持。
 * 与「主题」（THEMES_PATH 文件夹主题）并存：商店管壁纸+气泡，主题管颜色/图片替换；
 * 商店选「恢复默认」或从未应用时不装任何 hook，不影响无主题不套 hook 的修复。
 */
object ThemeStore : ClickableFeature() {

    override val technicalId = "主题商店"
    override val nameRes = R.string.feature_theme_store_name
    override val categoryIds = listOf(FeatureCategoryIds.BEAUTIFY)
    override val descriptionRes = R.string.feature_theme_store_description

    private const val TAG = "ThemeStore"

    // 与 ApplyGlobalBackground / CustomMessageBubbles 共用的文件与偏好键
    private const val GLOBAL_BACKGROUND_FILE = "global_background.png"
    private const val LEFT_BUBBLE_FILE = "left_bubble.9.png"   // 对方
    private const val RIGHT_BUBBLE_FILE = "right_bubble.9.png" // 自己
    private const val GLOBAL_BG_FEATURE_ID = "应用全局背景"
    private const val CUSTOM_BUBBLES_FEATURE_ID = "自定义消息气泡"

    private var activeThemeId by prefOption("theme_store_active_id", "")
    private var overlayOpacityPct by prefOption("theme_store_overlay_opacity", 35)
    private var globalBgUri by prefOption("global_bg_uri", nul<String>())
    private var globalBgOpacity by prefOption("global_bg_opacity", 0.10f)
    private var backupDone by prefOption("theme_store_backup_done", false)
    private var backupBgUri by prefOption("theme_store_backup_bg_uri", nul<String>())
    private var backupBgOpacity by prefOption("theme_store_backup_bg_opacity", 0.10f)

    private data class StoreTheme(
        val id: String,
        val name: String,
        val topColor: Int,
        val bottomColor: Int,
        val accentColor: Int,
        val bubbleOtherColor: Int,
        val bubbleSelfColor: Int,
    )

    // 自制免费主题：纯色渐变 + 圆点装饰，全部原创，无第三方素材
    private val builtinThemes = listOf(
        StoreTheme(
            id = "pink_black_lolita", name = "粉黑洛丽塔",
            topColor = 0xFF2B1B24.toInt(), bottomColor = 0xFFF7C8D8.toInt(),
            accentColor = 0xFFFF8FAB.toInt(),
            bubbleOtherColor = 0xFFFFF0F5.toInt(), bubbleSelfColor = 0xFFFFB3C6.toInt(),
        ),
        StoreTheme(
            id = "shen_qingci", name = "沈清辞",
            topColor = 0xFF14101A.toInt(), bottomColor = 0xFF4A3550.toInt(),
            accentColor = 0xFFD8B4E2.toInt(),
            bubbleOtherColor = 0xFFF3EAF7.toInt(), bubbleSelfColor = 0xFFC9A0DC.toInt(),
        ),
        StoreTheme(
            id = "dark_night", name = "深色夜幕",
            topColor = 0xFF0E1420.toInt(), bottomColor = 0xFF243447.toInt(),
            accentColor = 0xFF5B8DEF.toInt(),
            bubbleOtherColor = 0xFF2A3648.toInt(), bubbleSelfColor = 0xFF3D5A80.toInt(),
        ),
        StoreTheme(
            id = "fresh_mint", name = "清新薄荷",
            topColor = 0xFFE6F7EE.toInt(), bottomColor = 0xFFBFEAD2.toInt(),
            accentColor = 0xFF3DBE8B.toInt(),
            bubbleOtherColor = 0xFFFFFFFF.toInt(), bubbleSelfColor = 0xFFA7E8C5.toInt(),
        ),
        StoreTheme(
            id = "cream_yellow", name = "奶油黄",
            topColor = 0xFFFFF8E1.toInt(), bottomColor = 0xFFFFE3A3.toInt(),
            accentColor = 0xFFF2B544.toInt(),
            bubbleOtherColor = 0xFFFFFFFF.toInt(), bubbleSelfColor = 0xFFFFD97A.toInt(),
        ),
        StoreTheme(
            id = "sky_blue", name = "天空蓝",
            topColor = 0xFFE3F2FD.toInt(), bottomColor = 0xFFA9D6F5.toInt(),
            accentColor = 0xFF42A5F5.toInt(),
            bubbleOtherColor = 0xFFFFFFFF.toInt(), bubbleSelfColor = 0xFF90CAF9.toInt(),
        ),
    )

    private val backupDir by lazy {
        (KnownPaths.moduleData / "theme_store" / "backup").createDirsSafe()
    }

    override fun onEnable() {
        // 商店本身不装 hook：壁纸/气泡由「应用全局背景」「自定义消息气泡」生效。
        // 从未应用或已恢复默认时完全无副作用。
        if (activeThemeId.isNotEmpty()) {
            WeLogger.i(TAG, "当前商店主题：$activeThemeId")
        }
    }

    override fun onDisable() {
        // 不自动恢复默认：关商店开关不应悄悄撤掉用户已应用的壁纸/气泡，
        // 恢复走商店内「恢复默认主题」。
    }

    private fun applyTheme(theme: StoreTheme): Boolean = runCatching {
        backupExisting()
        val assets = KnownPaths.moduleAssets
        writePng(generateWallpaper(theme), assets / GLOBAL_BACKGROUND_FILE)
        writePng(generateBubble(theme.bubbleOtherColor, theme.accentColor), assets / LEFT_BUBBLE_FILE)
        writePng(generateBubble(theme.bubbleSelfColor, theme.accentColor), assets / RIGHT_BUBBLE_FILE)
        globalBgUri = (assets / GLOBAL_BACKGROUND_FILE).asAndroidUri.toString()
        globalBgOpacity = overlayOpacityPct.coerceIn(5, 80) / 100f
        WePrefs.putBool(GLOBAL_BG_FEATURE_ID, true)
        WePrefs.putBool(CUSTOM_BUBBLES_FEATURE_ID, true)
        activeThemeId = theme.id
        WeLogger.i(TAG, "已应用商店主题：${theme.name}")
        true
    }.onFailure {
        WeLogger.e(TAG, "应用商店主题失败", it)
    }.getOrDefault(false)

    private fun restoreDefault(): Boolean = runCatching {
        val assets = KnownPaths.moduleAssets
        restoreFile(backupDir / GLOBAL_BACKGROUND_FILE, assets / GLOBAL_BACKGROUND_FILE)
        restoreFile(backupDir / LEFT_BUBBLE_FILE, assets / LEFT_BUBBLE_FILE)
        restoreFile(backupDir / RIGHT_BUBBLE_FILE, assets / RIGHT_BUBBLE_FILE)
        globalBgUri = backupBgUri
        globalBgOpacity = backupBgOpacity
        activeThemeId = ""
        WeLogger.i(TAG, "已恢复默认主题")
        true
    }.onFailure {
        WeLogger.e(TAG, "恢复默认主题失败", it)
    }.getOrDefault(false)

    /** 首次应用前备份用户原有壁纸/气泡与背景偏好，恢复默认时还原。 */
    private fun backupExisting() {
        if (backupDone) return
        val assets = KnownPaths.moduleAssets
        listOf(GLOBAL_BACKGROUND_FILE, LEFT_BUBBLE_FILE, RIGHT_BUBBLE_FILE).forEach { name ->
            val src = assets / name
            if (src.exists()) {
                Files.copy(src, backupDir / name, StandardCopyOption.REPLACE_EXISTING)
            }
        }
        backupBgUri = globalBgUri
        backupBgOpacity = globalBgOpacity
        backupDone = true
    }

    private fun restoreFile(backup: Path, dest: Path) {
        if (backup.exists()) {
            Files.copy(backup, dest, StandardCopyOption.REPLACE_EXISTING)
        } else {
            dest.deleteIfExists()
        }
    }

    private fun writePng(bitmap: Bitmap, dest: Path) {
        dest.parent?.createDirsSafe()
        dest.toFile().outputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG 编码失败" }
        }
        bitmap.recycle()
    }

    /** 原创渐变壁纸：竖向渐变 + 半透明圆点装饰。 */
    private fun generateWallpaper(theme: StoreTheme): Bitmap {
        val width = 720
        val height = 1280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            theme.topColor, theme.bottomColor, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        // 确定性圆点排布（固定种子感的手写坐标，避免每次生成不同）
        val dots = listOf(
            Triple(0.15f, 0.12f, 90f), Triple(0.85f, 0.20f, 130f),
            Triple(0.70f, 0.45f, 70f), Triple(0.20f, 0.55f, 110f),
            Triple(0.88f, 0.72f, 95f), Triple(0.12f, 0.85f, 140f),
            Triple(0.55f, 0.92f, 80f), Triple(0.45f, 0.30f, 55f),
        )
        dots.forEachIndexed { index, (fx, fy, radius) ->
            paint.color = theme.accentColor
            paint.alpha = if (index % 2 == 0) 46 else 30
            canvas.drawCircle(width * fx, height * fy, radius, paint)
        }
        paint.alpha = 255
        return bitmap
    }

    /**
     * 原创圆角气泡 nine-patch 源图：1px 黑边标记拉伸区与内容区，
     * 与「自定义消息气泡」的解析方式一致（顶/左黑边为拉伸，底/右黑边为内容）。
     */
    private fun generateBubble(fillColor: Int, accentColor: Int): Bitmap {
        val width = 122
        val height = 82
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // 气泡本体（内缩 1px 给黑边标记留位）
        paint.color = fillColor
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(1f, 1f, width - 1f, height - 1f), 18f, 18f, paint)
        paint.color = accentColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRoundRect(RectF(2f, 2f, width - 2f, height - 2f), 17f, 17f, paint)
        // nine-patch 黑边：顶/左为拉伸区（避开圆角），底/右为内容区
        val black = Paint().apply { color = Color.BLACK }
        canvas.drawRect(31f, 0f, width - 31f, 1f, black)          // 顶：横向拉伸
        canvas.drawRect(0f, 21f, 1f, height - 21f, black)          // 左：纵向拉伸
        canvas.drawRect(16f, height - 1f, width - 16f, height.toFloat(), black) // 底：内容区
        canvas.drawRect(width - 1f, 12f, width.toFloat(), height - 12f, black)  // 右：内容区
        return bitmap
    }

    override fun onClick(context: ComponentActivity) {
        showComposeDialog(context) {
            var currentId by remember { mutableStateOf(activeThemeId) }
            var opacity by remember { mutableIntStateOf(overlayOpacityPct.coerceIn(5, 80)) }
            AlertDialogContent(
                title = { Text(stringResource(R.string.beautify_theme_store_title)) },
                text = {
                    DefaultColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            stringResource(R.string.beautify_theme_store_intro),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        builtinThemes.forEach { theme ->
                            ThemeRow(
                                theme = theme,
                                active = currentId == theme.id,
                                onApply = {
                                    if (applyTheme(theme)) {
                                        currentId = theme.id
                                        showToast(
                                            context,
                                            context.getString(R.string.beautify_theme_store_applied),
                                        )
                                    } else {
                                        showToast(
                                            context,
                                            context.getString(R.string.beautify_theme_store_failed),
                                        )
                                    }
                                },
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.beautify_theme_store_opacity, opacity),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Slider(
                                value = opacity.toFloat(),
                                onValueChange = {
                                    opacity = it.toInt().coerceIn(5, 80)
                                    overlayOpacityPct = opacity
                                    if (currentId.isNotEmpty()) {
                                        globalBgOpacity = opacity / 100f
                                    }
                                },
                                valueRange = 5f..80f,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row {
                            TextButton(onClick = {
                                if (restoreDefault()) {
                                    currentId = ""
                                    showToast(
                                        context,
                                        context.getString(R.string.beautify_theme_store_restored),
                                    )
                                }
                            }) { Text(stringResource(R.string.beautify_theme_store_restore)) }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) }
                },
            )
        }
    }

    @Composable
    private fun ThemeRow(theme: StoreTheme, active: Boolean, onApply: () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(ComposeColor(theme.topColor), ComposeColor(theme.bottomColor)),
                        ),
                    ),
            )
            Text(
                text = theme.name + if (active) {
                    "（${stringResource(R.string.beautify_theme_store_in_use)}）"
                } else {
                    ""
                },
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
            Button(onClick = onApply) {
                Text(
                    stringResource(
                        if (active) {
                            R.string.beautify_theme_store_applied_button
                        } else {
                            R.string.beautify_theme_store_apply
                        },
                    ),
                )
            }
        }
    }
}
