package com.kongye.docs.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** 密码空间里的一条：动态密码（2FA）或普通密码 */
@Serializable
enum class VaultType { OTP, PASSWORD }

@Serializable
data class VaultEntry(
    val id: String = newId(),
    val type: VaultType,
    /** 网站或应用的名称，如 GitHub */
    val name: String,
    val account: String = "",
    val accountLabel: String = "账号",
    val passwordLabel: String = "密码",
    /** 动态密码：Base32 密钥、位数、刷新周期（秒）、算法 */
    val secret: String = "",
    val digits: Int = 6,
    val period: Int = 30,
    val algorithm: String = "SHA1",
    /** 普通密码 */
    val password: String = "",
    /**
     * 网址：3.0 起是固定字段（编辑页「网址」），自动填充按它的域名匹配网页。
     * 备注：2.23 单独存放，2.24 起放进 fields，读取时自动转换（见 normalized）。
     */
    val url: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    /** 自定义字段：网址、备注、安全问题、备用码……可以增加、删除 */
    val fields: List<VaultField> = emptyList(),
    /** 置顶时间，0 表示未置顶；置顶项排在最前，后置顶的在上 */
    val pinnedAt: Long = 0L,
    /** 适用的 App 包名（可多个）：空叶键盘 / 悬浮球在这些 App 里直接推荐这一条；旧数据没有时为空 */
    val apps: List<String> = emptyList(),
    /** 最近一次被键盘 / 悬浮球取用的时间，用于推荐排序；0 表示没用过 */
    val lastUsedAt: Long = 0L,
    /** 3.3：关联 App 时记下的签名证书 SHA-256（包名 → 证书），只在证书相同时推荐；旧数据没有时为空 */
    val appCerts: Map<String, String> = emptyMap(),
    /** 3.3：注册时页面写的密码要求（仿 passwordrules 格式），以后改密码时直接用；没有时为空 */
    val passwordRules: String = "",
    /** Sites explicitly removed from keyboard account recommendations. */
    val excludedDomains: List<String> = emptyList(),
) {
    val pinned get() = pinnedAt > 0L

    /** 名称、账号、字段名和不隐藏的字段内容里包含关键词（密码、密钥和隐藏字段不参与搜索） */
    fun matches(query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val texts = listOf(name, account, url, note) + fields.flatMap { if (it.secret) listOf(it.label) else listOf(it.label, it.value) }
        return texts.any { it.contains(q, ignoreCase = true) }
    }

    /**
     * 统一成 3.0 的样子：
     * - 2.23 单独存放的备注转成普通字段；
     * - 2.24–2.32 把网址放在名为「网址」的自定义字段里，3.0 起网址是固定字段：没有网址时，把第一个不隐藏的「网址」字段搬回来。
     */
    fun normalized(): VaultEntry {
        var next = this
        if (note.isNotEmpty()) next = next.copy(note = "", fields = listOf(VaultField(label = "备注", value = note)) + next.fields)
        if (next.url.isBlank()) {
            val legacy = next.fields.firstOrNull { it.label.trim() == "网址" && !it.secret && it.value.isNotBlank() }
            if (legacy != null) next = next.copy(url = legacy.value.trim(), fields = next.fields - legacy)
            else if (next.url.isNotEmpty()) next = next.copy(url = "")
        }
        val apps = next.apps.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (apps != next.apps) next = next.copy(apps = apps)
        // 移除的 App 不再保留证书
        val certs = next.appCerts.filterKeys { it in next.apps }
        if (certs != next.appCerts) next = next.copy(appCerts = certs)
        return next
    }

    fun field(label: String) = fields.firstOrNull { it.label == label }?.value.orEmpty()
}

/** 一个字段：名称、内容；secret 为 true 时列表和详情里显示为圆点 */
@Serializable
data class VaultField(
    val id: String = newId(),
    val label: String,
    val value: String = "",
    val secret: Boolean = false,
)

@Serializable
private data class VaultFile(val entries: List<VaultEntry> = emptyList())

/**
 * 备份里的密码空间：用备份密码经 PBKDF2-HMAC-SHA256 派生密钥，再做 AES-256-GCM 加密。
 * count 只是条数，恢复时用来提示，不含任何内容。
 */
