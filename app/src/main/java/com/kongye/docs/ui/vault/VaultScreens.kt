package com.kongye.docs.ui.vault

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kongye.docs.data.CloudSync
import com.kongye.docs.data.BackupJobService
import com.kongye.docs.ui.components.NoticeDialog
import com.kongye.docs.data.Settings
import com.kongye.docs.data.Totp
import com.kongye.docs.data.VaultEntry
import com.kongye.docs.data.VaultField
import com.kongye.docs.data.VaultPasswords
import com.kongye.docs.data.VaultStore
import com.kongye.docs.data.VaultType
import com.kongye.docs.ui.AppState
import com.kongye.docs.ui.Screen
import com.kongye.docs.ui.components.ActionSheet
import com.kongye.docs.ui.components.BottomSheet
import com.kongye.docs.ui.components.ConfirmDialog
import com.kongye.docs.ui.components.EmptyState
import com.kongye.docs.ui.components.HLine
import com.kongye.docs.ui.components.IconBtn
import com.kongye.docs.ui.components.KongyeIcons
import com.kongye.docs.ui.components.PinnedMark
import com.kongye.docs.ui.components.SectionLabel
import com.kongye.docs.ui.components.SheetAction
import com.kongye.docs.ui.components.Toast
import com.kongye.docs.ui.components.TopBar
import com.kongye.docs.ui.screens.ChoiceSheet
import com.kongye.docs.ui.screens.SettingRow
import com.kongye.docs.ui.screens.SettingsGroup
import com.kongye.docs.ui.screens.SettingsTitle
import com.kongye.docs.ui.theme.Kongye
import com.kongye.docs.ui.theme.LocalKongyeLayout
import com.kongye.docs.util.Share
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 每秒更新一次的当前时间（对齐到整秒），用来刷新验证码和倒计时 */
@Composable
private fun ticker(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000)
        }
    }
    return now
}

/** 验证码分组显示：6 位 123 456，8 位 1234 5678 */
private fun grouped(code: String) = if (code.length >= 6) code.substring(0, code.length / 2) + " " + code.substring(code.length / 2) else code

private fun codeOrNull(entry: VaultEntry, now: Long) = runCatching { Totp.code(entry, now) }.getOrNull()

/** 搜索中收藏的在前，其余按名称；沿用既有字段保持数据兼容。 */
private fun ordered(list: List<VaultEntry>) = list.filter { it.pinned }.sortedByDescending { it.pinnedAt } + list.filterNot { it.pinned }.sortedBy { it.name.lowercase() }

/** 长按 → 复制全部字段：每行“字段名：内容”，含密码和隐藏内容，标记为敏感 */
private fun copyAll(context: Context, e: VaultEntry) {
    val lines = buildList {
        add("名称" to e.name)
        add(e.accountLabel to e.account)
        add(e.passwordLabel to e.password)
        if (e.type == VaultType.OTP) add("密钥" to e.secret)
        e.fields.forEach { add(it.label to it.value) }
    }.filter { it.second.isNotBlank() }
    Share.copySecret(context, e.name, lines.joinToString("\n") { (k, v) -> "$k：$v" })
    Toast.done("已复制全部字段")
}

/** 一条的交互：点一下的字段详情、长按 / ⋮ 的菜单、删除确认；列表和搜索结果共用 */
private class VaultSheets {
    var menuFor by mutableStateOf<VaultEntry?>(null)
    var detailFor by mutableStateOf<String?>(null)
    var deleting by mutableStateOf<VaultEntry?>(null)
}

// ---------------- 密码空间（文件页里和“我的桌面”同级） ----------------

