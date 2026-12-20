package com.kongye.docs.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

@Serializable internal data class SyncVersion(val id: String,val revision: String,val clock: Map<String,Long>,
    val value: JsonElement?=null,val device: String="",val time: Long=0)
@Serializable internal data class SyncState(val clock: Map<String,Long> = emptyMap(),val versions: List<SyncVersion> = emptyList())
@Serializable internal data class LocalSyncState(val device: String=UUID.randomUUID().toString(),val state: SyncState=SyncState(),
    val applied: Map<String,JsonElement> = emptyMap())
@Serializable private data class SyncEnvelope(val format: Int=1,val kind: String,val encrypted: VaultBackup)
data class SyncConflict(val kind: String,val id: String,val name: String,val versions: List<SyncChoice>)
data class SyncChoice(val revision: String,val device: String,val time: Long,val deleted: Boolean)
data class CloudSyncStatus(val running: Boolean=false,val message: String="",val lastSuccess: Long=0,val conflicts: List<SyncConflict> = emptyList(),
    val waiting: Set<String> = emptySet())

/** Vector clocks keep concurrent edits and deletion markers, regardless of wall-clock skew. */
internal object SyncMerge {
    fun clock(a: Map<String,Long>,b: Map<String,Long>)=(a.keys+b.keys).associateWith { maxOf(a[it] ?: 0,b[it] ?: 0) }
    private fun dominates(a: Map<String,Long>,b: Map<String,Long>)=
        b.all { (k,v) -> (a[k] ?: 0)>=v } && (a.keys+b.keys).any { (a[it] ?: 0)>(b[it] ?: 0) }
    fun merge(a: SyncState,b: SyncState): SyncState {
        val records=(a.versions+b.versions).groupBy { it.revision }.map { (_,v) ->
            require(v.distinct().size==1) { "同步版本标识冲突" }; v.first()
        }.groupBy { it.id }.values.flatMap { records ->
            records.filter { r -> records.none { it!==r && dominates(it.clock,r.clock) } }
        }.sortedWith(compareBy({it.id},{it.revision}))
        return SyncState(clock(a.clock,b.clock),records)
    }
    fun reconcile(local: LocalSyncState,current: Map<String,JsonElement>,deviceName: String): LocalSyncState {
        val ids=(local.applied.keys+current.keys).filter { local.applied[it]!=current[it] }
        if(ids.isEmpty()) return local
        val clock=local.state.clock.toMutableMap().apply { this[local.device]=Math.addExact(this[local.device] ?: 0,1L) }
        val changes=ids.map { id ->
            // Only observed versions of THIS item are causal parents. An open
            // editor may still show an older value while a remote version waits.
            val parents=local.state.versions.filter { it.id==id && it.value==local.applied[id] }
                .fold(emptyMap<String,Long>()) { c,v -> SyncMerge.clock(c,v.clock) }.toMutableMap()
            parents[local.device]=clock.getValue(local.device)
            SyncVersion(id,UUID.randomUUID().toString(),parents,current[id],deviceName,System.currentTimeMillis())
        }
        return local.copy(state=merge(local.state,SyncState(clock,changes)),applied=current)
    }
    fun materialize(state: SyncState,current: Map<String,JsonElement>): Map<String,JsonElement> =
        state.versions.groupBy { it.id }.mapNotNull { (id,versions) ->
            val values=versions.map { it.value }.distinct()
            val observed=versions.firstOrNull { it.value==current[id] }
            val chosen=if(values.size==1) values.first() else if(observed!=null) observed.value
                else versions.filter { it.value!=null }.minByOrNull { it.revision }?.value
            chosen?.let { id to it }
        }.toMap()
}

