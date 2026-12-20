package com.kongye.docs.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** 深色模式：跟随系统 / 一直浅色 / 一直深色 / 按时间段切换 */
@Serializable
enum class ThemeMode(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色模式"), DARK("深色模式"), SCHEDULE("定时切换") }

/** 自动备份：本地文件夹与 WebDAV（云端）各自开关、各自的备份频率和保留时长 */
@Serializable
data class BackupSettings(
    val cloudSync: Boolean = false,
    /** 本地：距上次备份满多少小时再备份 */
    val intervalHours: Int = 24,
    /** 本地：自动备份文件保留多少天，0 表示永久保留 */
    val keepDays: Int = 30,
    /** 云端：备份频率和保留时长 */
    val davIntervalHours: Int = 24,
    val davKeepDays: Int = 30,
    val localEnabled: Boolean = false,
    /** 用户选择的文件夹（SAF 树形 URI，已获得长期读写权限） */
    val localTree: String = "",
    val localName: String = "",
    val lastLocal: Long = 0L,
    val localError: String = "",
    val davEnabled: Boolean = false,
    val davUrl: String = "",
    val davUser: String = "",
    val davPassword: String = "",
    /** 旧版本保存的目录，仅用于读取和管理已有备份；新备份固定存入 KongyeDocs。 */
    val davDir: String = "KongyeDocs",
    val lastDav: Long = 0L,
    val davError: String = "",
    val allowInsecureDav: Boolean = false,
    val lastLocalRevision: Long = -1L,
    val lastDavRevision: Long = -1L,
    /** 密码空间的备份密码：设置后密码空间用它加密放进备份；在本机用 Keystore 加密保存，不随备份导出 */
    val vaultPassword: String = "",
    /** Only set after the complete sync directory has passed the password change preflight. */
    internal val nextSyncPassword: String = "",
)

@Serializable
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** 定时切换：每天 darkFrom 到 darkTo（一天中的第几分钟）用深色，可以跨过午夜 */
    val darkFrom: Int = 22 * 60,
    val darkTo: Int = 7 * 60,
    val backup: BackupSettings = BackupSettings(),
    /** 本地版本系统自动备份：默认开启，保留 v2.5 的每 10 分钟保存机制。 */
    val autoLocalVersion: Boolean = true,
    /** 文件页的排序方式（SortMode 名称）和方向，下次打开仍沿用 */
    val filesSortMode: String = "UPDATED",
    val filesSortDesc: Boolean = true,
    /** 密码空间的排序方式，时间排序从新到旧。 */
    val vaultSortMode: String = "ALPHABET",
    val vaultSortDescending: Boolean? = null,
    /** 第一次使用的时间（“相识于”），0 表示还没记下 */
    val firstUse: Long = 0L,
    /** 密码空间 → 密码填充：允许空叶键盘 / 悬浮球通过对外接口读取，默认关闭 */
    val vaultFill: Boolean = false,
    /** 3.3 系统自动填充：下拉框 / 键盘候选里显示完整账号；默认显示打码账号 */
    val autofillFullAccount: Boolean = false,
    /** 3.3 系统自动填充：保存前先打开确认页（可改名称、取消勾选字段）；关闭则直接保存 */
    val autofillConfirmSave: Boolean = true,
)

/** 应用设置，单独存在 settings.json（与笔记数据分开） */
object Settings {
    private lateinit var file: File
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val value: AppSettings get() = _state.value

    fun init(context: Context) {
        file = File(context.filesDir, "settings.json")
        val stored = if (!file.exists() && !File(file.parentFile, "settings.json.bak").exists()) AppSettings()
            else runCatching { DurableFiles.read(file) { json.decodeFromString<AppSettings>(it) } }.getOrElse {
                AppSettings(backup = BackupSettings(localError = "设置读取失败，原文件已保留，请重新配置备份", davError = "设置读取失败，请重新配置备份"))
            }
        val plain = runCatching { CredentialStore.decrypt(stored.backup.davPassword) }
        val loaded = if (plain.isSuccess) stored.copy(backup = stored.backup.copy(davPassword = plain.getOrThrow()))
            else stored.copy(backup = stored.backup.copy(davPassword = "", davEnabled = false, davError = "无法解密 WebDAV 凭据，请重新输入应用密码"))
        // 解不开的备份密码当作未设置：密码空间暂不进备份，在密码空间里重新设置即可
        val backup = loaded.backup.copy(
            vaultPassword = runCatching { CredentialStore.decrypt(stored.backup.vaultPassword) }.getOrDefault(""),
            nextSyncPassword = runCatching { CredentialStore.decrypt(stored.backup.nextSyncPassword) }.getOrDefault(""),
        ).readyForSync()
        _state.value = loaded.copy(backup = backup)
        CloudSync.settingsChanged(backup)
        if (stored.backup.davPassword.isNotEmpty() && !CredentialStore.isEncrypted(stored.backup.davPassword)) {
            // Rotate twice so a plaintext 2.1 settings backup is not left behind.
            runCatching { persist(_state.value); persist(_state.value); File(file.parentFile, "settings.json.tmp").delete() }
        }
    }

    private fun BackupSettings.readyForSync() =
        if (cloudSync && (vaultPassword.isEmpty() || davUrl.isBlank())) copy(cloudSync=false) else this

    @Synchronized
    fun update(block: (AppSettings) -> AppSettings) {
        val previous = value.backup
        val updated = block(_state.value)
        val next = updated.copy(backup=updated.backup.readyForSync())
        if (next == _state.value) return
        persist(next)
        _state.value = next
        if (!CloudSync.sameConfig(previous,next.backup)) CloudSync.settingsChanged(next.backup)
    }

    private fun persist(settings: AppSettings) {
        val protected = settings.copy(backup = settings.backup.copy(
            davPassword = CredentialStore.encrypt(settings.backup.davPassword),
            vaultPassword = CredentialStore.encrypt(settings.backup.vaultPassword),
            nextSyncPassword = CredentialStore.encrypt(settings.backup.nextSyncPassword),
        ))
        DurableFiles.write(file, json.encodeToString(protected))
    }

    fun updateBackup(block: (BackupSettings) -> BackupSettings) = update { settings ->
        val previous = settings.backup
        var next = block(previous)
        // Never carry an unfinished rotation into a different WebDAV account.
        if (previous.nextSyncPassword.isNotEmpty() &&
            (previous.davUrl != next.davUrl || previous.davUser != next.davUser || previous.vaultPassword != next.vaultPassword))
            next = next.copy(nextSyncPassword="")
        settings.copy(backup=next)
    }
}