@Composable
fun VaultPage() {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { AppState.vaultIndexDragging=false } }
    val context=LocalContext.current
    val entries by VaultStore.entries.collectAsState()
    val problem by VaultStore.problem.collectAsState()
    val settings by Settings.state.collectAsState()
    val sheets = remember { VaultSheets() }
    val sort=VaultSort.read(settings.vaultSortMode)
    val descending=settings.vaultSortDescending ?: (sort!=VaultSort.ALPHABET)
    var sorting by remember { mutableStateOf(false) }
    val categories=listOf("收藏","动态密码","普通密码")
    val pager=rememberPagerState(initialPage=2) { categories.size }
    val scope=rememberCoroutineScope()
    val sync by com.kongye.docs.data.CloudSync.status.collectAsState()
    val categoryCount=entries.count { when(pager.targetPage) {
        0 -> it.pinned
        1 -> !it.pinned && it.type==VaultType.OTP
        else -> !it.pinned && it.type==VaultType.PASSWORD
    } }
    val now = if (entries.any { it.type == VaultType.OTP }) ticker() else 0L

    Column(Modifier.fillMaxSize()) {
        // 读取出错时才显示的一行红字
        if (problem.isNotEmpty()) Text(problem, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), fontSize = 12.sp, color = Kongye.Danger)
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            categories.forEachIndexed { index,label ->
                Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp))
                    .background(if(pager.targetPage==index) Kongye.PrimarySoft else Kongye.Field)
                    .clickable { scope.launch { pager.animateScrollToPage(index) } }.semantics { selected=pager.targetPage==index }
                    .padding(horizontal=14.dp),contentAlignment=Alignment.Center) {
                    Text(label,fontSize=13.sp,color=if(pager.targetPage==index) Kongye.Primary else Kongye.Text2)
                }
            }
        }
        if(settings.backup.vaultPassword.isEmpty()) {
            Row(Modifier.padding(horizontal=16.dp,vertical=4.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(Kongye.Field).clickable { AppState.push(Screen.VaultSettings) }
                .padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("尚未设置密码备份",Modifier.weight(1f),fontSize=13.sp,color=Kongye.Text2)
                Text("去设置",fontSize=13.sp,color=Kongye.Link)
                Icon(KongyeIcons.ChevronRight,null,Modifier.padding(start=3.dp).size(15.dp),tint=Kongye.Link)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("共 $categoryCount 个${if(pager.targetPage==1) "动态密码" else "密码"}",fontSize=12.sp,color=Kongye.Sub)
            Spacer(Modifier.weight(1f))
            if(settings.backup.cloudSync) Text(if(sync.conflicts.isNotEmpty()) "${sync.conflicts.size} 项同步冲突" else sync.message.ifEmpty { "同步" },
                Modifier.widthIn(max=110.dp).padding(end=12.dp).clickable { if(sync.conflicts.isNotEmpty()) com.kongye.docs.ui.screens.SyncUi.conflicts=true else com.kongye.docs.data.CloudSync.request(context) },fontSize=12.sp,color=Kongye.Link,maxLines=1,overflow=TextOverflow.Ellipsis)
            Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable { sorting=true }
                .semantics { contentDescription="密码排序：${sort.label}" }.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(if(descending) KongyeIcons.ArrowDown else KongyeIcons.ArrowUp,sort.direction(descending),Modifier.padding(end=4.dp).size(14.dp),tint=Kongye.Text2)
                Text(sort.label,fontSize=12.sp,color=Kongye.Text2)
                Icon(KongyeIcons.ChevronDown,null,Modifier.padding(start=3.dp).size(14.dp),tint=Kongye.Text3)
            }
        }
        HorizontalPager(pager,Modifier.fillMaxSize(),userScrollEnabled=!AppState.vaultIndexDragging) { page ->
            val filtered=remember(entries,page) { entries.filter { when(page) {
                0 -> it.pinned
                1 -> !it.pinned && it.type==VaultType.OTP
                else -> !it.pinned && it.type==VaultType.PASSWORD
            } } }
            val groups=remember(filtered) { filtered.groupBy { VaultAlphabet.key(it.name) } }
            val ordered=VaultAlphabet.letters.filter { it in groups }.let { if(descending) it.reversed() else it }
            val offsets=remember(filtered,descending) { var offset=0; ordered.associateWith { key -> val result=offset; offset+=1+groups.getValue(key).size; result } }
            val listState=androidx.compose.foundation.lazy.rememberLazyListState()
            val sorted=remember(filtered,sort,descending) { sort.order(filtered,descending) }
            LaunchedEffect(sort,descending) { listState.scrollToItem(0) }
            if(filtered.isEmpty()) {
                EmptyState(if(entries.isEmpty()) "密码空间是空的" else "暂无${categories[page]}",if(page==0) "长按密码条目可添加收藏" else "点击右下角 + 添加动态密码或密码")
            } else {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.fillMaxSize().padding(end=if(sort==VaultSort.ALPHABET) 44.dp else 0.dp),state=listState,contentPadding=PaddingValues(bottom=96.dp)) {
                        if(sort==VaultSort.ALPHABET) ordered.forEach { key ->
                            item(key="letter-$key") { SectionLabel(key) }
                            items(sorted.filter { VaultAlphabet.key(it.name)==key },key={it.id}) { e -> VaultEntryRow(e,now,sheets) }
                        } else items(sorted,key={it.id}) { e -> VaultEntryRow(e,now,sheets) }
                    }
                    if(sort==VaultSort.ALPHABET) Box(Modifier.align(Alignment.CenterEnd)) {
                        VaultIndexBar(groups.keys,{ AppState.vaultIndexDragging=it },descending=descending) { letter -> offsets[letter]?.let { index -> scope.launch { listState.scrollToItem(index) } } }
                    }
                }
            }
        }
    }

    VaultEntrySheets(sheets)
    if(sorting) BottomSheet({ sorting=false }) { dismiss ->
        Text("排序方式",Modifier.padding(start=20.dp,top=18.dp,bottom=8.dp),fontSize=17.sp,fontWeight=FontWeight.Medium,color=Kongye.Ink)
        VaultSort.entries.forEachIndexed { index,option ->
            Row(Modifier.fillMaxWidth().clickable { dismiss {
                Settings.update { it.copy(vaultSortMode=option.name,vaultSortDescending=if(option==sort) !descending else option!=VaultSort.ALPHABET) }; sorting=false
            } }.semantics { contentDescription="排序选项：${option.label}" }
                .padding(start=14.dp,end=20.dp,top=14.dp,bottom=14.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.width(30.dp),contentAlignment=Alignment.CenterStart) {
                    if(option==sort) Icon(if(descending) KongyeIcons.ArrowDown else KongyeIcons.ArrowUp,"排序方向：${sort.direction(descending)}",Modifier.size(19.dp),tint=Kongye.Ink2)
                }
                Text(option.label,Modifier.weight(1f),fontSize=15.sp,color=Kongye.Ink)
                Text(option.direction(if(option==sort) descending else option!=VaultSort.ALPHABET),fontSize=12.sp,color=Kongye.Text3)
                Box(Modifier.padding(start=12.dp).size(20.dp),contentAlignment=Alignment.Center) {
                    if(option==sort) Icon(KongyeIcons.Check,"当前排序",Modifier.size(19.dp),tint=Kongye.Primary)
                }
            }
            if(index<VaultSort.entries.lastIndex) HLine(Modifier.padding(horizontal=20.dp),color=Kongye.Divider)
        }
        Spacer(Modifier.navigationBarsPadding().height(8.dp))
    }
    if (AppState.vaultAdd) ActionSheet(
        onDismiss = { AppState.vaultAdd = false },
        actions = listOf(
            SheetAction(KongyeIcons.Shield, "添加动态密码") { AppState.push(Screen.VaultEdit(null, VaultType.OTP)) },
            SheetAction(KongyeIcons.Key, "添加密码") { AppState.push(Screen.VaultEdit(null, VaultType.PASSWORD)) },
        ),
    )
}

