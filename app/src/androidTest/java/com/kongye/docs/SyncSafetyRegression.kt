package com.kongye.docs

import android.app.Instrumentation
import android.content.Context
import com.kongye.docs.data.*
import com.kongye.docs.ui.editor.EditorSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** The same interleavings as the 3.7.12 failure probes, with independent device directories. */
internal object SyncSafetyRegression {
    suspend fun run(inst: Instrumentation, a: Context, b: Context, c: Context, pass: (String)->Unit) {
        val password="fixture-original-3713"
        val replacement="fixture-replacement-3713"
        fun activate(ctx: Context) { Settings.init(ctx); Repository.init(ctx) }
        fun offline() { Settings.updateBackup { it.copy(cloudSync=false,davUrl="") } }
        fun fresh(ctx: Context) {
            activate(ctx); offline()
            Repository.items.value.toList().forEach { Repository.destroy(it.id) }
        }
        MockDav(fullPaths=true).use { dav ->
            val url="http://127.0.0.1:${dav.port}/"
            fun enable(pw: String=password) {
                Settings.updateBackup { it.copy(cloudSync=true,davUrl=url,davUser="test",
                    davPassword="test",allowInsecureDav=true,vaultPassword=pw) }
            }
            suspend fun sync(ctx: Context,pw: String=password,fail: Boolean=false,stay: Boolean=false): CloudSyncStatus {
                enable(pw)
                CloudSync.run(ctx)
                val result=CloudSync.status.value
                check(result.message.startsWith("同步失败")==fail && (fail || result.lastSuccess>0)) { result.message }
                AutoBackup.flushVaultBackups(ctx)
                if(!stay) offline()
                return result
            }
            fun puts()=dav.requests.count { it.first=="PUT" && "/sync-v1/" in it.second }
            fresh(a)
            val id=newId()
            VaultStore.save(VaultEntry(id=id,type=VaultType.PASSWORD,name="original",password="v1"))
            val folder=Repository.createFolder(null,"folder")
            val doc=Repository.createDoc(folder.id,"v1")
            sync(a)
            val vault=dav.files.keys.single { it.contains("/vault-") }
            val docs=dav.files.keys.single { it.contains("/docs-") }
            val oldVault=dav.files.getValue(vault)
            val oldDocs=dav.files.getValue(docs)
            VaultStore.save(VaultStore.get(id)!!.copy(password="v2"))
            Repository.rename(doc.id,"v2")
            sync(a)
            dav.files[vault]=oldVault
            dav.files[docs]=oldDocs
            val before=puts()
            sync(a)
            check(puts()==before+2)
            sync(a)
            check(puts()==before+2)
            fresh(b); sync(b)
            check(VaultStore.get(id)?.password=="v2" && Repository.get(doc.id)?.title=="v2")
            check(Repository.get(doc.id)?.parentId==folder.id)
            pass("repair-rolled-back-vault-and-docs-then-no-redundant-put-and-fresh-peer-reads-latest")

            val draft=VaultStore.get(id)!!
            activate(a); VaultStore.save(VaultStore.get(id)!!.copy(password="v3"))
            Repository.trash(folder.id); sync(a)
            activate(b); sync(b)
            check(!Repository.isAlive(Repository.get(doc.id)!!))
            check(!VaultStore.saveDraft(draft,draft.copy(password="different")))
            check(runCatching { VaultStore.deleteIfUnchanged(draft) }.isFailure)
            check(VaultStore.saveDraft(draft,draft.copy(name="renamed")))
            check(VaultStore.get(id)?.password=="v3")
            Repository.restore(folder.id); sync(b); activate(a); sync(a)
            check(Repository.isAlive(Repository.get(doc.id)!!))
            val current=VaultStore.get(id)!!
            check(current.password=="v3" && current.name=="renamed")
            val removed=VaultStore.add(current.copy(id=newId()))
            VaultStore.delete(removed.id)
            check(!VaultStore.saveDraft(removed,removed.copy(name="stale")) && VaultStore.get(removed.id)==null)
            pass("draft-preserves-new-password-rejects-overlap-and-deletion-folder-trash-restore")

            Repository.rename(doc.id,"remote")
            val good=dav.files.getValue(vault)
            dav.files[vault]="invalid".toByteArray()
            val partial=sync(a,fail=true)
            check("密码" in partial.message && dav.files.getValue(vault).decodeToString()=="invalid")
            activate(b)
            inst.runOnMainSync { EditorSession.obtain(doc.id,false) }
            val waiting=sync(b,fail=true,stay=true)
            check(doc.id in waiting.waiting && Repository.get(doc.id)?.title=="v2")
            val count=dav.requests.size
            inst.runOnMainSync { check(EditorSession.closeDocument(doc.id)) }
            withTimeout(10000) { while(Repository.get(doc.id)?.title!="remote" || doc.id in CloudSync.status.value.waiting) delay(50) }
            check(dav.requests.size==count && CloudSync.status.value.message.startsWith("同步失败"))
            dav.files[vault]=good
            sync(b)
            pass("damaged-vault-does-not-block-docs-open-editor-deferred-then-applied-offline")

            activate(a)
            VaultStore.save(VaultStore.get(id)!!.copy(password="left"))
            sync(a)
            activate(b)
            VaultStore.save(VaultStore.get(id)!!.copy(password="right"))
            val stale=sync(b,stay=true).conflicts.single { it.id==id }
            val pick=stale.versions.single { CloudSync.preview(b,stale,it.revision)?.toString()?.contains("left")==true }
            offline()
            VaultStore.save(VaultStore.get(id)!!.copy(account="later"))
            enable()
            check(runCatching { CloudSync.resolveLocal(b,stale,pick.revision) }.exceptionOrNull()?.message?.contains("已变化")==true)
            val refreshed=CloudSync.status.value.conflicts.single { it.id==id }
            check(VaultStore.get(id)?.account=="later" && refreshed.versions.size==2)
            val selected=refreshed.versions.single { CloudSync.preview(b,refreshed,it.revision)?.toString()?.contains("later")==true }
            CloudSync.resolveLocal(b,refreshed,selected.revision)
            sync(b); activate(a)
            check(sync(a,stay=true).conflicts.isEmpty() && VaultStore.get(id)?.account=="later")
            pass("outdated-conflict-choice-rejected-and-newer-draft-selected-and-propagated")

            Settings.updateBackup { it.copy(vaultPassword="") }
            val n=dav.requests.size
            CloudSync.run(a)
            check(!Settings.value.backup.cloudSync && CloudSync.status.value.lastSuccess==0L &&
                CloudSync.status.value.message!="已同步" && dav.requests.size==n)
            activate(a)
            check(!Settings.value.backup.cloudSync)
            enable()
            pass("clearing-password-disables-sync-and-clears-stale-success-across-restart")

            val beforeChange=puts()
            dav.omitEtag.set(true)
            check(runCatching { CloudSync.changePassword(a,Settings.value.backup,replacement) }.isFailure)
            check(Settings.value.backup.vaultPassword==password && Settings.value.backup.nextSyncPassword.isEmpty())
            dav.omitEtag.set(false)
            dav.files[vault]="broken".toByteArray()
            check(runCatching { CloudSync.changePassword(a,Settings.value.backup,replacement) }.isFailure)
            check(puts()==beforeChange)
            dav.files[vault]=good
            sync(a,stay=true)
            pass("password-change-preflight-stops-before-writing-on-missing-etag-or-corruption")

            dav.failConditionalAt.set(dav.conditionalPuts.get()+2)
            check(runCatching { CloudSync.changePassword(a,Settings.value.backup,replacement) }.isFailure)
            check(Settings.value.backup.vaultPassword==password && Settings.value.backup.nextSyncPassword==replacement)
            check(listOf("settings.json","settings.json.bak").none { name ->
                val raw=File(a.filesDir,name).readText()
                raw.contains(replacement) || raw.contains(password)
            })
            activate(a)
            check(Settings.value.backup.nextSyncPassword==replacement)
            CloudSync.run(a)
            check(CloudSync.status.value.lastSuccess>0) { CloudSync.status.value.message }
            check(Settings.value.backup.vaultPassword==replacement && Settings.value.backup.nextSyncPassword.isEmpty())
            offline()
            activate(b); enable()
            val migrated=puts()
            CloudSync.run(b)
            check(CloudSync.status.value.message.startsWith("同步失败") && puts()==migrated)
            CloudSync.changePassword(b,Settings.value.backup,replacement)
            check(puts()==migrated)
            sync(b,replacement)
            fresh(c); sync(c,replacement)
            check(VaultStore.get(id)?.account=="later" && Repository.get(doc.id)?.title=="remote")
            pass("password-rotation-resumes-after-412-and-restart-other-device-adopts-and-fresh-device-reads")

            enable(replacement)
            val start=puts()
            Repository.rename(doc.id,"automatic-1")
            Repository.rename(doc.id,"automatic-2")
            withTimeout(30000) { while(CloudSync.status.value.lastSuccess==0L) delay(100) }
            check(puts()==start+1)
            offline()
            activate(a)
            inst.runOnMainSync { EditorSession.obtain(doc.id,false) }
            val pending=sync(a,replacement,stay=true)
            check(doc.id in pending.waiting && pending.message.contains("关闭"))
            inst.runOnMainSync { check(EditorSession.closeDocument(doc.id)) }
            withTimeout(10000) { while(CloudSync.status.value.message!="已同步") delay(50) }
            check(Repository.get(doc.id)?.title=="automatic-2")
            offline()
            activate(c)
            pass("rapid-edits-debounce-one-upload-and-clean-editor-close-applies-without-another-sync")
        }
        stressAndRecover(c,pass)
    }