/** Ordinary sync only writes this installation’s files. Explicit password rotation uses conditional writes. */
object CloudSync {
    internal val json=Json { ignoreUnknownKeys=true; encodeDefaults=true }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val mutex=Mutex()
    private var pending: Job?=null
    private val _status=MutableStateFlow(CloudSyncStatus())
    val status=_status.asStateFlow()
    private val client=OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).callTimeout(90,TimeUnit.SECONDS).build()
    private val namePattern=Regex("(vault|docs)-[a-f0-9-]{36}\\.json")
    internal fun scopeKey(s: BackupSettings)=MessageDigest.getInstance("SHA-256")
        .digest((s.davUrl.trim().trimEnd('/')+"\n"+s.davUser).toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    private fun root(context: Context)=context.applicationContext.filesDir
    private fun relative(s: BackupSettings,kind: String)="cloud-sync/${scopeKey(s)}/$kind.json"
    private fun load(context: Context,s: BackupSettings,kind: String): LocalSyncState {
        val file=File(root(context),relative(s,kind))
        if(!file.exists() && !File(file.parentFile,file.name+".bak").exists()) return LocalSyncState()
        return DurableFiles.read(file) { json.decodeFromString<LocalSyncState>(CredentialStore.decrypt(it,CredentialStore.VAULT_ALIAS)) }
    }
    private fun encoded(state: LocalSyncState)=CredentialStore.encrypt(json.encodeToString(state),CredentialStore.VAULT_ALIAS).toByteArray()
    private fun lock(kind: String): Any=if(kind=="vault") VaultStore else Repository
    private fun snapshot(kind: String)=if(kind=="vault") VaultStore.syncSnapshot() else Repository.syncSnapshot()
    private fun apply(context: Context,s: BackupSettings,kind: String,state: LocalSyncState,values: Map<String,JsonElement>) {
        val metadata=relative(s,kind) to encoded(state.copy(applied=values))
        if(kind=="vault") VaultStore.applySync(values,metadata) else Repository.applySync(values,metadata)
    }
    internal fun sameConfig(a: BackupSettings, b: BackupSettings) =
        a.cloudSync==b.cloudSync && a.davUrl==b.davUrl && a.davUser==b.davUser &&
            a.davPassword==b.davPassword && a.allowInsecureDav==b.allowInsecureDav &&
            a.vaultPassword==b.vaultPassword && a.nextSyncPassword==b.nextSyncPassword

    internal fun settingsChanged(s: BackupSettings) {
        _status.value=CloudSyncStatus(message=when {
            !s.cloudSync -> "未开启多设备同步"
            s.nextSyncPassword.isNotEmpty() -> "备份密码变更未完成，点击立即同步继续"
            else -> ""
        })
    }

    private fun checkConfig(context: Context,s: BackupSettings) {
        check(sameConfig(Settings.value.backup,s) && s.cloudSync) { "同步设置已改变，请重试" }
        check(Repository.syncContext.filesDir==context.filesDir) { "数据目录已切换，等待下次同步" }
    }

    fun request(context: Context,delayMillis: Long=0) {
        val s=Settings.value.backup
        if(!s.cloudSync || s.davUrl.isBlank() || s.vaultPassword.isEmpty()) return
        val app=context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending=scope.launch {
                delay(delayMillis)
                synchronized(this@CloudSync) {
                    if(pending!==coroutineContext.job) return@launch
                    pending=null // subsequent edits may replace a timer, never a running exchange
                }
                if(sameConfig(s,Settings.value.backup)) run(app)
            }
        }
    }
    fun changed(context: Context) = request(context,1200)

    private fun outcome(state: CloudSyncStatus) = when {
        state.conflicts.isNotEmpty() -> "有冲突待处理"
        state.waiting.isNotEmpty() -> "有 ${state.waiting.size} 篇文档将在关闭后更新"
        else -> "已同步"
    }

    private fun prepareDirectory(s: BackupSettings): HttpUrl {
        val dir=directory(s)
        for(url in listOf(dir.newBuilder().removePathSegment(dir.pathSize-2).build(),dir)) {
            client.newCall(request(url,s).method("MKCOL",null).build()).execute().use {
                require(it.isSuccessful || it.code==405) { "无法创建同步目录（${it.code}）" }
            }
        }
        return dir
    }

    suspend fun run(context: Context) = mutex.withLock {
        val storage=Repository.syncContext
        var s=Settings.value.backup
        if(!s.cloudSync || context.applicationContext.filesDir!=storage.filesDir) return@withLock
        _status.value=_status.value.copy(running=true,message="正在同步…")
        try {
            val dir=prepareDirectory(s)
            if(s.nextSyncPassword.isNotEmpty()) {
                s=rotate(storage,s,dir,s.nextSyncPassword)
            }
            val files=list(s,dir)
            val errors=mutableListOf<String>()
            val completed=mutableListOf<String>()
            // Verify existing checkpoints before creating a missing category. A wrong password
            // must not start a new, incompatible set of files in a partially populated directory.
            val groups=listOf("vault","docs").associateWith { kind -> files.filter { it.startsWith("$kind-") } }
            for((kind,names) in groups.entries.sortedBy { it.value.isEmpty() }) {
                checkConfig(storage,s)
                val label=if(kind=="vault") "密码" else "文档"
                if(names.isEmpty() && errors.isNotEmpty()) {
                    errors+="$label 暂未创建，等待验证备份密码"
                    continue
                }
                try {
                    exchange(storage,s,kind,dir,names)
                    completed+=label
                } catch(cancelled: CancellationException) { throw cancelled }
                catch(error: Exception) {
                    errors+="$label ${describe(error)}"
                }
            }
            synchronized(Settings) {
                checkConfig(storage,s)
                val state=_status.value
                _status.value=if(errors.isEmpty()) state.copy(running=false,message=outcome(state),lastSuccess=System.currentTimeMillis())
                    else state.copy(running=false,message="同步失败："+errors.joinToString("；")+
                        completed.joinToString("") { "；${it}已完成检查" })
            }
        } catch(cancelled: CancellationException) { _status.value=_status.value.copy(running=false); throw cancelled }
        catch(error: Exception) {
            synchronized(Settings) {
                if(sameConfig(s,Settings.value.backup)) _status.value=_status.value.copy(running=false,
                    message="同步失败："+describe(error)+if(s.nextSyncPassword.isNotEmpty()) "，请重试以完成密码变更" else "")
            }
        }
    }

    private fun describe(error: Throwable) = when(error) {
        is VaultPasswordException -> "备份密码不正确，请在密码空间设置和其他设备相同的备份密码"
        is kotlinx.serialization.SerializationException -> "同步文件损坏或格式不受支持"
        is java.io.IOException -> "读写失败，请检查网络和存储空间"
        else -> error.message ?: "请检查网络及备份密码"
    }

    private fun directory(s: BackupSettings): HttpUrl {
        val raw=AutoBackup.normalizeUrl(s.davUrl).let { if(it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        val url=raw.toHttpUrl()
        require(url.isHttps || s.allowInsecureDav) { "请使用 HTTPS 或开启局域网 HTTP" }
        return url.newBuilder().addPathSegment("KongyeDocs").addPathSegment("sync-v1").addPathSegment("").build()
    }
    private fun request(url: HttpUrl,s: BackupSettings)=Request.Builder().url(url).header("Authorization",Credentials.basic(s.davUser,s.davPassword,Charsets.UTF_8))
    private fun list(s: BackupSettings,dir: HttpUrl): List<String> {
        val body="""<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:getetag/></d:prop></d:propfind>""".toRequestBody("application/xml".toMediaType())
        return client.newCall(request(dir,s).header("Depth","1").method("PROPFIND",body).build()).execute().use { r ->
            require(r.code==207 || r.isSuccessful) { "无法读取同步目录（${r.code}）" }
            val source=read(r).decodeToString()
            // Android's built-in parser doesn't expose the Xerces feature flags.
            // Reject declarations before parsing so external entities cannot load.
            require(!source.contains("<!DOCTYPE",true) && !source.contains("<!ENTITY",true)) { "同步目录 XML 不允许外部实体" }
            val factory=DocumentBuilderFactory.newInstance().apply { isNamespaceAware=true }
            val xml=factory.newDocumentBuilder().parse(ByteArrayInputStream(source.toByteArray()))
            val links=xml.getElementsByTagNameNS("DAV:","href")
            (0 until links.length).mapNotNull { index ->
                val url=dir.resolve(links.item(index).textContent) ?: return@mapNotNull null
                if(url.host!=dir.host || url.port!=dir.port || url.scheme!=dir.scheme || url.encodedPath.substringBeforeLast('/')!=dir.encodedPath.trimEnd('/')) return@mapNotNull null
                url.pathSegments.lastOrNull()?.takeIf(namePattern::matches)
            }.distinct()
        }
    }
    private fun read(r: Response): ByteArray {
        val body=requireNotNull(r.body)
        require(body.contentLength()<=BackupCodec.MAX_BYTES) { "同步数据超过 64 MB" }
        return body.byteStream().use { input ->
            val out=java.io.ByteArrayOutputStream(); val buffer=ByteArray(8192)
            while(true) { val n=input.read(buffer); if(n<0) break; require(out.size()+n<=BackupCodec.MAX_BYTES) { "同步数据超过 64 MB" }; out.write(buffer,0,n) }
            out.toByteArray()
        }
    }
    private fun validate(state: SyncState) {
        require(state.clock.size<=10000 && state.clock.values.all { it>0 }) { "同步时钟无效" }
        require(state.versions.size<=100000 && state.versions.map { it.revision }.distinct().size==state.versions.size) { "同步记录无效" }
        state.versions.forEach { v ->
            require(BackupCodec.validId(v.id) && v.clock.isNotEmpty() && v.clock.all { (k,n) -> n>0 && n<=(state.clock[k] ?: 0) }) { "同步版本无效" }
        }
    }
    private data class Download(val bytes: ByteArray,val etag: String?)

    private fun download(s: BackupSettings,url: HttpUrl): Download =
        client.newCall(request(url,s).header("Cache-Control","no-cache").get().build()).execute().use {
            require(it.isSuccessful) { "读取同步文件失败（${it.code}）" }
            Download(read(it),it.header("ETag")?.takeIf { tag -> tag.startsWith('"') && tag.endsWith('"') })
        }

    private fun decode(bytes: ByteArray, kind: String,password: String): SyncState {
        val envelope=json.decodeFromString<SyncEnvelope>(bytes.decodeToString())
        require(envelope.format==1 && envelope.kind==kind) { "同步格式不支持" }
        return json.decodeFromString<SyncState>(VaultStore.openText(envelope.encrypted,password)).also(::validate)
    }

    private fun encode(kind: String,state: SyncState,password: String): ByteArray {
        validate(state)
        val envelope=SyncEnvelope(kind=kind,encrypted=VaultStore.sealText(json.encodeToString(state),password))
        return json.encodeToString(envelope).toByteArray().also {
            require(it.size<=BackupCodec.MAX_BYTES) { "同步数据超过 64 MB" }
        }
    }

    private fun upload(context: Context,s: BackupSettings,url: HttpUrl,bytes: ByteArray,etag: String?,create: Boolean=false) {
        checkConfig(context,s)
        val builder=request(url,s)
        if(etag!=null) builder.header("If-Match",etag)
        if(create) builder.header("If-None-Match","*")
        client.newCall(builder.put(bytes.toRequestBody("application/json".toMediaType())).build()).execute().use {
            require(it.code!=412) { "云端文件已变化，请重新同步" }
            require(it.isSuccessful) { "上传同步数据失败（${it.code}）" }
        }
        require(bytes.contentEquals(download(s,url).bytes)) { "同步回读校验失败" }
    }

    /** Explicit rotation only. A mistyped password during ordinary sync must never rewrite the cloud. */
    internal suspend fun changePassword(context: Context,expected: BackupSettings,password: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(password.length>=6) { "新密码至少 6 位" }
            check(sameConfig(expected,Settings.value.backup)) { "设置已改变，请重新操作" }
            if(!expected.cloudSync) {
                Settings.updateBackup {
                    check(sameConfig(expected,it)) { "设置已改变，请重新操作" }
                    it.copy(vaultPassword=password)
                }
            } else {
                _status.value=_status.value.copy(running=true,message="正在核对同步文件…")
                try {
                    rotate(context.applicationContext,expected,prepareDirectory(expected),password)
                } catch(e: Exception) {
                    val current=Settings.value.backup
                    val reason=describe(e)+if(current.nextSyncPassword.isNotEmpty()) "。变更尚未完成，请在多设备同步中重试" else "。未修改本机备份密码"
                    if(current.cloudSync && scopeKey(current)==scopeKey(expected))
                        _status.value=_status.value.copy(running=false,message=reason)
                    throw IllegalStateException(reason,e)
                }
            }
        }
    }

    /** Preflight every file before writing. Keep both passwords protected on disk until all
     * files have been checked with the new one, so interrupted rotations can be resumed. */
    private fun rotate(context: Context,initial: BackupSettings,dir: HttpUrl,password: String): BackupSettings {
        checkConfig(context,initial)
        require(initial.nextSyncPassword.isEmpty() || initial.nextSyncPassword==password) { "请先完成上次密码变更" }
        val files=list(initial,dir)
        val plan=linkedMapOf<String,String>()
        for(name in files) {
            val data=download(initial,dir.newBuilder().addPathSegment(name).build())
            val kind=name.substringBefore('-')
            try {
                decode(data.bytes,kind,password) // already migrated, possibly on another device
            } catch(e: VaultPasswordException) {
                decode(data.bytes,kind,initial.vaultPassword)
                plan[name]=requireNotNull(data.etag) { "服务器未提供可靠的文件版本标识，不能安全变更同步密码" }
            }
        }
        var s=initial
        if(plan.isNotEmpty()) {
            Settings.updateBackup {
                checkConfig(context,initial)
                it.copy(nextSyncPassword=password)
            }
            s=initial.copy(nextSyncPassword=password)
            _status.value=_status.value.copy(running=true,message="正在更新同步密码…")
            for((name,etag) in plan) {
                val url=dir.newBuilder().addPathSegment(name).build()
                val latest=download(s,url)
                require(latest.etag==etag) { "云端文件已变化，请重试" }
                val kind=name.substringBefore('-')
                val state=decode(latest.bytes,kind,s.vaultPassword)
                upload(context,s,url,encode(kind,state,password),etag)
            }
        }
        val current=list(s,dir)
        require(current.containsAll(files)) { "云端文件已变化，请重试" }
        current.forEach { name ->
            decode(download(s,dir.newBuilder().addPathSegment(name).build()).bytes,name.substringBefore('-'),password)
        }
        Settings.updateBackup {
            checkConfig(context,s)
            it.copy(vaultPassword=password,nextSyncPassword="")
        }
        return s.copy(vaultPassword=password,nextSyncPassword="")
    }

    private fun exchange(context: Context,s: BackupSettings,kind: String,dir: HttpUrl,remoteFiles: List<String>) {
        val device=synchronized(lock(kind)) {
            val local=SyncMerge.reconcile(load(context,s,kind),snapshot(kind),Build.MODEL)
            DurableFiles.write(File(root(context),relative(s,kind)),encoded(local))
            local.device
        }
        var remote=SyncState()
        val ownName="$kind-$device.json"
        var ownState: SyncState?=null
        var etag: String?=null
        remoteFiles.forEach { name ->
            val data=download(s,dir.newBuilder().addPathSegment(name).build())
            val state=decode(data.bytes,kind,s.vaultPassword)
            if(name==ownName) { ownState=state; etag=data.etag }
            remote=SyncMerge.merge(remote,state)
        }
        val checkpoint=synchronized(lock(kind)) {
            checkConfig(context,s)
            val current=snapshot(kind)
            val local=SyncMerge.reconcile(load(context,s,kind),current,Build.MODEL)
            check(local.device==device) { "设备状态已改变，请重试" }
            val merged=SyncMerge.merge(local.state,remote)
            commit(context,s,kind,local.copy(state=merged),current)
            merged
        }
        // Compare what the server actually returned, including rollback to a valid older file.
        if(ownState==checkpoint) return
        val url=dir.newBuilder().addPathSegment(ownName).build()
        upload(context,s,url,encode(kind,checkpoint,s.vaultPassword),etag,create=ownState==null)
    }

    /** Called under the corresponding store lock, shared by ordinary sync and conflict resolution. */
    private fun commit(context: Context,s: BackupSettings,kind: String,local: LocalSyncState,current: Map<String,JsonElement>) {
        var values=SyncMerge.materialize(local.state,current)
        val waiting=if(kind=="docs") {
            val opened=com.kongye.docs.ui.editor.EditorSession.openIds()
            val deferred=opened.filterTo(mutableSetOf()) { values[it]!=current[it] }
            values=values.filterKeys { it !in opened }+current.filterKeys { it in opened }
            deferred
        } else _status.value.waiting
        apply(context,s,kind,local,values)
        synchronized(Settings) {
            checkConfig(context,s)
            _status.value=_status.value.copy(waiting=waiting)
            updateConflicts(kind,local.state)
        }
    }

    /** The downloaded copy is already durable. Closing a clean editor works even if offline. */
    internal fun editorClosed(id: String) {
        val s=Settings.value.backup
        if(!s.cloudSync || id !in _status.value.waiting) return
        val context=Repository.syncContext
        scope.launch {
            mutex.withLock {
                try {
                    synchronized(Repository) {
                        if(id !in _status.value.waiting) return@synchronized
                        checkConfig(context,s)
                        val current=snapshot("docs")
                        val local=SyncMerge.reconcile(load(context,s,"docs"),current,Build.MODEL)
                        commit(context,s,"docs",local,current)
                        val state=_status.value
                        if(!state.message.startsWith("同步失败")) _status.value=state.copy(message=outcome(state))
                    }
                } catch(e: Exception) {
                    if(sameConfig(s,Settings.value.backup)) _status.value=_status.value.copy(message="同步失败：文档 "+describe(e))
                }
            }
        }
    }

    private fun updateConflicts(kind: String,state: SyncState) {
        val conflicts=state.versions.groupBy { it.id }.filterValues { it.map { v->v.value }.distinct().size>1 }.map { (id,v) ->
            val value=v.firstOrNull { it.value!=null }?.value?.jsonObject
            val name=if(kind=="vault") value?.get("name")?.jsonPrimitive?.content else value?.get("item")?.jsonObject?.get("title")?.jsonPrimitive?.content
            SyncConflict(kind,id,name.orEmpty().ifEmpty { if(kind=="vault") "密码" else "文档" },v.map { SyncChoice(it.revision,it.device,it.time,it.value==null) })
        }
        _status.value=_status.value.copy(conflicts=_status.value.conflicts.filterNot { it.kind==kind }+conflicts)
    }
    fun resolve(context: Context,conflict: SyncConflict,revision: String) {
        scope.launch {
            runCatching { resolveLocal(context,conflict,revision) }
                .onSuccess { request(context) }
                .onFailure { e -> _status.value=_status.value.copy(message="处理失败：${describe(e)}") }
        }
    }

    internal suspend fun resolveLocal(context: Context,conflict: SyncConflict,revision: String) = mutex.withLock {
        val s=Settings.value.backup
        checkConfig(context,s)
        synchronized(lock(conflict.kind)) {
            val current=snapshot(conflict.kind)
            val local=SyncMerge.reconcile(load(context,s,conflict.kind),current,Build.MODEL)
            checkConfig(context,s)
            val latest=local.state.versions.filter { it.id==conflict.id }
            if(latest.map { it.revision }.toSet()!=conflict.versions.map { it.revision }.toSet()) {
                DurableFiles.write(File(root(context),relative(s,conflict.kind)),encoded(local))
                updateConflicts(conflict.kind,local.state)
                error("记录已变化，请重新查看各版本后再选择")
            }
            val choice=local.state.versions.single { it.id==conflict.id && it.revision==revision }
            val clock=local.state.clock.toMutableMap().apply { this[local.device]=Math.addExact(this[local.device] ?: 0,1L) }
            val versions=local.state.versions.filterNot { it.id==conflict.id }+
                SyncVersion(conflict.id,UUID.randomUUID().toString(),clock,choice.value,Build.MODEL,System.currentTimeMillis())
            val state=SyncState(clock,versions)
            commit(context,s,conflict.kind,local.copy(state=state),current)
        }
    }

    internal fun preview(context: Context,conflict: SyncConflict,revision: String): JsonElement? =
        synchronized(lock(conflict.kind)) {
            load(context,Settings.value.backup,conflict.kind).state.versions
                .single { it.id==conflict.id && it.revision==revision }.value
        }
}