/** 密码空间原来的备份、填充入口统一放到「我的」。 */
@Composable
fun VaultSettingsScreen() {
    val entries by VaultStore.entries.collectAsState()
    Column(Modifier.fillMaxSize().background(Kongye.Band)) {
        TopBar(title="密码空间",onBack={AppState.pop()},divider=true)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top=12.dp)) {
            SettingsGroup {
                Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min=52.dp)
                        .semantics(mergeDescendants=true) { contentDescription="共 ${entries.size} 个密码" },verticalAlignment=Alignment.CenterVertically) {
                        Text("密码总数",Modifier.weight(1f),fontSize=16.sp,color=Kongye.Ink)
                        Text(entries.size.toString(),fontSize=17.sp,fontWeight=FontWeight.Medium,color=Kongye.Ink)
                    }
                    HLine(color=Kongye.Divider)
                    Row(Modifier.fillMaxWidth().padding(vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        listOf("收藏" to entries.count { it.pinned },
                            "动态密码" to entries.count { !it.pinned && it.type==VaultType.OTP },
                            "普通密码" to entries.count { !it.pinned && it.type==VaultType.PASSWORD }).forEach { (label,count) ->
                            Row(Modifier.weight(1f).semantics(mergeDescendants=true) { contentDescription="$label：$count 个" },
                                horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text(label,fontSize=13.sp,color=Kongye.Sub)
                                Text(count.toString(),fontSize=13.sp,fontWeight=FontWeight.Medium,color=Kongye.Ink)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SettingsGroup { VaultSettingsRows() }
        }
    }
}

@Composable
private fun VaultSettingsRows() {
    val settings by Settings.state.collectAsState()
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val hasPassword=settings.backup.vaultPassword.isNotEmpty()
    var changing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var settingPassword by remember { mutableStateOf(false) }
    var backupMenu by remember { mutableStateOf(false) }
    var stopBackup by remember { mutableStateOf(false) }
    com.kongye.docs.ui.screens.SettingRow("密码备份",if(changing) "正在更改…" else if(hasPassword) "已开启" else "未设置") {
        if(changing) return@SettingRow
        if(hasPassword) backupMenu=true else settingPassword=true
    }
    com.kongye.docs.ui.screens.SettingRow("密码填充",if(settings.vaultFill) "已开启" else "已关闭",last=true) { AppState.push(Screen.VaultFill) }
    if (settingPassword) VaultPasswordDialog(if (hasPassword) "修改备份密码" else "设置备份密码", onDismiss = { settingPassword = false }) { pw ->
        settingPassword = false
        val expected=settings.backup
        changing=true
        scope.launch {
            try {
                CloudSync.changePassword(context,expected,pw)
                if(expected.cloudSync) CloudSync.request(context)
                Toast.done(if(expected.cloudSync) "已完成变更，请在其他设备设置相同密码" else "备份密码已保存")
            } catch(e: Exception) {
                problem=e.message ?: "请检查网络后重试"
            } finally { changing=false }
        }
    }
    problem?.let { NoticeDialog("备份密码变更未完成",it) { problem=null } }
    if (backupMenu) ActionSheet(
        onDismiss = { backupMenu = false },
        actions = listOf(
            SheetAction(KongyeIcons.Edit, "修改备份密码") { settingPassword = true },
            SheetAction(KongyeIcons.Close, "不再备份密码空间", danger = true) { stopBackup = true },
        ),
    )
    if (stopBackup) ConfirmDialog(
        "不再备份密码空间", "今后的本地和云端备份不再包含密码空间。已有备份不受影响。" +
            if(settings.backup.cloudSync) "密码和文档的多设备同步也会关闭。恢复同步时请使用原备份密码。" else "",
        "确定", danger = true, onDismiss = { stopBackup = false },
    ) {
        stopBackup = false
        val wasSyncing=settings.backup.cloudSync
        Settings.updateBackup { it.copy(vaultPassword = "",cloudSync=false) }
        BackupJobService.schedule(context)
        Toast.done(if(wasSyncing) "已关闭密码空间备份和多设备同步" else "已关闭密码空间备份")
    }
}

/** 列表里的一条：点一下查看全部字段（再点某一项复制），长按打开菜单（收藏、编辑、复制全部字段、删除） */
@Composable
private fun VaultEntryRow(e: VaultEntry, now: Long, sheets: VaultSheets) {
    if (e.type == VaultType.OTP) {
        val code = codeOrNull(e, now)
        VaultRow(e, KongyeIcons.Shield, onClick = { sheets.detailFor = e.id }, onLongClick = { sheets.menuFor = e }) {
            if (code == null) Text("密钥无效", fontSize = 13.sp, color = Kongye.Danger)
            else {
                val left = Totp.remaining(e.period, now)
                val urgent = left <= 5
                Text(
                    grouped(code), fontSize = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp,
                    color = if (urgent) Kongye.Danger else Kongye.Primary,
                    modifier = Modifier.semantics { contentDescription = "验证码 $code" },
                )
                Spacer(Modifier.width(10.dp))
                Countdown(left, e.period, urgent)
            }
        }
    } else {
        VaultRow(e, KongyeIcons.Key, onClick = { sheets.detailFor = e.id }, onLongClick = { sheets.menuFor = e }) {}

    }
}

/** 一条：名称和账号、收藏标识；动态密码同时显示验证码。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultRow(
    e: VaultEntry,
    icon: ImageVector,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val layout = LocalKongyeLayout.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = layout.itemHeight).background(Kongye.Surface)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = layout.gutter, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Kongye.Field), contentAlignment = Alignment.Center) {
                Icon(if(e.pinned) KongyeIcons.StarFilled else icon, if(e.pinned) "已收藏" else null, Modifier.size(20.dp), tint = Kongye.Ink2)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name, Modifier.weight(1f, fill = false), fontSize = layout.rowText, color = Kongye.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (e.account.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(e.account, fontSize = 13.sp, color = Kongye.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing()
        }
        HLine(Modifier.padding(start = 70.dp), color = Kongye.Divider)
    }
}

/** 验证码剩余时间：一圈细环，最后 5 秒变红 */
@Composable
private fun Countdown(left: Int, period: Int, urgent: Boolean) {
    val track = Kongye.Line2
    val color = if (urgent) Kongye.Danger else Kongye.Primary
    Canvas(Modifier.size(18.dp).semantics { contentDescription = "还剩 $left 秒" }) {
        val w = 2.2.dp.toPx()
        drawCircle(track, radius = size.minDimension / 2 - w / 2, style = Stroke(w))
        drawArc(color, -90f, 360f * left / period, false, style = Stroke(w, cap = StrokeCap.Round),
            topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
            size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w))
    }
}

