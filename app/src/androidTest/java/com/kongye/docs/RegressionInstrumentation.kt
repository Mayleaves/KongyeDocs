package com.kongye.docs

import android.app.Instrumentation
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import java.io.File
import com.kongye.docs.data.*
import android.app.job.JobScheduler
import kotlinx.coroutines.runBlocking

class RegressionInstrumentation : Instrumentation() {
    private var verifyPaths: Pair<String,String>?=null
    private var editorModels=false
    private var onlyVaultChangeBackups=false
    private var onlyFixedDav=false
    private var onlyUpdateStatus=false
    private var onlyV213=false
    private var onlyCats=false
    private var onlyCatMotion=false
    private var onlyShareExport=false
    private var onlyUi=false
    private var onlyEditor=false
    private var manualKeyboard=false
    private var onlyV214=false
    private var onlyDock=false
    private var onlyV215=false
    private var onlyToolbarCustomize=false
    private var onlyCommentHandoff=false
    private var onlyV217=false
    private var onlyV223=false
    private var onlyV224=false
    private var onlyV225=false
    private var onlyManualPassword=false
    private var onlyAutofillProbe=false
    private var v35Mode: String?=null
    private var onlyAssociationUi=false
    private var onlyAssociations=false
    private var onlyV300Data=false
    private var onlyV300=false
    private var onlyV33=false
    private var onlyV33Ui=false
    private var onlyV226=false
    private var onlyImageParagraph=false
    private var onlyCursor=false
    private var keyboardProtocol: String? = null
    private var universalIme: String? = null
    private var onlySelectionClipboard=false
    private var onlyKongyeClipboard=false
    private var onlyActualIme=false
    private var onlyCursorHandles=false
    private var probeArgs: Bundle?=null
    private var editor3512Mode: String?=null
    private var visual378=false
    private var visual379=false
    private var credentialSave=false
    private var newVaultUi=false
    private var onlySaveUi=false
    private var onlySortUi=false
    private var onlyCloudSync=false
    private var onlySyncUi=false
    private var foregroundToastCats=false
    private var editor34Args: Bundle?=null
    private var captureVaultScreenshots=true
    override fun onCreate(arguments: Bundle?) {
        onlyCatMotion=arguments?.getString("only")=="cat-motion"
        onlyShareExport=arguments?.getString("only")=="share-export"
        captureVaultScreenshots=arguments?.getString("noScreenshots")!="true"
        credentialSave=arguments?.getString("only")=="credential-save"; visual379=arguments?.getString("only")=="visual379"; visual378=arguments?.getString("only")=="visual378"; onlySortUi=arguments?.getString("only")=="vault-sort"; onlySaveUi=arguments?.getString("only")=="save-preview"; onlySyncUi=arguments?.getString("only")=="sync-ui"; newVaultUi=onlySyncUi || onlySortUi || onlySaveUi || arguments?.getString("only")=="new-vault-ui"; onlyCloudSync=arguments?.getString("only")=="cloud-sync"; foregroundToastCats=arguments?.getString("only")=="foreground-toast-cats"; editor3512Mode=arguments?.getString("only")?.takeIf { it in listOf("editor3512","editor3512-panel","editor3512-choice") }; onlyVaultChangeBackups=arguments?.getString("only")=="vault-change-backups"; onlyFixedDav=arguments?.getString("only")=="fixed-dav"; onlyUpdateStatus=arguments?.getString("only")=="update-status"; onlyAssociations=arguments?.getString("only") in listOf("associations","association-ui"); onlyAssociationUi=arguments?.getString("only")=="association-ui"; v35Mode=arguments?.getString("only")?.takeIf { it in listOf("v35","v35-history","v35-generator") }; onlyAutofillProbe=arguments?.getString("only")=="autofill-probe"; onlyManualPassword=arguments?.getString("only")=="manual-password"; if(arguments?.getString("only")=="editor34") editor34Args=arguments; if(arguments?.getString("only")=="ime-probe") probeArgs=arguments; onlyImageParagraph=arguments?.getString("only")=="image-paragraph"; universalIme=arguments?.getString("only")?.takeIf { it in listOf("universal-ime","universal-actual","ime-typing","pinyin") }; keyboardProtocol=arguments?.getString("only")?.takeIf { it in listOf("keyboard-protocol","keyboard-actual") }; onlyKongyeClipboard=arguments?.getString("only")=="kongye-clipboard"; onlySelectionClipboard=arguments?.getString("only")=="selection-clipboard"; onlyActualIme=arguments?.getString("only")=="actual-ime"; onlyCursorHandles=arguments?.getString("only")=="cursor-handles"; onlyCursor=arguments?.getString("only")=="cursor"; onlyV226=arguments?.getString("only")=="v226"; onlyV300Data=arguments?.getString("only")=="v3-data"; onlyV300=arguments?.getString("only")=="v3" || onlyV300Data; onlyV33=arguments?.getString("only")=="v33"; onlyV33Ui=arguments?.getString("only")=="v33-ui"; onlyV225=arguments?.getString("only")=="v225"; onlyV224=arguments?.getString("only")=="v224"; onlyV223=arguments?.getString("only")=="v223"; onlyToolbarCustomize=arguments?.getString("only")=="toolbar-customize"; onlyCommentHandoff=arguments?.getString("only")=="comment-handoff"; onlyV217=arguments?.getString("only")=="v217"; onlyDock=arguments?.getString("only")=="dock"; onlyV215=arguments?.getString("only")=="v215"; onlyV214=arguments?.getString("only")=="v214"; onlyV213=arguments?.getString("only")=="v213"; onlyCats=arguments?.getString("only")=="cats"; editorModels=arguments?.getString("only")=="editor-models"; if(arguments?.getString("only")=="verify-backups") verifyPaths=arguments.getString("before")!! to arguments.getString("after")!!; manualKeyboard=arguments?.getString("only")=="keyboard"; onlyUi=arguments?.getString("only")=="ui"; onlyEditor=arguments?.getString("only")=="editor"; super.onCreate(arguments); start() }
    private fun report(code: Int,bundle: Bundle) {
        File(targetContext.cacheDir,"regression-progress.txt").appendText(bundle.getString("stream").orEmpty())
        sendStatus(code,bundle)
    }
    override fun onStart() {
        File(targetContext.cacheDir,"regression-progress.txt").writeText("")
        // Wait for Application.onCreate before switching the repository to isolated fixtures.
        runOnMainSync { }
        var passed = 0
        try {
            if(credentialSave) {
                val check: (String)->Unit = { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                CredentialCaptureRegression.run(check)
                NewVaultUiRegression.run(this,saveOnly=true,captureScreenshots=captureVaultScreenshots,pass=check)
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed CREDENTIAL SAVE CHECKS PASSED\n") }); return
            }
            if(visual379) {
                VersionImageTopBarRegression.run(this) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed VERSION IMAGE AND TOP BAR CHECKS PASSED\n") }); return
            }
            if(visual378) {
                Visual378Regression.run(this) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed VISUAL CHECKS PASSED\n") }); return
            }
            if(newVaultUi) {
                NewVaultUiRegression.run(this,saveOnly=onlySaveUi,sortOnly=onlySortUi,syncOnly=onlySyncUi,captureScreenshots=captureVaultScreenshots) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed NEW VAULT UI CHECKS PASSED\n") })
                return
            }
            if(onlyCloudSync) {
                CloudSyncRegression.run(this) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed CLOUD SYNC CHECKS PASSED\n") })
                return
            }
            if(foregroundToastCats) {
                ForegroundToastCatRegression.run(this) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed FOREGROUND TOAST AND CAT CHECKS PASSED\n") })
                return
            }
            if (onlyVaultChangeBackups) {
                VaultChangeBackupRegression.run(this) { name ->
                    passed++
                    report(0, Bundle().apply { putString("stream", "PASS $name\n") })
                }
                finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "VAULT CHANGE BACKUP CHECKS PASSED\n") })
                return
            }
            if (onlyFixedDav) {
                FixedDavRegression.run(this) { name ->
                    passed++
                    report(0, Bundle().apply { putString("stream", "PASS $name\n") })
                }
                finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "FIXED DAV CHECKS PASSED\n") })
                return
            }
            if (onlyUpdateStatus) {
                UpdateStatusRegression.run(this) { name ->
                    passed++
                    report(0, Bundle().apply { putString("stream", "PASS $name\n") })
                }
                finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "UPDATE STATUS CHECKS PASSED\n") })
                return
            }
            if(onlyAssociations) {AssociationRegression.run(this,onlyAssociationUi);finish(Activity.RESULT_OK,Bundle().apply {putString("stream","ASSOCIATION CHECKS PASSED\n")});return}
            if(v35Mode!=null) { V35Regression.run(this,when(v35Mode) { "v35-history" -> "history"; "v35-generator" -> "generator"; else -> null }) { name -> passed++;report(0,Bundle().apply { putString("stream","PASS $name\n") }) };finish(Activity.RESULT_OK,Bundle().apply { putString("stream","V35 CHECKS DONE\n") });return }
            if(onlyAutofillProbe) { AutofillProbe.run(this); finish(Activity.RESULT_OK,Bundle().apply { putString("stream","AUTOFILL PROBE DONE\n") }); return }
            if (onlyManualPassword) {
                ManualPasswordRegression.run(this)
                finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "MANUAL PASSWORD AND KEYBOARD UI TESTS PASSED\n") })
                return
            }
            verifyPaths?.let { (before,after) ->
                val valid=Regex("^/sdcard/空叶文档备份-[0-9]{8}-[0-9]{6}\\.json$")
                check(valid.matches(before) && valid.matches(after))
                val activity=startTestActivity(this,targetContext)
                val files=listOf(File(targetContext.cacheDir,"verify-before.json"),File(targetContext.cacheDir,"verify-after.json"))
                try {
                    listOf(before,after).zip(files).forEach { (source,target) ->
                        uiAutomation.executeShellCommand("cat $source").use { fd ->
                            java.io.FileInputStream(fd.fileDescriptor).use { input -> target.outputStream().use { input.copyTo(it,65536) } }
                        }
                        check(target.length() in 1..BackupCodec.MAX_BYTES.toLong())
                    }
                    val result=VerifyUpgradeStream.verify(files[0].path,files[1].path)
                    finish(Activity.RESULT_OK,Bundle().apply { putString("stream",result) })
                } finally {
                    files.forEach { it.delete() }
                    runOnMainSync { activity.finish() }
                }
                return
            }
            if(onlyToolbarCustomize) {
                val reportPass: (String)->Unit = { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                ToolbarCustomizeRegression.run(this,targetContext,reportPass)
                CommentHandoffRegression.run(this,targetContext,reportPass)
                V217Regression.run(this,targetContext,reportPass)
                DockUiRegression.run(this,targetContext,reportPass)
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed TOOLBAR CUSTOMIZE TESTS PASSED\n") })
                return
            }
            if(onlyCommentHandoff) {
                val reportPass: (String)->Unit = { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                CommentHandoffRegression.run(this,targetContext,reportPass)
                V217Regression.run(this,targetContext,reportPass)
                DockUiRegression.run(this,targetContext,reportPass)
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed COMMENT HANDOFF TESTS PASSED\n") })
                return
            }
            if(editor3512Mode!=null) {
                Editor3512Regression.run(this,panelsOnly=editor3512Mode!="editor3512",choicesOnly=editor3512Mode=="editor3512-choice") { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed EDITOR 3.5.12 CHECKS PASSED\n") })
                return
            }
            if(editor34Args!=null) {
                Editor34Regression.run(this) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed EDITOR 3.4 CHECKS PASSED\n") })
                return
            }
            if(probeArgs!=null) {
                ImeProbe.run(this,probeArgs)
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","PROBE DONE\n") })
                return
            }
            if(onlyImageParagraph) {
                ImageParagraphRegression.runChecks(this) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed IMAGE AND PARAGRAPH CHECKS PASSED\n") })
                return
            }
            if(universalIme != null) {
                UniversalImeRegression.run(this,targetContext,actual=universalIme=="universal-actual",typingOnly=universalIme=="ime-typing",pinyinOnly=universalIme=="pinyin") { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed UNIVERSAL IME CHECKS PASSED\n") })
                return
            }
            if(keyboardProtocol != null) {
                KeyboardEditorProtocolRegression.run(this,targetContext,actualKeyboard=keyboardProtocol=="keyboard-actual") { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed KEYBOARD PROTOCOL CHECKS PASSED\n") })
                return
            }
            if(onlyKongyeClipboard) {
                SelectionClipboardRegression.run(this,targetContext,actualKeyboard=true) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed ACTUAL KONGYE CLIPBOARD CHECKS PASSED\n") })
                return
            }
            if(onlySelectionClipboard) {
                SelectionClipboardRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed SELECTION CLIPBOARD TESTS PASSED\n") })
                return
            }
            if(onlyActualIme) {
                ActualImeRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed ACTUAL IME PANEL TESTS PASSED\n") })
                return
            }
            if(onlyCursorHandles) {
                CursorHandleRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed CURSOR HANDLE TESTS PASSED\n") })
                return
            }
            if(onlyCursor) {
                CursorNavigationRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed CURSOR TESTS PASSED\n") })
                return
            }
            if(onlyV33Ui) {
                V33Regression.runUi(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V3.3 UI TESTS PASSED\n") })
                return
            }
            if(onlyV33) {
                V33Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V3.3 TESTS PASSED\n") })
                return
            }
            if(onlyV226) {
                V226Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.26 TESTS PASSED\n") })
                return
            }
            if(onlyV300) {
                V300Regression.run(this,targetContext,onlyV300Data) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V3.0 TESTS PASSED\n") })
                return
            }
            if(onlyV225) {
                V225Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.25 TESTS PASSED\n") })
                return
            }
            if(onlyV224) {
                V224Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.24 TESTS PASSED\n") })
                return
            }
            if(onlyV223) {
                V223Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.23 TESTS PASSED\n") })
                return
            }
            if(onlyV217) {
                V217Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.17 TESTS PASSED\n") })
                return
            }
            if(onlyDock) {
                DockUiRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed DOCK UI TESTS PASSED\n") })
                return
            }
            if(onlyV215) {
                V215Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.15 TESTS PASSED\n") })
                return
            }
            if(onlyV214) {
                V214Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.14 TESTS PASSED\n") })
                return
            }
            if(onlyV213) {
                V213Regression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed V2.13 TESTS PASSED\n") })
                return
            }
            if(onlyShareExport) {
                ShareExportRegression.run(this) { name -> passed++; report(0, Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK, Bundle().apply { putString("stream","ALL $passed SHARE EXPORT CHECKS PASSED\n") })
                return
            }
            if(onlyCatMotion) {
                CatMotionRegression.run(targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed CAT MOTION CHECKS PASSED\n") })
                return
            }
            if(onlyCats) {
                CatUiRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed CAT UI TESTS PASSED\n") })
                return
            }
            if(editorModels) {
                val root=File(targetContext.filesDir,"editor-models-${System.currentTimeMillis()}")
                val fixture=object: ContextWrapper(targetContext) {
                    override fun getFilesDir()=root.apply { mkdirs() }
                    override fun getApplicationContext(): Context=this
                }
                try {
                    var result: Result<Unit>?=null
                    runOnMainSync { result=runCatching {
                        FeatureRegression.run(fixture,"whole-article-actions")
                        FeatureRegression.run(fixture,"empty-list-backspace")
                        V27Regression.run(fixture,targetContext,"spanning-selection-cut-undo-format")
                    } }
                    result!!.getOrThrow()
                    finish(Activity.RESULT_OK,Bundle().apply { putString("stream","PASS whole-body undo/redo, title protection, empty list deletion, cross-paragraph formatting and comment restoration\n") })
                } finally { runOnMainSync { Settings.init(targetContext); Repository.init(targetContext) } }
                return
            }
            if(manualKeyboard) {
                FeatureUiRegression.run(this,targetContext,manualKeyboard=true,passed={})
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","MANUAL KEYBOARD FIXTURE CLOSED\n") }); return
            }
            if(onlyUi || onlyEditor) {
                if (!onlyEditor) V27UiRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                FeatureUiRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                finish(Activity.RESULT_OK,Bundle().apply { putString("stream","ALL $passed UI TESTS PASSED\n") })
                return
            }
            val suite = File(targetContext.filesDir, "regression-${System.currentTimeMillis()}").apply { mkdirs() }
            fun isolated(root: File) = object : ContextWrapper(targetContext) {
                override fun getFilesDir(): File = root.apply { mkdirs() }
                override fun getApplicationContext(): Context = this
            }
            RegressionCases.names.forEach { name ->
                val root=File(suite,name).apply { mkdirs() }
                RegressionCases.run(isolated(root), name)
                passed++
                report(0, Bundle().apply { putString("stream", "PASS $name\n") })
                if(name=="full-backup") {
                    val original=BackupCodec.decode(Repository.exportBackup())
                    val text=Repository.exportBackup()
                    val fresh=isolated(File(suite,"fresh-restore"))
                    Settings.init(fresh); Repository.init(fresh)
                    Repository.importBackup(text)
                    val restored=BackupCodec.decode(Repository.exportBackup())
                    check(original.docs.all { restored.docs[it.key]==it.value })
                    check(original.templates.all { restored.templates[it.key]==it.value })
                    check(original.exportFiles.all { restored.exportFiles[it.key]==it.value })
                    check(original.images.all { restored.images[it.key]==it.value })
                    passed++
                    report(0,Bundle().apply { putString("stream","PASS fresh-full-restore\n") })
                }
            }
            FeatureRegression.names.forEach { name ->
                val fixture=isolated(File(suite,name))
                var result: Result<Unit>?=null
                runOnMainSync { result=runCatching { FeatureRegression.run(fixture,name) } }
                result!!.getOrThrow()
                passed++
                report(0,Bundle().apply { putString("stream","PASS $name\n") })
            }
            V27Regression.names.forEach { name ->
                val fixture=isolated(File(suite,name))
                var result: Result<Unit>?=null
                runOnMainSync { result=runCatching { V27Regression.run(fixture,targetContext,name) } }
                result!!.getOrThrow()
                passed++
                report(0,Bundle().apply { putString("stream","PASS $name\n") })
            }
            val timestampContext=isolated(File(suite,"local-version-time-roundtrip"))
            var timestampResult: Result<Unit>?=null
            runOnMainSync { timestampResult=runCatching { V29Regression.timestampRoundtrip(timestampContext) } }
            timestampResult!!.getOrThrow()
            passed++
            report(0,Bundle().apply { putString("stream","PASS local-version-and-comment-times-survive-reload-and-legacy-migration\n") })
            V28Regression.names.forEach { name ->
                V28Regression.run(targetContext,name)
                passed++
                report(0,Bundle().apply { putString("stream","PASS $name\n") })
            }
            val davContext=isolated(File(suite,"dav"))
            Settings.init(davContext); Repository.init(davContext)
            MockDav().use { server ->
                Settings.updateBackup { it.copy(davUrl="http://127.0.0.1:${server.port}/",davDir="backup",davEnabled=true) }
                runBlocking { check(AutoBackup.testDav(Settings.value.backup).startsWith("连接失败")) }
                Settings.updateBackup { it.copy(allowInsecureDav=true) }
                repeat(4) { server.files[AutoBackup.PREFIX+"20000101-00000$it.json"]="OLD".toByteArray() }
                server.tamper.set(true)
                runBlocking { AutoBackup.runScheduled(davContext) }
                check(Settings.value.backup.davError.isNotEmpty() && Settings.value.backup.lastDav==0L && server.deletes.get()==0)
                server.tamper.set(false)
                runBlocking { AutoBackup.runScheduled(davContext) }
                check(Settings.value.backup.davError.isEmpty() && Settings.value.backup.lastDav>0L && server.deletes.get()>0)
                check(server.files.values.any { runCatching { BackupCodec.decode(it.toString(Charsets.UTF_8)) }.isSuccess })
                BackupJobService.schedule(davContext)
                val scheduler=targetContext.getSystemService(JobScheduler::class.java)
                val job=scheduler.getPendingJob(2201)
                check(job!=null && job.isPersisted && job.intervalMillis==15*60*1000L)
                scheduler.cancel(2201)
                val filesBefore=server.files.keys.toSet()
                val last=System.currentTimeMillis()-4*60_000L
                Settings.updateBackup { it.copy(lastDav=last,davIntervalHours=24,lastDavRevision=-1) }
                Repository.createDoc(null,"frequency changed",DocContent(listOf(Block(text="new content"))))
                runBlocking { AutoBackup.runScheduled(davContext) }
                check(server.files.keys.toSet()==filesBefore && Settings.value.backup.lastDav==last)
                passed++
                report(0,Bundle().apply { putString("stream","PASS dav-no-backup-after-four-minutes-with-new-revision\n") })
            }
            passed++
            report(0,Bundle().apply { putString("stream","PASS dav-readback-retention-and-persistent-job\n") })
            V27UiRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
                FeatureUiRegression.run(this,targetContext) { name -> passed++; report(0,Bundle().apply { putString("stream","PASS $name\n") }) }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "ALL $passed REGRESSION TESTS PASSED\n") })
        } catch (error: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply { putString("stream", "FAILED after $passed tests: ${error.stackTraceToString()}\n") })
        }
    }
}
