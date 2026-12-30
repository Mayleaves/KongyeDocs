package com.kongye.docs

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.activity.compose.setContent
import com.kongye.docs.ui.DocShareSheet
import com.kongye.docs.ui.screens.ImagePreviewScreen
import com.kongye.docs.ui.theme.KongyeTheme
import com.kongye.docs.data.*
import com.kongye.docs.render.DocRenderer
import com.kongye.docs.ui.ShareKind
import com.kongye.docs.ui.shareDoc
import java.io.File
import kotlinx.coroutines.runBlocking

@Suppress("DEPRECATION")
internal object ShareExportRegression {
    fun run(inst: Instrumentation, pass: (String) -> Unit) {
        val context = inst.targetContext
        val fixture = object : ContextWrapper(context) {
            val root = File(context.filesDir, "export-${newId()}").apply { mkdirs() }
            lateinit var sent: Intent
            override fun getFilesDir() = root
            override fun getApplicationContext(): Context = this
            override fun startActivity(intent: Intent) {
                sent = requireNotNull(intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            }
        }
        val out = File(context.getExternalFilesDir(null), "export-test").apply { mkdirs() }
        val title = "长文分享"
        val first = Block(text = "分享图片与 TXT 文件，测试中文和 English。")
        val blocks = listOf(first, Block(type=BlockType.TODO, text="核对清晰度", checked=true),
            Block(type=BlockType.TABLE, table=listOf(listOf("项目","结果"),listOf("中文","正常"))),
            Block(text="长段落跨越多个分段，检查文字和换行。".repeat(65))) +
            List(380) { Block(text = "第 ${it+1} 行　春风又绿江南岸。") } + Block(text="末尾 🙂")
        val doc = DocContent(blocks)
        try {
            Repository.init(fixture)
            val item = Repository.createDoc(null,title,doc)
            shareDoc(fixture,item.id,ShareKind.TXT)
            val send = fixture.sent
            val uri = requireNotNull(send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            check(send.action == Intent.ACTION_SEND && send.type == "text/plain")
            check(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            check(uri.scheme == "content" && uri.lastPathSegment == "$title.txt")
            val text = "$title\n\n" + doc.plainText()
            check(context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } == text)
            val record = Repository.exports.value.first()
            check(record.textAsFile && Repository.exportFile(record).readText() == text)
            pass("TXT file attachment, UTF-8, checklist, table and download copy")
            shareDoc(fixture,item.id,ShareKind.TEXT)
            check(fixture.sent.getStringExtra(Intent.EXTRA_TEXT) == text && !Repository.exports.value.first().textAsFile)
            pass("inline text sharing remains available")

            val short = DocRenderer.prepare(title, DocContent(listOf(first)), 1240, "")
            val image = DocRenderer.prepare(title, doc, 1240, "文末落款")
            check(image.height > 40000 && image.width == short.width && short.height == 1240)
            val file = File(out,"long.png")
            runBlocking { file.outputStream().use { image.writePng(it) } }
            Repository.recordExport(ExportKind.IMAGE, "long.png", false, item.id, source=file)
            val copy = Repository.exportFile(Repository.exports.value.first())
            val decoder = requireNotNull(BitmapRegionDecoder.newInstance(copy.path, false))
            try {
                check(decoder.width == 1240 && decoder.height == image.height)
                pass("single PNG ${decoder.width} x ${decoder.height} in downloads")
                fun compare(y: Int, h: Int, expected: Bitmap, label: String) {
                    val actual = requireNotNull(decoder.decodeRegion(Rect(0,y,1240,y+h),null))
                    File(out,"$label.png").outputStream().use { actual.compress(Bitmap.CompressFormat.PNG,100,it) }
                    val a = IntArray(actual.width)
                    val b = IntArray(expected.width)
                    for (row in 0 until h) {
                        actual.getPixels(a,0,a.size,0,row,a.size,1)
                        expected.getPixels(b,0,b.size,0,row,b.size,1)
                        check(a.contentEquals(b)) {
                            val x = a.indices.first { a[it] != b[it] }
                            "$label differs at $x,${y + row}: ${a[x]} vs ${b[x]}"
                        }
                    }
                    actual.recycle()
                    expected.recycle()
                }
                compare(0, 320, short.tile(0,320), "top")
                pass("first paragraph identical to short document")
                compare(720,2500,image.tile(720,2500),"seams")
                compare(image.height-680,680,image.tile(image.height-680,680),"footer")
                pass("cross-strip text, final lines and footer match direct rendering")
            } finally {
                decoder.recycle()
            }
            val activity = startTestActivity(inst, context)
            try {
                val auto = inst.uiAutomation
                fun capture(name: String) {
                    inst.waitForIdleSync()
                    Thread.sleep(650)
                    val shot = requireNotNull(auto.takeScreenshot())
                    File(out, name).outputStream().use { shot.compress(Bitmap.CompressFormat.PNG,100,it) }
                    shot.recycle()
                }
                val cache = File(context.cacheDir, "share/$title.png")
                val started = System.currentTimeMillis()
                inst.runOnMainSync {
                    activity.setContent { KongyeTheme { ImagePreviewScreen(item.id) } }
                }
                while (cache.lastModified() < started && System.currentTimeMillis() - started < 20000) Thread.sleep(100)
                check(cache.lastModified() >= started)
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(cache.path, bounds)
                check(bounds.outWidth >= 1080 && bounds.outHeight > 16000)
                capture("preview.png")
                pass("preview generated shareable ${bounds.outWidth} x ${bounds.outHeight} PNG")
                inst.runOnMainSync {
                    activity.setContent {
                        KongyeTheme {
                            ImagePreviewScreen(item.id)
                            DocShareSheet(item.id, onDismiss = {})
                        }
                    }
                }
                capture("sheet.png")
                auto.serviceInfo = auto.serviceInfo.apply {
                    flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                }
                fun containsTxt(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
                    if (node.text?.toString() == "分享为 TXT" && node.isVisibleToUser) return true
                    return (0 until node.childCount).any { node.getChild(it)?.let(::containsTxt) == true }
                }
                auto.clearCache()
                check(auto.windows.mapNotNull { it.root }.any { it.packageName == context.packageName && containsTxt(it) })
                pass("share sheet contains TXT")
            } finally {
                inst.runOnMainSync { activity.finish() }
            }
        } finally {
            Repository.init(context)
        }
    }
}