/** ⋮ 菜单、字段详情、删除确认。beforeEdit：从搜索里去编辑时先关掉搜索 */
@Composable
private fun VaultEntrySheets(sheets: VaultSheets, beforeEdit: () -> Unit = {}) {
    val context = LocalContext.current
    val entries by VaultStore.entries.collectAsState()
    fun edit(e: VaultEntry) { beforeEdit(); AppState.push(Screen.VaultEdit(e.id, e.type)) }
    // 长按：收藏、编辑、复制全部字段、删除
    sheets.menuFor?.let { e ->
        ActionSheet(
            onDismiss = { sheets.menuFor = null },
            actions = listOf(
                SheetAction(if (e.pinned) KongyeIcons.StarFilled else KongyeIcons.Star, if (e.pinned) "取消收藏" else "收藏") {
                    runCatching { VaultStore.togglePin(e.id) }
                        .onSuccess { Toast.done(if (e.pinned) "已取消收藏" else "已收藏") }
                        .onFailure { Toast.show(it.message ?: "操作失败") }
                },
                SheetAction(KongyeIcons.Edit, "编辑") { edit(e) },
                SheetAction(KongyeIcons.Copy, "复制全部字段") { copyAll(context, e) },
                SheetAction(KongyeIcons.Trash, "删除", danger = true) { sheets.deleting = e },
            ),
        )
    }
    sheets.detailFor?.let { id ->
        entries.firstOrNull { it.id == id }?.let { e -> VaultDetailSheet(e, onEdit = { edit(e) }) { sheets.detailFor = null } }
    }
    sheets.deleting?.let { e ->
        ConfirmDialog(
            "删除「${e.name}」", if (e.type == VaultType.OTP) "删除后这个账号的动态密码就看不到了，请确认已在网站上关闭或换绑两步验证。" else "删除后无法恢复。",
            "删除", danger = true, onDismiss = { sheets.deleting = null },
        ) {
            sheets.deleting = null
            runCatching { VaultStore.deleteIfUnchanged(e) }.onSuccess { Toast.done("删除成功") }.onFailure { Toast.show(it.message ?: "删除失败") }
        }
    }
}

/** 详情里的一行：label 字段名，value 复制的内容；masked 先显示圆点；sensitive 复制时标记为敏感 */
private class DetailLine(val label: String, val value: String, val masked: Boolean, val sensitive: Boolean, val display: String = value)