    private fun stressAndRecover(ctx: Context,pass: (String)->Unit) {
        val doc=Repository.createDoc(null,"race")
        val vault=VaultStore.syncSnapshot()
        val start=CountDownLatch(1)
        val error=AtomicReference<Throwable?>()
        val writer=thread(name="Sync-write-regression") {
            try {
                start.await()
                repeat(24) { VaultStore.applySync(vault,"cloud-sync/test/vault.json" to ByteArray(4096)) }
            } catch(e: Throwable) { error.set(e) }
        }
        start.countDown()
        try {
            repeat(24) { Repository.saveDoc(doc.id,"revision $it",DocContent(listOf(Block(text="body $it")))) }
        } finally { writer.join(60000) }
        check(!writer.isAlive && !Repository.isReadOnly)
        error.get()?.let { throw it }
        Repository.init(ctx)
        check(Repository.get(doc.id)?.title=="revision 23" && Repository.loadDoc(doc.id).blocks.single().text=="body 23")
        check(VaultStore.syncSnapshot()==vault && !File(ctx.filesDir,".transaction").exists())
        pass("concurrent-document-and-vault-writes-complete-and-survive-reopen")

        val journal=File(ctx.filesDir,".transaction")
        val saved=File(journal,"old/vault/vault.json")
        saved.parentFile!!.mkdirs()
        val target=File(ctx.filesDir,"vault/vault.json")
        target.copyTo(saved)
        VaultStore.save(VaultEntry(type=VaultType.PASSWORD,name="uncommitted"))
        File(journal,"journal.json").writeText("""{"entries":[{"path":"vault/vault.json","existed":true}]}""")
        Repository.init(ctx)
        check(!journal.exists() && VaultStore.syncSnapshot()==vault && !Repository.isReadOnly)
        pass("interrupted-vault-journal-rolled-back-before-loading-either-store")
    }
}