@Serializable
data class VaultBackup(
    val kdf: String,
    val iterations: Int,
    val salt: String,
    val iv: String,
    val data: String,
    val count: Int,
)

class VaultPasswordException : Exception("备份密码不正确")

/** 随机密码：大小写字母、数字、符号各至少一个，去掉容易看混的 0 O 1 l I */
object VaultPasswords {
    const val DEFAULT_LENGTH = 16
    private const val SYMBOLS = "!@#$%^&*-_"
    private val groups = listOf("ABCDEFGHJKLMNPQRSTUVWXYZ", "abcdefghijkmnopqrstuvwxyz", "23456789", SYMBOLS)

    fun generate(length: Int = DEFAULT_LENGTH): String {
        val n = length.coerceIn(8, 64)
        val rnd = SecureRandom()
        val all = groups.joinToString("")
        val chars = (groups.map { it[rnd.nextInt(it.length)] } + List(n - groups.size) { all[rnd.nextInt(all.length)] }).toMutableList()
        for (i in chars.indices.reversed()) { val j = rnd.nextInt(i + 1); val t = chars[i]; chars[i] = chars[j]; chars[j] = t }
        return chars.joinToString("")
    }
}

/**
 * 密码空间：内容只存在本机 files/vault/vault.json，用 Android Keystore 里的专用密钥加密，
 * 不进搜索、不进系统自动备份；设置了备份密码后，才会加密放进本地 / 云端备份。
 */
object VaultStore {
    const val KDF = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var app: Context? = null
    private var file: File? = null
    private val _entries = MutableStateFlow<List<VaultEntry>>(emptyList())
    val entries: StateFlow<List<VaultEntry>> = _entries.asStateFlow()

    /** 读取失败时的说明；不为空时不再写入，以免覆盖原文件 */
    private val _problem = MutableStateFlow("")
    val problem: StateFlow<String> = _problem.asStateFlow()

    /** 恢复的备份里有密码空间、但本机记住的备份密码解不开：等用户输入密码 */
    private val _pending = MutableStateFlow<VaultBackup?>(null)
    val pendingRestore: StateFlow<VaultBackup?> = _pending.asStateFlow()

    @Synchronized
    internal fun unavailable(message: String) {
        app = null
        file = null
        _entries.value = emptyList()
        _pending.value = null
        _problem.value = message
    }

    @Synchronized
    fun init(context: Context) {
        app = context.applicationContext
        val dir = File(context.filesDir, "vault").apply { mkdirs() }
        val f = File(dir, "vault.json")
        file = f
        VaultAccessLog.init(dir)
        _problem.value = ""
        _pending.value = null
        val loaded = runCatching {
            if (!f.exists() && !File(dir, "vault.json.bak").exists()) emptyList()
            else DurableFiles.read(f) { text -> json.decodeFromString<VaultFile>(CredentialStore.decrypt(text, CredentialStore.VAULT_ALIAS)).entries }
        }.getOrElse {
            _problem.value = "密码空间读取失败，原文件已保留"
            emptyList()
        }
        val normalized = loaded.map { it.normalized() }
        _entries.value = normalized
        // 2.23 的网址、备注转换成字段后立即写回，只做一次
        if (normalized != loaded) runCatching { persist(normalized, backup = false) }
    }

    /** 置顶 / 取消置顶（不改修改时间） */
    @Synchronized
    fun togglePin(id: String) = persist(_entries.value.map {
        if (it.id == id) it.copy(pinnedAt = if (it.pinned) 0L else System.currentTimeMillis()) else it
    })

    fun get(id: String) = _entries.value.firstOrNull { it.id == id }

    @Synchronized
    private fun persist(next: List<VaultEntry>, backup: Boolean = true) {
        check(_problem.value.isEmpty()) { _problem.value }
        val f = file ?: error("密码空间尚未初始化")
        val previous = _entries.value
        DurableFiles.write(f, CredentialStore.encrypt(json.encodeToString(VaultFile(next)), CredentialStore.VAULT_ALIAS))
        _entries.value = next
        val changed = previous.map { it.copy(lastUsedAt = 0L) } != next.map { it.copy(lastUsedAt = 0L) }
        if (backup && changed) app?.let { AutoBackup.onVaultChanged(it, next); CloudSync.changed(it) }
    }

