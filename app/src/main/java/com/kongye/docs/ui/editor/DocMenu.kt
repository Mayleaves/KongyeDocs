package com.kongye.docs.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kongye.docs.ui.ShareKind
import com.kongye.docs.ui.components.BottomSheet
import com.kongye.docs.ui.components.HLine
import com.kongye.docs.ui.components.KongyeIcons
import com.kongye.docs.ui.components.KongyeSwitch
import com.kongye.docs.ui.theme.Kongye

/** 文档右上角“…”菜单里的各项操作 */
class DocMenuActions(
    val onToggleStar: () -> Unit,
    val onInfo: () -> Unit,
    val onFind: () -> Unit,
    val onSaveTemplate: () -> Unit,
    val onComments: () -> Unit,
    val onToc: () -> Unit,
    val onLocalVersions: () -> Unit,
    val onShare: (ShareKind) -> Unit,
    val onDelete: () -> Unit,
    val onTogglePin: () -> Unit = {},
)

private val TileCorner = RoundedCornerShape(12.dp)
private val PillCorner = RoundedCornerShape(10.dp)

@Composable
fun DocMenuSheet(starred: Boolean, words: Int, actions: DocMenuActions, onDismiss: () -> Unit, pinned: Boolean = false) {
    // 底部面板：原生开关与列表行、四列工具、两行分享按钮。
    BottomSheet(onDismiss, dragToDismiss = false) { dismiss ->
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).verticalScroll(rememberScrollState())) {
            // 顶部列表区：收藏 / 置顶 / 文档信息 / 查找替换
            MenuRow(
                icon = if (starred) KongyeIcons.Bookmark else KongyeIcons.BookmarkOutline,
                iconTint = if (starred) Kongye.Bookmark else Kongye.Ink2,
                label = "收藏",
                trailing = { KongyeSwitch(starred, { actions.onToggleStar() }) },
                onClick = actions.onToggleStar,
            )
            HLine(Modifier.padding(horizontal = 20.dp), color = Kongye.Divider)
            MenuRow(
                icon = if (pinned) KongyeIcons.PinFilled else KongyeIcons.Pin,
                iconTint = if (pinned) Kongye.Ink else Kongye.Ink2,
                label = "置顶",
                trailing = { KongyeSwitch(pinned, { actions.onTogglePin() }) },
                onClick = actions.onTogglePin,
            )
            HLine(Modifier.padding(horizontal = 20.dp), color = Kongye.Divider)
            MenuRow(
                icon = KongyeIcons.Info,
                label = "文档信息",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("总字数：$words", fontSize = 13.5.sp, color = Kongye.Sub)
                        Spacer(Modifier.width(4.dp))
                        Icon(KongyeIcons.ChevronRight, null, Modifier.size(16.dp), tint = Kongye.Text4)
                    }
                },
                onClick = { dismiss(actions.onInfo) },
            )
            HLine(Modifier.padding(horizontal = 20.dp), color = Kongye.Divider)
            MenuRow(
                icon = KongyeIcons.Search,
                label = "查找替换",
                trailing = { Icon(KongyeIcons.ChevronRight, null, Modifier.size(16.dp), tint = Kongye.Text4) },
                onClick = { dismiss(actions.onFind) },
            )
            HLine(Modifier.padding(horizontal = 20.dp), color = Kongye.Divider)

            // 纯文档工具区：1 排 4 列对齐
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 12.dp)) {
                ToolTile(KongyeIcons.Toc, "查看目录") { dismiss(actions.onToc) }
                ToolTile(KongyeIcons.Comment, "查看评论") { dismiss(actions.onComments) }
                ToolTile(KongyeIcons.Clock, "本地版本") { dismiss(actions.onLocalVersions) }
                ToolTile(KongyeIcons.Template, "保存模板") { dismiss(actions.onSaveTemplate) }
            }
            HLine(Modifier.padding(horizontal = 20.dp), color = Kongye.Divider)

            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SharePill(ShareKind.IMAGE, "分享图片", 1f) { dismiss { actions.onShare(ShareKind.IMAGE) } }
                SharePill(ShareKind.TEXT, "分享文字", 1f) { dismiss { actions.onShare(ShareKind.TEXT) } }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SharePill(ShareKind.TXT, "分享 TXT", 1f) { dismiss { actions.onShare(ShareKind.TXT) } }
                SharePill(ShareKind.MARKDOWN, "分享 Markdown", 1f) { dismiss { actions.onShare(ShareKind.MARKDOWN) } }
            }

            // 与 ActionSheet / CreateSheet 一致的 8dp 灰带分隔底部危险操作
            Box(Modifier.fillMaxWidth().height(8.dp).background(Kongye.Bg2))
            Box(
                Modifier.fillMaxWidth().height(50.dp).clickable { dismiss(actions.onDelete) },
                contentAlignment = Alignment.Center,
            ) {
                Text("删除文档", fontSize = 15.5.sp, color = Kongye.Danger)
            }
            Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    iconTint: Color = Kongye.Ink2,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Text(label, Modifier.weight(1f), fontSize = 15.sp, color = Kongye.Ink)
        trailing?.invoke()
    }
}

@Composable
private fun RowScope.ToolTile(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(TileCorner).clickable(onClick = onClick).padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).clip(TileCorner).background(Kongye.Field),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(21.dp), tint = Kongye.Ink2)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = Kongye.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RowScope.SharePill(kind: ShareKind, label: String, weight: Float, onClick: () -> Unit) {
    val icon = when (kind) {
        ShareKind.IMAGE -> KongyeIcons.Image
        ShareKind.TEXT -> KongyeIcons.TextT
        ShareKind.TXT -> KongyeIcons.Doc
        ShareKind.MARKDOWN -> KongyeIcons.Markdown
    }
    Row(
        Modifier.weight(weight)
            .height(42.dp)
            .clip(PillCorner)
            .background(Kongye.Field)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = Kongye.Ink2)
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.5.sp, color = Kongye.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
