package com.leapcontrol.app.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.leapcontrol.app.AppUpdateInfo
import com.leapcontrol.app.PERSONAL_EDITION
import com.leapcontrol.app.R
import com.leapcontrol.app.UpdateCheckResult
import com.leapcontrol.app.VehicleModels
import kotlinx.coroutines.launch

/** 入口卡片之间的间距：整页要在尽量少滚动的前提下看完，12dp 收到 8dp。 */
private val ITEM_GAP = 8.dp

/**
 * 页脚联系方式（2026-12-06 用户要求）。
 *
 * 完整版与公开版**都显示**，所以它不带任何 `PERSONAL_EDITION` 分支 ——
 * 两版共用一句文案，改这里两版一起变。
 */
private const val AUTHOR_CONTACT: String = "作者QQ：1152428830，一起交流学习"

/**
 * 「我的」页面：入口列表 —— 设置 / 个性化 / 玩法说明 / 关于，
 * 其中「关于」内嵌「免责声明」「隐私条款」两个子入口，其余项都下沉到各自的二级页；
 * 页面顶部是头像（可换内置卡通头像或相册照片），底部是使用范围与传播禁止声明。
 * 退出登录在车名卡右侧。
 *
 * 2026-11-09 按用户要求下线三类入口：开源协议与致谢、意见反馈、检查更新。
 * 前两者由 [SHOW_EXTERNAL_ENTRIES] 控制，后者由 [SHOW_UPDATE_CHECK] 控制，
 * 代码与路由都保留，改回 true 即恢复。
 */