    /** 清理旧版本误存的浏览器关联；密码及其余字段保持原样。 */
    @Synchronized
    fun dropApps(drop: (String) -> Boolean) {
        if (!healthy) return
        val next = _entries.value.map { e -> e.apps.filterNot(drop).let { if (it.size == e.apps.size) e else e.copy(apps = it).normalized() } }
        if (next != _entries.value) runCatching { persist(next, backup = false) }
    }

    /** Apply only fields changed in this editor, against the latest value under the store lock. */
    @Synchronized
    internal fun saveDraft(original: VaultEntry, draft: VaultEntry): Boolean {
        require(original.id == draft.id && original.type == draft.type)
        val latest = get(original.id) ?: return false
        fun <T> changed(before: T, edited: T, current: T) =
            edited != before && current != before && current != edited
        if (latest.type != original.type ||
            changed(original.name, draft.name, latest.name) ||
            changed(original.account, draft.account, latest.account) ||
            changed(original.password, draft.password, latest.password) ||
            changed(original.url, draft.url, latest.url) ||
            changed(original.fields, draft.fields, latest.fields) ||
            changed(original.apps, draft.apps, latest.apps)) return false
        // OTP parameters must stay paired with their secret.
        fun sameOtp(a: VaultEntry, b: VaultEntry) =
            a.secret==b.secret && a.digits==b.digits && a.period==b.period && a.algorithm==b.algorithm
        if (!sameOtp(original,draft) && !sameOtp(original,latest) && !sameOtp(latest,draft)) return false
        fun <T> merge(before: T, edited: T, current: T) = if (before == edited) current else edited
        val token = if (sameOtp(original,draft)) latest else draft
        save(latest.copy(
            name=merge(original.name, draft.name, latest.name),
            account=merge(original.account, draft.account, latest.account),
            password=merge(original.password, draft.password, latest.password),
            url=merge(original.url, draft.url, latest.url),
            fields=merge(original.fields, draft.fields, latest.fields),
            apps=merge(original.apps, draft.apps, latest.apps),
            secret=token.secret, digits=token.digits, period=token.period, algorithm=token.algorithm,
        ))
        return true
    }

    @Synchronized
    internal fun deleteIfUnchanged(original: VaultEntry) {
        check(get(original.id)?.copy(lastUsedAt=original.lastUsedAt) == original) {
            "该记录已更新或删除，请重新查看后再操作"
        }
        delete(original.id)
    }

    /** 新增或修改（同 id 覆盖） */
    @Synchronized
    fun save(entry: VaultEntry) {
        val now = System.currentTimeMillis()
        val list = _entries.value
        val next = entry.normalized()
        persist(
            if (list.any { it.id == entry.id }) list.map { if (it.id == entry.id) next.copy(updatedAt = now) else it }
            else list + next.copy(createdAt = now, updatedAt = now)
        )
    }

    @Synchronized
    fun delete(id: String) = persist(_entries.value.filterNot { it.id == id })

    /** 改一条但不算“修改”（不动 updatedAt）：记录使用时间、绑定 App；找不到返回 null */
    @Synchronized
    fun update(id: String, transform: (VaultEntry) -> VaultEntry): VaultEntry? {
        val current = get(id) ?: return null
        val next = transform(current).normalized()
        if (next != current) persist(_entries.value.map { if (it.id == id) next else it })
        return next
    }

    /** 外部（键盘 / 悬浮球）存进来的新密码：直接追加，返回存好的那一条 */
    @Synchronized
    fun add(entry: VaultEntry): VaultEntry {
        val now = System.currentTimeMillis()
        val next = entry.normalized().copy(createdAt = now, updatedAt = now)
        persist(_entries.value + next)
        return next
    }

    /** 当前数据目录（测试用的替身目录也在这里），访问记录和密码空间放在一起 */
    val dir: File? get() = file?.parentFile

    /** 读取有问题时为 false：此时对外接口返回 error，不写入 */
    val healthy: Boolean get() = file != null && _problem.value.isEmpty()