/** 点开一条：列出全部字段，点哪一项就复制哪一项 */
@Composable
internal fun VaultDetailSheet(e: VaultEntry, onEdit: () -> Unit, editable: Boolean = true, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val now = if (e.type == VaultType.OTP) ticker() else 0L
    val revealed = remember(e.id) { mutableStateMapOf<String, Boolean>() }
    var copiedField by remember(e.id) { mutableStateOf<String?>(null) }
    var copyCount by remember(e.id) { mutableIntStateOf(0) }
    LaunchedEffect(e.id, copyCount) {
        if (copiedField != null) {
            delay(2000)
            copiedField = null
        }
    }
    val lines = buildList {
        if (e.type == VaultType.OTP) codeOrNull(e, now)?.let { add(DetailLine("验证码", it, masked = false, sensitive = true, display = grouped(it))) }
        // 与编辑页同样的顺序：账号、密码、（动态密码的）密钥，然后是自定义字段
        add(DetailLine(e.accountLabel, e.account, masked = false, sensitive = false))
        add(DetailLine(e.passwordLabel, e.password, masked = true, sensitive = true))
        if (e.type == VaultType.OTP) add(DetailLine("密钥", e.secret, masked = true, sensitive = true))
        add(DetailLine("网址", e.url, masked = false, sensitive = false))
        e.fields.forEach { add(DetailLine(it.label, it.value, masked = it.secret, sensitive = it.secret)) }
    }.filter { it.value.isNotBlank() }
    BottomSheet(onDismiss) { dismiss ->
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Kongye.Field), contentAlignment = Alignment.Center) {
                Icon(if (e.type == VaultType.OTP) KongyeIcons.Shield else KongyeIcons.Key, null, Modifier.size(22.dp), tint = Kongye.Ink2)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Kongye.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val instruction = if (e.type == VaultType.OTP) "动态密码 · 点一项即可复制" else "密码 · 点一项即可复制"
                val confirmation = copiedField?.let { "已复制$it" }
                Text(
                    confirmation ?: instruction,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    fontSize = 12.sp,
                    color = if (confirmation != null) Kongye.Ink else Kongye.Text3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if(editable) Text(
                "编辑", Modifier.clip(RoundedCornerShape(6.dp)).clickable { dismiss(onEdit) }.padding(horizontal = 12.dp, vertical = 8.dp),
                fontSize = 15.sp, color = Kongye.Link,
            )
        }
        HLine(color = Kongye.Divider)
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            if (lines.isEmpty()) Text("还没有填写内容", Modifier.fillMaxWidth().padding(24.dp), fontSize = 14.sp, color = Kongye.Text3, textAlign = TextAlign.Center)
            lines.forEach { line ->
                val hidden = line.masked && revealed[line.label] != true
                Row(
                    Modifier.fillMaxWidth().clickable {
                        if (line.sensitive) Share.copySecret(context, line.label, line.value) else Share.copy(context, line.label, line.value)
                        copiedField = line.label
                        copyCount++
                        Toast.done("已复制${line.label}")
                    }.padding(start = 20.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(line.label, fontSize = 13.sp, color = Kongye.Text3)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (hidden) "••••••••" else line.display, fontSize = 16.sp,
                            color = if (line.label == "验证码") Kongye.Primary else Kongye.Ink,
                            fontFamily = if (line.masked && !hidden) FontFamily.Monospace else null, maxLines = 6, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (line.masked) IconBtn(
                        if (hidden) KongyeIcons.Eye else KongyeIcons.EyeOff, { revealed[line.label] = hidden },
                        tint = Kongye.Icon2, size = 40.dp, iconSize = 20.dp, description = if (hidden) "显示${line.label}" else "隐藏${line.label}",
                    )
                }
                HLine(Modifier.padding(start = 20.dp), color = Kongye.Divider)
            }
            if (e.apps.isNotEmpty()) {
                // 键盘 / 悬浮球在这些 App 里直接推荐这一条；删掉后就不再自动推荐
                val names = e.apps.joinToString("、") { appName(context, it) }
                Text("已用于：$names", Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp), fontSize = 13.sp, color = Kongye.Text3)
                e.apps.forEach { pkg ->
                    AppChipRow(context, pkg) {
                        runCatching { VaultStore.update(e.id) { it.copy(apps = it.apps - pkg) } }
                            .onSuccess { Toast.done("已移除") }.onFailure { Toast.show(it.message ?: "操作失败") }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(8.dp).background(Kongye.Bg2))
        Box(Modifier.fillMaxWidth().height(54.dp).clickable { dismiss {} }.navigationBarsPadding(), contentAlignment = Alignment.Center) {
            Text("关闭", fontSize = 16.sp, color = Kongye.Text2)
        }
    }
}

// ---------------- 搜索 ----------------

/** 密码空间的搜索：和我的桌面一样从顶部滑下；搜名称、账号、字段名和不隐藏的字段内容 */
@Composable
fun VaultSearchOverlay() {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var closing by remember { mutableStateOf(false) }
    val entries by VaultStore.entries.collectAsState()
    val results = remember(query, entries) { if (query.isBlank()) emptyList() else ordered(entries.filter { it.matches(query) }) }
    val sheets = remember { VaultSheets() }
    val now = if (results.any { it.type == VaultType.OTP }) ticker() else 0L

    fun dismissKeyboard() {
        keyboard?.hide()
        focusManager.clearFocus()
    }
    fun close() {
        if (closing) return
        closing = true
        dismissKeyboard()
        scope.launch {
            progress.animateTo(0f, tween(220, easing = FastOutLinearInEasing))
            AppState.vaultSearchOpen = false
        }
    }
    LaunchedEffect(Unit) {
        launch { progress.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
        delay(60)
        runCatching { focus.requestFocus() }
    }
    BackHandler(enabled = !closing) { close() }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = progress.value }.background(Kongye.Scrim)
                .pointerInput(Unit) { detectTapGestures { close() } },
        )
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxWidth().graphicsLayer { translationY = -size.height * (1f - progress.value) }
                    .background(Kongye.Surface).statusBarsPadding(),
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = LocalKongyeLayout.current.barHeight)
                        .padding(start = 16.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(6.dp)).background(Kongye.Field)
                            .padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(KongyeIcons.Search, null, Modifier.size(18.dp), tint = Kongye.Icon2)
                        Spacer(Modifier.width(6.dp))
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = TextStyle(fontSize = 15.sp, color = Kongye.Ink),
                            cursorBrush = SolidColor(Kongye.Bookmark),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { dismissKeyboard() }),
                            modifier = Modifier.weight(1f).focusRequester(focus),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text("搜索名称、账号、网址、备注", fontSize = 15.sp, color = Kongye.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    inner()
                                }
                            },
                        )
                        if (query.isNotEmpty()) IconBtn(KongyeIcons.Close, { query = "" }, size = 28.dp, iconSize = 15.dp, tint = Kongye.Icon2, description = "清空")
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "取消", Modifier.clip(RoundedCornerShape(8.dp)).clickable { close() }.padding(horizontal = 10.dp, vertical = 8.dp),
                        fontSize = 16.sp, color = Kongye.Ink2,
                    )
                }
                HLine(color = Kongye.Divider)
            }
            if (query.isNotBlank()) {
                Box(Modifier.fillMaxWidth().weight(1f).graphicsLayer { alpha = progress.value }.background(Kongye.Surface).imePadding()) {
                    if (results.isEmpty()) {
                        Text(
                            "没有找到相关条目", Modifier.fillMaxWidth().padding(top = 72.dp),
                            fontSize = 14.sp, color = Kongye.Sub, textAlign = TextAlign.Center,
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize().semantics { contentDescription = "搜索结果" }, contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(results, key = { it.id }) { e -> VaultEntryRow(e, now, sheets) }
                        }
                    }
                }
            }
        }
    }
    VaultEntrySheets(sheets, beforeEdit = { dismissKeyboard(); AppState.vaultSearchOpen = false })
}