@Composable
fun ProfileScreen(
    runtime: AppRuntime,
    onLogout: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // ---- 头像 ----
    // 偏好里只存「选了哪个」，自定义照片是文件；两者分开读，删照片不影响选择记录
    var avatarRaw by remember { mutableStateOf(runtime.avatarChoiceRaw()) }
    // 先吃运行时缓存：切 Tab 回来时第一帧就能显示自定义照片，不会闪一下内置头像
    var customBitmap by remember { mutableStateOf(runtime.cachedCustomAvatar()) }
    var showAvatarPicker by remember { mutableStateOf(false) }
    // 账号 / 车架号详情：从头像卡点开（2026-11-20 用户要求把常驻的账号卡收进去）
    var showAccountDetail by remember { mutableStateOf(false) }

    // ---- 检查更新（从「关于」页上移到本页）----
    // 自动检查的结果来自 AppRuntime；这里只管「用户手动点了一次」的中间态与弹窗。
    val updateInfo by runtime.updateInfo.collectAsState()
    var checkingUpdate by remember { mutableStateOf(false) }
    // 上一次手动检查是否「失败」（网络 / 接口异常），与「已是最新」分开反馈
    var checkFailed by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    // 更新包下载状态：私有仓库必须带令牌在 App 内下载
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    var updateDownloadError by remember { mutableStateOf<String?>(null) }
    // 最小化到悬浮条：只收起弹窗，下载协程在本页继续跑、进度仍能看到。
    // 2026-11-10 之前这里的「—」是个空实现（UpdateDialog 的默认参数就是 `{}`），
    // 用户点了完全没反应；现在显式接上，且 onMinimize 不再有默认值。
    var updateMinimized by remember { mutableStateOf(false) }
    // 更新频率弹层：入口是「检查更新」那一行右侧的小按钮（原来在设置里，太深了）
    var showUpdateMode by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (AvatarStore.exists(context)) {
            customBitmap = runtime.customAvatar()
        }
    }

    // 系统相册选择器（Android 13+ 走照片选择器，低版本回落到文件选择，都不需要读存储权限）
    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = AvatarStore.import(context, uri)
            if (ok) {
                customBitmap = runtime.reloadCustomAvatar()
                avatarRaw = AvatarChoice.CUSTOM_RAW
                runtime.setAvatarChoiceRaw(avatarRaw)
                showAvatarPicker = false
            } else {
                Toast.makeText(context, "这张图读不出来，换一张试试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    MaterialTheme(
        colorScheme = if (LocalAppColors.current.isDark) {
            androidx.compose.material3.darkColorScheme(primary = LocalAppColors.current.accent)
        } else {
            androidx.compose.material3.lightColorScheme(primary = LocalAppColors.current.accent)
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
        ) {
            Spacer(Modifier.height(14.dp))
            Text(
                "我的",
                color = LocalAppColors.current.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(14.dp))

            // 车辆 / 账号信息
            // 整页的诉求是「一屏看完」，所以这张卡的内边距 / 头像都比别处紧一档
            // （设置页的 SettingsCard 仍是 16dp，那边条目少、留白本来就够）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(LocalAppColors.current.panelBg)
                    // 整卡可点：登录账号与完整车架号收进详情弹窗（2026-11-20 用户要求）
                    .clickable { showAccountDetail = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatar(
                    choice = AvatarChoice.decode(avatarRaw),
                    customBitmap = customBitmap,
                    size = 42.dp,
                    onClick = { showAvatarPicker = true },
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        runtime.displayName(),
                        color = LocalAppColors.current.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    // 接口下发的是项目代号（Lafa5 是 B05），直接摆出来车主不认识
                    val rawModel = runtime.vehicleModel()
                    val model = if (rawModel.isBlank()) "" else VehicleModels.displayName(rawModel)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = listOfNotNull(
                                model.takeIf { it.isNotBlank() },
                                runtime.session.selectedVin.takeLast(6).takeIf { it.isNotBlank() }
                                    ?.let { "VIN $it" },
                            ).joinToString(" · ").ifEmpty { "暂无车辆信息" },
                            color = LocalAppColors.current.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(2.dp))
                        // 一个很轻的箭头：告诉用户这张卡还能点开看账号与完整车架号
                        Icon(
                            Icons.Filled.KeyboardArrowRight,
                            contentDescription = "查看账号与车架号",
                            tint = LocalAppColors.current.textSecondary.copy(alpha = 0.65f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                // 退出登录：放在车名容器右侧
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(LocalAppColors.current.chipBg)
                        .clickable { scope.launch { runtime.logout(); onLogout() } }
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Logout,
                            null,
                            tint = Color(0xFFFF6B6B),
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("退出登录", color = Color(0xFFFF6B6B), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ---- 入口 ----
            ProfileItem(
                R.drawable.ic_settings,
                "设置",
                "控车密码、高德 Key、磁贴与车模",
            ) { onOpenPage(SettingsPage.SETTINGS) }
            Spacer(Modifier.height(ITEM_GAP))
            ProfileItem(
                R.drawable.ic_skin,
                "个性化",
                "外观模式、四季主题与动态背景",
            ) { onOpenPage(SettingsPage.PERSONALIZATION) }
            Spacer(Modifier.height(ITEM_GAP))
            // 玩法说明：首页右上角那个手柄图标能进，这里也留一个常驻入口 ——
            // 首页图标可以在个性化里关掉，关掉之后「怎么用」就没有别的入口了。
            ProfileItem(
                R.drawable.ic_playbook,
                "玩法说明",
                "车模、主题、快捷控车，一页看完",
            ) { onOpenPage(SettingsPage.PLAYBOOK) }
            Spacer(Modifier.height(ITEM_GAP))
            // ---- 对外入口（两种版本口径不同）----
            //
            // 完整版：这两项都隐藏（SHOW_EXTERNAL_ENTRIES=false），只在小圈子里用，
            // 不把用户往 GitHub / 打赏页引。
            // 公开版（[PERSONAL_EDITION]）：两项都要出现 —— 它是公开项目，
            // 用户有权知道代码从哪来、原作者是谁，也有个正常的支持渠道（2026-11-15 用户要求）。
            if (PERSONAL_EDITION) {
                ProfileItem(
                    R.drawable.ic_support,
                    "支持作者",
                    "零控完全免费，欢迎请作者喝杯咖啡",
                ) { onOpenPage(SettingsPage.SUPPORT) }
                Spacer(Modifier.height(ITEM_GAP))
            }
            if (SHOW_EXTERNAL_ENTRIES || PERSONAL_EDITION) {
                ProfileItem(
                    R.drawable.ic_opensource,
                    "开源协议与致谢",
                    "基于开源项目二次开发，感谢原作者",
                ) { onOpenPage(SettingsPage.OPEN_SOURCE) }
                Spacer(Modifier.height(ITEM_GAP))
            }

            // 检查更新：入口开关见 SHOW_UPDATE_CHECK（当前启用）。
            // 点击即查一次最新 Release，查到新版本直接弹下载弹窗。
            // 仓库是私有仓库，走 api.github.com 时带内置只读令牌（见 GitHubUpdate）。
            // 右侧那颗「设置更新频率」原来是「设置 → 版本更新」里的一张卡：
            // 用户嫌更新太频繁时，人正看着这一行，让他在设置里翻三层找开关说不过去。
            if (SHOW_UPDATE_CHECK) {
                ProfileItem(
                    R.drawable.ic_system_update,
                    "检查更新",
                    desc = when {
                        checkingUpdate -> "正在检查…"
                        checkFailed -> "检查失败，点此重试"
                        // 副标题一律单行、右侧还要让出「设置更新频率」的位置，
                        // 所以这里刻意写短：完整版本号只在「已是最新」时出现
                        updateInfo != null -> "可更新到 v${updateInfo?.version}"
                        else -> "已是最新 v${runtime.currentVersion()}"
                    },
                    showDot = updateInfo != null,
                    trailing = {
                        // 副操作：只换检测频率，不打断这一行的「手动检查」语义。
                        // 自带 clickable，点它不会穿透去触发整行的检查更新。
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(LocalAppColors.current.chipBg)
                                .clickable { showUpdateMode = true }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(
                                "设置更新频率",
                                color = LocalAppColors.current.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    },
                ) {
                    if (!checkingUpdate) {
                        scope.launch {
                            checkingUpdate = true
                            checkFailed = false
                            val result = runCatching { runtime.checkForUpdate() }.getOrNull()
                            checkingUpdate = false
                            when (result) {
                                is UpdateCheckResult.Newer -> {
                                    pendingUpdate = result.info
                                    updateDownloadError = null
                                    updateProgress = null
                                }
                                UpdateCheckResult.UpToDate -> Unit
                                else -> checkFailed = true
                            }
                        }
                    }
                }
                Spacer(Modifier.height(ITEM_GAP))
            }

            // 意见反馈：紧贴「关于」上方，点击交给系统浏览器
            // （问卷要登录第三方账号，内置 WebView 拿不到系统账号）。
            // 2026-11-09 按用户要求隐藏：入口由 SHOW_EXTERNAL_ENTRIES 统一控制，代码保留。
            if (SHOW_EXTERNAL_ENTRIES) {
                ProfileItem(
                    R.drawable.ic_feedback,
                    "意见反馈",
                    "两分钟问卷，说说哪里不顺手或还缺什么",
                ) {
                    if (!runtime.openExternal(FEEDBACK_URL)) {
                        Toast.makeText(context, "没有找到可用的浏览器", Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(ITEM_GAP))
            }

            // 关于放最底部：内嵌「免责声明」「隐私条款」入口
            ProfileItem(
                R.drawable.ic_info,
                "关于",
                "版本信息、免责声明与隐私条款",
            ) { onOpenPage(SettingsPage.ABOUT) }

            // 页脚：使用范围声明。
            // 2026-11-09 的折腾史：先是主题色强调卡（太抢视野）→ 改成页脚灰字（删了标题又居中，
            // 用户嫌丑）→ 现在做成与上面七条入口**同一款小卡片**，样式见 UsageNoticeCard。
            // 间距用 ITEM_GAP 而不是 14dp：它现在也是一张卡，节奏要跟上面那串保持一致。
            // 公开版（[PERSONAL_EDITION]）整张卡不显示（用户 2026-11-15 要求去掉）。
            if (!PERSONAL_EDITION) {
                Spacer(Modifier.height(ITEM_GAP))
                UsageNoticeCard()
            }

            // 页脚：作者联系方式。
            // 做成一行居中浅灰署名而不是第 N 张入口卡 —— 它不可点，套卡片会被当成入口，
            // 也会跟上面「使用范围」那张卡抢视觉重心。留白比卡片间距大一档（18dp），
            // 让它明显落在页面末尾而不是接着长出来的列表项。
            Spacer(Modifier.height(18.dp))
            Text(
                text = AUTHOR_CONTACT,
                modifier = Modifier.fillMaxWidth(),
                color = LocalAppColors.current.textSecondary.copy(alpha = 0.75f),
                fontSize = 11.sp,
                // 小字号必须显式给行高，窄屏折行时才不会挤成一坨
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(10.dp))

            if (showAccountDetail) {
                AccountDetailDialog(
                    // 手机号仍然脱敏：这张弹窗一样会被截图发给别人
                    account = AccountDisplay.reveal(
                        AccountDisplay.maskPhone(runtime.session.phone),
                        placeholder = "未取到账号",
                    ),
                    vin = AccountDisplay.reveal(
                        AccountDisplay.normalizeVin(runtime.session.selectedVin),
                        placeholder = "未选择车辆",
                    ),
                    onDismiss = { showAccountDetail = false },
                )
            }

            if (showAvatarPicker) {
                AvatarPickerDialog(
                    current = AvatarChoice.decode(avatarRaw),
                    customBitmap = customBitmap,
                    onPickPreset = { index ->
                        avatarRaw = AvatarChoice.preset(index)
                        runtime.setAvatarChoiceRaw(avatarRaw)
                        showAvatarPicker = false
                    },
                    onPickCustom = {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onClearCustom = {
                        runtime.clearCustomAvatar()
                        customBitmap = null
                        avatarRaw = AvatarChoice.DEFAULT_RAW
                        runtime.setAvatarChoiceRaw(avatarRaw)
                    },
                    onDismiss = { showAvatarPicker = false },
                )
            }
        }

        // ---- 版本更新弹窗（手动「检查更新」触发）----
        // 必须放在 Column 外面：UpdateDialog 是 fillMaxSize 的全屏遮罩，
        // 塞进可滚动 Column 里会被垂直无界约束压成零高。
        if (pendingUpdate != null && !updateMinimized) {
            UpdateDialog(
                info = pendingUpdate!!,
                currentVersion = runtime.currentVersion(),
                downloading = updateDownloading,
                progress = updateProgress,
                downloadError = updateDownloadError,
                onMinimize = { updateMinimized = true },
                onOpenDownload = {
                    val info = pendingUpdate
                    if (info != null && !updateDownloading) {
                        updateDownloading = true
                        updateProgress = null
                        updateDownloadError = null
                        scope.launch {
                            val result = runtime.downloadUpdate(info) { p ->
                                updateProgress = p.fraction
                            }
                            updateDownloading = false
                            result.fold(
                                onSuccess = { file ->
                                    if (runtime.installUpdate(file)) {
                                        updateMinimized = false
                                        pendingUpdate = null
                                    } else {
                                        updateDownloadError =
                                            "安装包已下载，但需要先在系统里允许「安装未知应用」，授权后回来再点一次"
                                    }
                                },
                                onFailure = { e ->
                                    updateDownloadError = "下载失败：${UserMessage.of(e, "网络异常")}"
                                },
                            )
                        }
                    }
                },
                onDismiss = {
                    updateMinimized = false
                    pendingUpdate = null
                },
                onNeverAgain = {
                    runtime.setDismissedVersion(pendingUpdate!!.version)
                    updateMinimized = false
                    pendingUpdate = null
                },
            )
        }

        // ---- 最小化后的更新悬浮条：贴在本页底部，点了恢复完整弹窗 ----
        // 本页在 Scaffold 内容区里，底部 Dock 不占这里的高度，所以避让只需 18dp。
        val miniInfo = pendingUpdate
        if (updateMinimized && miniInfo != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                UpdateMiniBar(
                    version = miniInfo.version,
                    downloading = updateDownloading,
                    progress = updateProgress,
                    error = updateDownloadError,
                    onExpand = { updateMinimized = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 22.dp, end = 22.dp, bottom = 18.dp),
                )
            }
        }

        // ---- 更新频率弹层（「检查更新」那行右侧的小按钮触发）----
        if (showUpdateMode) {
            UpdateCheckModeDialog(
                runtime = runtime,
                onDismiss = { showUpdateMode = false },
                onPicked = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
            )
        }
    }
}

/**
 * 「账号与车辆」详情弹窗。
 *
 * 这两行原来常驻成一张卡挂在头像卡下面；2026-11-20 用户要求收进头像卡、点一下才看。
 * 平时的确只看一眼，但报故障 / 找客服要念完整车架号，所以入口必须留着 ——
 * 车名下面那行末尾的小箭头就是入口的提示。
 *
 * 手机号保持脱敏：这张弹窗同样会被截图发出去。
 */
@Composable
private fun AccountDetailDialog(
    account: String,
    vin: String,
    onDismiss: () -> Unit,
) {
    val C = LocalAppColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = C.dialogBg,
                shadowElevation = 20.dp,
                // 卡片自身吃掉点击，避免穿透到遮罩把弹窗关掉
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .clickable(onClick = {}),
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "账号与车辆",
                                color = C.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "找客服或报故障时，把车架号整串念给对面",
                                color = C.textSecondary,
                                fontSize = 11.5.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(C.chipBg)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "关闭",
                                tint = C.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(C.chipBg)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        AccountInfoRow(label = "登录账号", value = account)
                        Spacer(Modifier.height(9.dp))
                        AccountInfoRow(label = "车架号", value = vin, monospace = true)
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(C.accent)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "知道了",
                            color = readableOn(C.accent),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 账号卡里的一行：左侧标签固定宽度、右侧值单行省略。
 *
 * 标签宽度写死 58dp 是为了让「登录账号」「车架号」两行的值左缘对齐 ——
 * 这两行本来就是一张对照表，值参差不齐会显得整卡很乱。
 */
@Composable
private fun AccountInfoRow(
    label: String,
    value: String,
    /** 车架号用等宽字体：17 位字母数字混排，等宽后面 6 位更容易逐位核对。 */
    monospace: Boolean = false,
) {
    val C = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = C.textSecondary,
            fontSize = 11.5.sp,
            modifier = Modifier.width(58.dp),
        )
        Text(
            value,
            color = C.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (monospace) FontFamily.Monospace else null,
            letterSpacing = if (monospace) 0.2.sp else 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ProfileItem(
    iconRes: Int,
    title: String,
    desc: String,
    /** 标题后跟一个小红点：表示这项有「待处理」的内容（目前只有检查更新用）。 */
    showDot: Boolean = false,
    /**
     * 行尾的副操作（在箭头左侧）。自带点击，**不会**冒泡成整行点击 ——
     * 目前只有「检查更新」用它挂「设置更新频率」。
     */
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val C = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 圆角 16 → 14、内边距 14 → 10：整页七条入口，光这一项就能省下五十多 dp，
            // 才不会把「关于」和页脚挤到屏幕外
            .clip(RoundedCornerShape(14.dp))
            .background(C.panelBg, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(iconRes),
            null,
            tint = C.textPrimary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = C.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                if (showDot) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(Color(0xFFFF3B30), CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            // 副标题一律单行：换行会让这一条变成三行高，整页高度立刻失控
            Text(
                desc,
                color = C.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        // 副操作占的是「副标题右侧、箭头左侧」那块空位：竖向上与整行居中，
        // 不额外撑高这一条（整页七条要在一屏里放下）
        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            null,
            tint = C.textSecondary,
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * 「我的」页顶部头像。
 *
 * 内置头像是自带色底的圆形 WebP，直接铺满就行；自定义照片先被 [AvatarStore]
 * 中心裁成正方形存下来，这里再用 `ContentScale.Crop` 兜一层，任何比例都不变形。
 *
 * 右下角那枚小相机是唯一的功能提示——没有它，用户不会知道头像能点。
 * 尺寸压到 [size] 的 30%，压在圆弧内圈，不额外描边（全 App 只有选中态才描边）。
 */
@Composable
private fun ProfileAvatar(
    choice: AvatarChoice,
    customBitmap: Bitmap?,
    size: Dp,
    onClick: () -> Unit,
) {
    val C = LocalAppColors.current
    val custom = (choice as? AvatarChoice.Custom)?.let { customBitmap }

    // 外层方形、内层圆形：角标挂在方形层的右下角，才不会被圆弧切掉一角
    Box(modifier = Modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (custom != null) {
                Image(
                    bitmap = custom.asImageBitmap(),
                    contentDescription = "头像，点击更换",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // 自定义照片可能被清掉（清缓存、换机恢复）：回落到内置头像，不能留一块空白
                val index = (choice as? AvatarChoice.Preset)?.index ?: AvatarCatalog.DEFAULT_INDEX
                Image(
                    painter = painterResource(AvatarCatalog.drawableAt(index)),
                    contentDescription = "头像，点击更换",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // 唯一的「可点」提示。用 chipBg 而不是卡片底色：浅色主题下白底白圆会看不出来，
        // 只剩一个悬空的灰色相机，看着像头像被挖了个缺口
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(size * 0.30f)
                .clip(CircleShape)
                .background(C.chipBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.PhotoCamera,
                contentDescription = null,
                tint = C.textSecondary,
                modifier = Modifier.size(size * 0.17f),
            )
        }
    }
}