    // ---------- 备份 ----------

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private val derivedKeys=object: LinkedHashMap<String,SecretKeySpec>(16,.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,SecretKeySpec>?)=size>16
    }
    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val cacheId=java.security.MessageDigest.getInstance("SHA-256").digest(
            (password+"\u0000"+b64(salt)+"\u0000"+iterations).toByteArray()).joinToString("") { "%02x".format(it) }
        synchronized(derivedKeys) { derivedKeys[cacheId]?.let { return it } }
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        try {
            val key=SecretKeySpec(SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded, "AES")
            synchronized(derivedKeys) { derivedKeys[cacheId]=key }
            return key
        }
        finally { spec.clearPassword() }
    }

    fun seal(entries: List<VaultEntry>, password: String): VaultBackup {
        return sealText(json.encodeToString(VaultFile(entries)),password,entries.size)
    }

    internal fun sealText(text: String, password: String, count: Int = 0): VaultBackup {
        require(password.isNotEmpty()) { "备份密码为空" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, ITERATIONS))
        val data = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return VaultBackup(KDF, ITERATIONS, b64(salt), b64(cipher.iv), b64(data), count)
    }

    /** 用备份密码解开备份里的密码空间；密码不对抛 VaultPasswordException */
    fun open(backup: VaultBackup, password: String): List<VaultEntry> {
        return json.decodeFromString<VaultFile>(openText(backup,password)).entries
    }

    internal fun openText(backup: VaultBackup, password: String): String {
        require(backup.kdf == KDF && backup.iterations in 10_000..5_000_000) { "不支持的密码空间备份格式" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, unb64(backup.salt), backup.iterations), GCMParameterSpec(128, unb64(backup.iv)))
        val plain = try { cipher.doFinal(unb64(backup.data)) } catch (e: AEADBadTagException) { throw VaultPasswordException() }
        return plain.toString(Charsets.UTF_8)
    }

    @Synchronized internal fun syncSnapshot(): Map<String,JsonElement> {
        check(healthy) { "密码空间读取异常，已停止同步" }
        return _entries.value.associate { it.id to json.encodeToJsonElement(it.copy(lastUsedAt=0)) }
    }

    @Synchronized internal fun applySync(values: Map<String,JsonElement>,metadata: Pair<String,ByteArray>) {
        check(healthy)
        val previous=_entries.value
        val next=values.map { (id,value) -> json.decodeFromJsonElement<VaultEntry>(value).also {
            require(it.id==id && BackupCodec.validId(id)) { "同步密码 ID 无效" }
        }.normalized().let { entry -> entry.copy(lastUsedAt=previous.firstOrNull { it.id==id }?.lastUsedAt ?: 0) } }
        val f=requireNotNull(file)
        val encrypted=CredentialStore.encrypt(json.encodeToString(VaultFile(next)),CredentialStore.VAULT_ALIAS)
        DurableFiles.transaction(requireNotNull(app).filesDir,mapOf("vault/vault.json" to encrypted.toByteArray(),metadata))
        _entries.value=next
        if(previous.associateBy { it.id }!=next.associateBy { it.id }) AutoBackup.onVaultChanged(requireNotNull(app),next)
    }

    /** 导出备份时调用：设置了备份密码且有内容才放进备份，否则备份里没有密码空间 */
    fun backupPayload(): VaultBackup? {
        val password = Settings.value.backup.vaultPassword
        val list = _entries.value
        if (password.isEmpty() || list.isEmpty() || _problem.value.isNotEmpty()) return null
        return seal(list, password)
    }

    /** 恢复备份后调用：先用本机记住的备份密码试一次，解不开就等用户输入；返回已恢复的条数 */
    fun offerRestore(backup: VaultBackup): Int? {
        val stored = Settings.value.backup.vaultPassword
        if (stored.isNotEmpty()) runCatching { return restore(backup, stored) }
        _pending.value = backup
        return null
    }

    /** 备份里的条目覆盖本机同 id 的条目，其余保留 */
    @Synchronized
    fun restore(backup: VaultBackup, password: String): Int {
        val incoming = open(backup, password).map { it.normalized() }
        val ids = incoming.map { it.id }.toSet()
        persist(_entries.value.filterNot { it.id in ids } + incoming)
        if (_pending.value == backup) _pending.value = null
        return incoming.size
    }

    fun dismissRestore() { _pending.value = null }
}