// ---------------- 添加 / 编辑 ----------------

@Composable
fun VaultEditScreen(id: String?, type: VaultType) {
    val context = LocalContext.current
    val original = remember(id) { id?.let { VaultStore.get(it) }?.normalized() }
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var account by remember { mutableStateOf(original?.account.orEmpty()) }
    var secret by remember { mutableStateOf(original?.secret.orEmpty()) }
    var digits by remember { mutableIntStateOf(original?.digits ?: 6) }
    var period by remember { mutableIntStateOf(original?.period ?: 30) }
    var algorithm by remember { mutableStateOf(original?.algorithm ?: "SHA1") }
    var password by remember { mutableStateOf(original?.password.orEmpty()) }
    var url by remember { mutableStateOf(original?.url.orEmpty()) }
    val apps = remember { mutableStateListOf<String>().apply { addAll(original?.apps.orEmpty()) } }
    var pickingApp by remember { mutableStateOf(false) }
    val otp = type == VaultType.OTP
    // 自定义字段：排在 名称、账号、密码（、密钥）之后，可以改名、调整位置、隐藏、增加和删除
    val fields = remember { mutableStateListOf<VaultField>().apply { addAll(original?.fields.orEmpty()) } }
    val revealed = remember { mutableStateMapOf<String, Boolean>() }
    var showPassword by remember { mutableStateOf(original == null) }
    var choice by remember { mutableStateOf<String?>(null) }
    var addingField by remember { mutableStateOf(false) }
    var fieldMenu by remember { mutableStateOf<String?>(null) }
    var editingField by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    var conflictingDraft by remember { mutableStateOf<VaultEntry?>(null) }

    fun draft() = (original ?: VaultEntry(type = type, name = "")).copy(
        name = name.trim(), account = account.trim(),
        secret = if (otp) Totp.normalize(secret) else "", digits = digits, period = period, algorithm = algorithm,
        password = password, url = url.trim(), note = "",
        fields = fields.map { it.copy(label = it.label.trim()) },
        apps = apps.toList(),
    )
    val changed = original?.let { draft() != it }
        ?: (name.isNotBlank() || account.isNotBlank() || secret.isNotBlank() || password.isNotEmpty() || url.isNotBlank() || apps.isNotEmpty() || fields.any { it.value.isNotBlank() })
    fun leave() { if (changed) confirmLeave = true else AppState.pop() }
    BackHandler { leave() }

    /** 粘贴进来的是 otpauth:// 链接：一次填好名称、账号、密钥和高级设置 */
    fun fillFrom(link: String): Boolean {
        val parsed = runCatching { Totp.parse(link) }.getOrElse { Toast.show(it.message ?: "无法识别这个链接"); return false }
        name = parsed.name; account = parsed.account; secret = parsed.secret
        digits = parsed.digits; period = parsed.period; algorithm = parsed.algorithm
        Toast.done("已从链接填好")
        return true
    }
    fun save() {
        val entry = draft()
        val error = when {
            entry.name.isEmpty() -> "请填写名称"
            otp -> runCatching { Totp.decodeBase32(entry.secret) }.exceptionOrNull()?.message
            else -> null
        }
        if (error != null) return Toast.show(error)
        runCatching {
            if (original != null) VaultStore.saveDraft(original, entry)
            else if (id != null) false
            else { VaultStore.save(entry); true }
        }.onSuccess { saved ->
            if (saved) { Toast.done("已保存"); AppState.pop() }
            else conflictingDraft = entry
        }
            .onFailure { Toast.show(it.message ?: "保存失败") }
    }

    Column(Modifier.fillMaxSize().background(Kongye.Band)) {
        TopBar(
            title = (if (original == null) "添加" else "编辑") + (if (otp) "动态密码" else "密码"),
            onBack = ::leave, divider = true,
        ) {
            Text(
                "保存", Modifier.clip(RoundedCornerShape(6.dp)).clickable { save() }.padding(horizontal = 14.dp, vertical = 8.dp),
                fontSize = 15.sp, color = Kongye.Primary, fontWeight = FontWeight.Medium,
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Spacer(Modifier.height(12.dp))
            // 顺序：名称、账号、密码、（动态密码的）密钥，然后是自定义字段，最后“添加字段”
            Column(Modifier.fillMaxWidth().background(Kongye.Surface)) {
                FormField("名称", name, { name = it }, if (otp) "如 GitHub、微软账户" else "如 学校邮箱、家里 Wi-Fi")
                FormField("账号", account, { account = it }, "用户名、邮箱或手机号（可不填）", keyboard = KeyboardType.Email)
                FormField(
                    "密码", password, { password = it }, if (otp) "这个账号的登录密码（可不填）" else "要保存的密码",
                    secret = !showPassword, mono = showPassword,
                ) {
                    IconBtn(if (showPassword) KongyeIcons.EyeOff else KongyeIcons.Eye, { showPassword = !showPassword },
                        tint = Kongye.Icon2, size = 36.dp, iconSize = 20.dp, description = if (showPassword) "隐藏密码" else "显示密码")
                    IconBtn(KongyeIcons.Refresh, { password = VaultPasswords.generate(); showPassword = true },
                        tint = Kongye.Icon2, size = 36.dp, iconSize = 20.dp, description = "随机生成密码")
                }
                if (otp) FormField(
                    "密钥", secret,
                    { text -> if (text.trim().startsWith("otpauth://", ignoreCase = true)) { fillFrom(text) } else { secret = text } },
                    "网站提供的密钥，或粘贴 otpauth:// 链接", mono = true,
                )
                FormField("网址", url, { url = it }, "如 github.com（网页填充按它匹配）", keyboard = KeyboardType.Uri)
                fields.forEach { f ->
                    val hidden = f.secret && revealed[f.id] != true
                    FormField(
                        f.label, f.value,
                        { v -> fields.indexOfFirst { it.id == f.id }.takeIf { it >= 0 }?.let { i -> fields[i] = fields[i].copy(value = v) } },
                        if (f.secret) "隐藏内容" else "可不填",
                        secret = hidden, mono = f.secret && !hidden, singleLine = f.secret,
                        onLabelClick = { fieldMenu = f.id },
                    ) {
                        if (f.secret) IconBtn(if (hidden) KongyeIcons.Eye else KongyeIcons.EyeOff, { revealed[f.id] = hidden },
                            tint = Kongye.Icon2, size = 36.dp, iconSize = 20.dp, description = if (hidden) "显示${f.label}" else "隐藏${f.label}")
                        IconBtn(KongyeIcons.More, { fieldMenu = f.id },
                            tint = Kongye.Icon2, size = 36.dp, iconSize = 20.dp, description = "字段操作${f.label}")
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clickable { addingField = true }.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(KongyeIcons.Plus, null, Modifier.size(18.dp), tint = Kongye.Link)
                    Spacer(Modifier.width(8.dp))
                    Text("添加字段", fontSize = 15.sp, color = Kongye.Link)
                }
            }
            // 适用的 App：空叶键盘 / 悬浮球在这些 App 里直接推荐这一条
            SettingsTitle("适用的 App（空叶键盘 / 悬浮球在这些 App 里直接推荐）")
            Column(Modifier.fillMaxWidth().background(Kongye.Surface)) {
                apps.toList().forEach { pkg -> AppChipRow(context, pkg) { apps.remove(pkg) } }
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clickable { pickingApp = true }.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(KongyeIcons.Plus, null, Modifier.size(18.dp), tint = Kongye.Link)
                    Spacer(Modifier.width(8.dp))
                    Text("添加 App", fontSize = 15.sp, color = Kongye.Link)
                }
            }
            if (otp) {
                // 预览当前验证码：和网站上要求输入的对得上，说明密钥填对了
                val now = ticker()
                val preview = runCatching { Totp.code(draft(), now) }.getOrNull()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (secret.isBlank()) "填好密钥后，这里会显示当前验证码" else if (preview == null) "密钥格式不对：只能是字母 A–Z 和数字 2–7" else "当前验证码",
                        Modifier.weight(1f), fontSize = 13.sp, color = if (secret.isNotBlank() && preview == null) Kongye.Danger else Kongye.Text3,
                    )
                    if (preview != null) Text(grouped(preview), fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Kongye.Primary, letterSpacing = 1.sp)
                }
                Box(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(Kongye.Surface)
                        .clickable {
                            val text = context.getSystemService(ClipboardManager::class.java).primaryClip
                                ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (text.trim().startsWith("otpauth://", ignoreCase = true)) fillFrom(text)
                            else Toast.show("剪贴板里没有 otpauth:// 链接；可用相机扫网站上的二维码后复制链接")
                        },
                    contentAlignment = Alignment.Center,
                ) { Text("粘贴 otpauth:// 链接", fontSize = 15.sp, color = Kongye.Link) }
            }
            if (otp) {
                SettingsTitle("高级设置（一般不用改）")
                SettingsGroup {
                    SettingRow("位数", "$digits 位") { choice = "digits" }
                    SettingRow("刷新周期", "$period 秒") { choice = "period" }
                    SettingRow("算法", algorithm, last = true) { choice = "algorithm" }
                }
            }
            if (original != null) {
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier.fillMaxWidth().height(52.dp).background(Kongye.Surface).clickable { confirmDelete = true },
                    contentAlignment = Alignment.Center,
                ) { Text("删除", fontSize = 16.sp, color = Kongye.Danger) }
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    when (choice) {
        "digits" -> ChoiceSheet("位数", listOf(6 to "6 位", 7 to "7 位", 8 to "8 位"), digits, { choice = null }) { digits = it }
        "period" -> ChoiceSheet("刷新周期", listOf(30 to "30 秒", 60 to "60 秒"), period, { choice = null }) { period = it }
        "algorithm" -> ChoiceSheet("算法", Totp.algorithms.map { it to it }, algorithm, { choice = null }) { algorithm = it }
    }
    if (pickingApp) AppPickerSheet(apps, onDismiss = { pickingApp = false }) { pkg -> if (pkg !in apps) apps.add(pkg) }
    if (addingField) AddFieldDialog(onDismiss = { addingField = false }) { label, hidden ->
        addingField = false
        fields.add(VaultField(label = label, secret = hidden))
    }
    // 某个自定义字段的操作：修改（名字、是否隐藏）、上移、下移、删除
    fieldMenu?.let { fid ->
        val index = fields.indexOfFirst { it.id == fid }
        if (index >= 0) {
            val f = fields[index]
            ActionSheet(
                onDismiss = { fieldMenu = null },
                header = { Text("字段「${f.label}」", Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp), fontSize = 15.sp, color = Kongye.Text3) },
                actions = buildList {
                    add(SheetAction(KongyeIcons.Edit, "修改字段") { editingField = fid })
                    if (index > 0) add(SheetAction(KongyeIcons.ArrowUp, "上移") { fields.add(index - 1, fields.removeAt(index)) })
                    if (index < fields.lastIndex) add(SheetAction(KongyeIcons.ArrowDown, "下移") { fields.add(index + 1, fields.removeAt(index)) })
                    add(SheetAction(KongyeIcons.Trash, "删除字段", danger = true) { fields.removeAt(index) })
                },
            )
        }
    }
    editingField?.let { fid ->
        fields.firstOrNull { it.id == fid }?.let { f ->
            AddFieldDialog(
                onDismiss = { editingField = null }, title = "修改字段", initialLabel = f.label, initialSecret = f.secret, confirmText = "确定",
            ) { label, hidden ->
                editingField = null
                fields.indexOfFirst { it.id == fid }.takeIf { it >= 0 }?.let { i -> fields[i] = fields[i].copy(label = label, secret = hidden) }
            }
        }
    }
    conflictingDraft?.let { draft ->
        ConfirmDialog("记录已更新或删除", "保存为副本可以保留本次编辑，原记录和其他设备的修改不受影响。取消可继续编辑。", "保存为副本",
            onDismiss = { conflictingDraft = null }) {
            runCatching { VaultStore.add(draft.copy(id=com.kongye.docs.data.newId(), name=draft.name+"（副本）", lastUsedAt=0, pinnedAt=0)) }
                .onSuccess { conflictingDraft=null; Toast.done("已保存副本"); AppState.pop() }
                .onFailure { Toast.show(it.message ?: "保存失败") }
        }
    }
    if (confirmLeave) ConfirmDialog("放弃这次修改？", "还没保存的内容会丢失。", "放弃", danger = true, onDismiss = { confirmLeave = false }) {
        confirmLeave = false
        AppState.pop()
    }
    if (confirmDelete && original != null) ConfirmDialog(
        "删除「${original.name}」", if (otp) "删除后这个账号的动态密码就看不到了，请确认已在网站上关闭或换绑两步验证。" else "删除后无法恢复。",
        "删除", danger = true, onDismiss = { confirmDelete = false },
    ) {
        confirmDelete = false
        runCatching { VaultStore.deleteIfUnchanged(original) }.onSuccess { Toast.done("删除成功"); AppState.pop() }.onFailure { Toast.show(it.message ?: "删除失败") }
    }
}

/** 表单一行：左边字段名，右边输入框；last 为最后一行时不画分隔线 */
@Composable
private fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    secret: Boolean = false,
    mono: Boolean = false,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    last: Boolean = false,
    /** 自定义字段：点字段名打开字段操作（修改、上移、下移、删除） */
    onLabelClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                Modifier.width(72.dp).then(if (onLabelClick != null) Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onLabelClick) else Modifier).padding(end = 8.dp),
                fontSize = 15.sp, color = if (onLabelClick != null) Kongye.Ink2 else Kongye.Text2, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
            )
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = singleLine, maxLines = if (singleLine) 1 else 6,
                textStyle = TextStyle(fontSize = 16.sp, color = Kongye.Ink, fontFamily = if (mono) FontFamily.Monospace else null, lineHeight = 22.sp),
                cursorBrush = SolidColor(Kongye.Primary),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard, autoCorrectEnabled = false),
                modifier = Modifier.weight(1f).padding(vertical = 15.dp).semantics { contentDescription = label },
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text(placeholder, fontSize = 16.sp, color = Kongye.Text4, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                },
            )
            if (trailing != null) trailing() else Spacer(Modifier.width(12.dp))
        }
        if (!last) HLine(Modifier.padding(start = 20.dp), color = Kongye.Divider)
    }
}
