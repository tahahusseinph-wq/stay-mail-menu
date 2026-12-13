package com.meel.pos

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meel.pos.data.Extra
import com.meel.pos.data.GitHubRepo
import com.meel.pos.data.Keys
import com.meel.pos.data.LocalStore
import com.meel.pos.data.MenuFile
import com.meel.pos.data.MenuItem
import com.meel.pos.data.MenuOps
import com.meel.pos.data.Prefs
import com.meel.pos.data.Reports
import com.meel.pos.data.Sale
import com.meel.pos.data.SaleLine
import com.meel.pos.data.Summary
import com.meel.pos.data.bumpDataVersion
import com.meel.pos.data.newItemId
import com.meel.pos.image.Cutout
import com.meel.pos.print.Printer
import com.meel.pos.print.Receipt
import com.meel.pos.print.ReceiptBlock
import com.meel.pos.print.ReceiptTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Holds the menu, the cart, sales and background work for all screens. */
class AppState(app: Application) : AndroidViewModel(app) {
    private val ctx: Application get() = getApplication()
    val prefs = Prefs(app)
    val store = LocalStore(app)

    var menu by mutableStateOf<MenuFile?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
    var foundPrinters by mutableStateOf<List<String>>(emptyList())
        private set
    var cutPreview by mutableStateOf<Bitmap?>(null)
        private set
    var pendingCount by mutableIntStateOf(store.pendingOps().size)
        private set
    var sales by mutableStateOf<List<Sale>>(store.sales())
        private set
    var unlocked by mutableStateOf(false)
        private set
    var staff by mutableStateOf(prefs.get(Keys.STAFF_CURRENT))
        private set

    // Cart and checkout state
    val cart = mutableStateMapOf<String, Int>()
    val notes = mutableStateMapOf<String, String>()

    /** Add-ons saved in Settings (milk, extra shot...). */
    var extras by mutableStateOf<List<Extra>>(Extra.parse(prefs.get(Keys.EXTRAS)))
        private set

    /** Add-ons chosen for each cart line. Each one is charged per unit of that line. */
    val lineExtras = mutableStateMapOf<String, List<Extra>>()
    var discountText by mutableStateOf("")
    var discountPercent by mutableStateOf(false)
    var method by mutableStateOf("cash")
    var receivedText by mutableStateOf("")
    var withBarista by mutableStateOf(false)

    /** Last menu from GitHub, without the queued changes applied. */
    private var remoteJs: String? = null

    /** Only one publish at a time, so the same change is never sent twice. */
    private val syncLock = Mutex()

    init {
        remoteJs = store.cachedMenu()
        if (remoteJs != null) refreshDisplay()
        viewModelScope.launch { quietSetup() }
    }

    private fun repo() = GitHubRepo(
        prefs.get(Keys.OWNER),
        prefs.get(Keys.REPO),
        prefs.get(Keys.BRANCH),
        prefs.get(Keys.TOKEN),
    )

    /** Quiet background action: no progress bar. */
    private fun launchTask(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) notice = success
            } catch (e: Exception) {
                notice = e.message ?: e.javaClass.simpleName
            }
        }
    }

    /** Work the user waits for (refresh, photo cutout): shows the progress bar. */
    private fun launchBusy(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try {
                block()
                if (success != null) notice = success
            } catch (e: Exception) {
                notice = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    // ---------- Menu: kept on the phone, changes are queued and sent in the background ----------

    /** Rebuilds the visible menu: saved copy plus the changes that are still queued. */
    private fun refreshDisplay() {
        val js = remoteJs ?: return
        val base = MenuFile.parse(js)
        MenuOps.apply(base, store.pendingOps(), store.pendingDir)
        for (item in base.items) {
            if (item.localImage == null) {
                val f = store.imageFile(item.img)
                if (f.exists()) item.localImage = f.absolutePath
            }
        }
        menu = base
        pendingCount = store.pendingOps().size
    }

    /** Copies the menu and the page from the site to the phone. */
    private suspend fun fetchCopy() {
        val r = repo()
        val (js, index) = withContext(Dispatchers.IO) {
            r.fetchText("data-pub.js") to r.fetchText("index.html")
        }
        store.cacheMenu(js)
        store.cacheIndex(index)
        remoteJs = js
    }

    /** Downloads photos that are not on the phone yet, and removes photos of deleted products. */
    private suspend fun fetchMissingImages() {
        val js = remoteJs ?: return
        val r = repo()
        val items = MenuFile.parse(js).items
        withContext(Dispatchers.IO) {
            val wanted = items.map { File(it.img).name }.toSet()
            store.imagesDir.listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }
            for (item in items) {
                val f = store.imageFile(item.img)
                if (f.exists()) continue
                try {
                    f.writeBytes(r.fetchBytes(item.img))
                } catch (e: Exception) {
                    // Try again next time
                }
            }
        }
    }

    /** At start: show the saved copy right away. Download only if this phone has no copy yet. */
    private suspend fun quietSetup() {
        try {
            if (remoteJs == null || store.cachedIndex() == null) fetchCopy()
            fetchMissingImages()
            refreshDisplay()
            if (pendingCount > 0) publishPending()
        } catch (e: Exception) {
            // With a saved copy the phone keeps working; without one, say why nothing loaded
            if (menu == null) notice = "ما قدرنا نحمّل المنيو: ${explain(e)}"
        }
    }

    /** A short reason the user can act on. */
    private fun explain(e: Exception): String = when (e) {
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
            "ما في اتصال بالإنترنت"
        else -> e.message ?: e.javaClass.simpleName
    }

    /** Manual refresh, from the configuration page. */
    fun reload() = launchBusy {
        try {
            fetchCopy()
            fetchMissingImages()
            refreshDisplay()
        } catch (e: Exception) {
            if (remoteJs == null) throw IllegalStateException("ما قدرنا نحمّل المنيو: ${explain(e)}")
            refreshDisplay()
            notice = "بدون اتصال: نعرض آخر نسخة محفوظة"
        }
    }

    private fun enqueue(op: JSONObject) {
        store.addOp(op)
        refreshDisplay()
    }

    private fun update(id: String, set: JSONObject): JSONObject =
        JSONObject().put("t", "update").put("id", id).put("set", set)

    /** Sends the queued changes in the background. No progress bar; if offline they stay queued. */
    private suspend fun publishPending(success: String? = null) {
        syncLock.withLock {
            try {
                commitPending()
                if (success != null) notice = success
            } catch (e: IllegalStateException) {
                notice = e.message
            } catch (e: Exception) {
                notice = "محفوظ على الجهاز، وبينزل على الموقع لما يتوفر الاتصال"
            }
        }
    }

    /** Applies the queue to the saved copy and writes it in one commit. */
    private suspend fun commitPending() {
        val r = repo()
        if (!r.isConfigured) throw IllegalStateException("أكمل بيانات الربط من صفحة التكوين")
        val all = store.pendingOps()
        if (all.isEmpty()) return
        val js = remoteJs ?: throw IllegalStateException("المنيو ما انحمّل بعد")
        val menuFile = MenuFile.parse(js)

        // A product added and then deleted before publishing cancels out
        val added = all.filter { it.getString("t") == "add" }.associateBy { it.getJSONObject("item").getString("id") }
        val removed = all.filter { it.getString("t") == "delete" }.map { it.getString("id") }.toSet()
        val cancelled = added.keys intersect removed
        for (id in cancelled) {
            added[id]?.let { store.pendingImage(it.getJSONObject("item").getString("img")).delete() }
        }
        val ops = all.filter { op -> MenuOps.opId(op)?.let { it !in cancelled } ?: true }

        if (ops.isNotEmpty()) {
            MenuOps.apply(menuFile, ops, store.pendingDir)
            val files = LinkedHashMap<String, ByteArray>()
            val deletes = mutableListOf<String>()
            val publishedImages = mutableListOf<String>()
            for (op in ops) {
                when (op.getString("t")) {
                    "add" -> {
                        val img = op.getJSONObject("item").getString("img")
                        files[img] = store.pendingImage(img).readBytes()
                        publishedImages += img
                    }
                    "delete" -> op.optString("img").takeIf { it.isNotEmpty() }?.let { deletes += it }
                }
            }
            val html = withContext(Dispatchers.IO) {
                bumpDataVersion(store.cachedIndex() ?: r.fetchText("index.html"))
            }
            files["data-pub.js"] = menuFile.toJs().toByteArray(Charsets.UTF_8)
            files["index.html"] = html.toByteArray(Charsets.UTF_8)
            withContext(Dispatchers.IO) { r.commit("Menu update: ${ops.size} change(s)", files, deletes) }

            val clean = menuFile.toJs()
            remoteJs = clean
            store.cacheMenu(clean)
            store.cacheIndex(html)
            publishedImages.forEach { img -> store.pendingImage(img).renameTo(store.imageFile(img)) }
            deletes.forEach { store.imageFile(it).delete() }
        }
        store.dropPending(all.size)
        refreshDisplay()
    }

    fun syncNowClicked() = launchTask {
        if (pendingCount == 0) {
            notice = "كل التغييرات منشورة"
            return@launchTask
        }
        publishPending("تم النشر على الموقع")
    }

    // ---------- Products ----------

    var cutError by mutableStateOf<String?>(null)
        private set

    fun loadPhoto(uri: Uri) {
        cutError = null
        launchBusy {
            try {
                val bmp = withContext(Dispatchers.IO) {
                    val src = ImageDecoder.createSource(ctx.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }
                cutPreview = withContext(Dispatchers.Default) { Cutout.cut(ctx, Cutout.downscale(bmp)) }
            } catch (e: Exception) {
                cutPreview = null
                cutError = "تعذّر قص الصورة: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun clearPhoto() {
        cutPreview = null
    }

    fun addProduct(
        ar: String,
        en: String,
        cat: String,
        price: Double?,
        hot: Boolean,
        about: String,
        ingredients: List<String>,
        onDone: () -> Unit,
    ) {
        val cut = cutPreview ?: run {
            notice = "اختر صورة المنتج أولاً"
            return
        }
        launchTask {
            val id = newItemId(en.ifBlank { ar })
            val obj = JSONObject()
                .put("id", id)
                .put("ar", ar)
                .put("en", en)
                .put("cat", cat)
                .put("about", about)
                .put("ing", JSONArray(ingredients))
                .put("img", "cut4/$id.webp")
                .put("hot", hot)
            MenuItem(obj).setPrice(price)

            val webp = withContext(Dispatchers.Default) { Cutout.toWebp(cut) }
            withContext(Dispatchers.IO) { store.pendingImage("cut4/$id.webp").writeBytes(webp) }
            enqueue(JSONObject().put("t", "add").put("item", obj))
            cutPreview = null
            onDone()
            publishPending("تم نشر المنتج على الموقع")
        }
    }

    fun updateProduct(
        id: String,
        ar: String,
        en: String,
        cat: String,
        price: Double?,
        hot: Boolean,
        about: String,
        ingredients: List<String>,
    ) = launchTask {
        val set = JSONObject()
            .put("ar", ar)
            .put("en", en)
            .put("cat", cat)
            .put("about", about)
            .put("hot", hot)
            .put("ing", JSONArray(ingredients))
            .put("price", price ?: JSONObject.NULL)
        enqueue(update(id, set))
        publishPending("تم حفظ التعديل")
    }

    fun setAvailable(id: String, available: Boolean) = launchTask {
        enqueue(update(id, JSONObject().put("avail", available)))
        publishPending(if (available) "الصنف متوفر الآن" else "تم تعليم الصنف نفد")
    }

    fun deleteProduct(id: String) = launchTask {
        val img = menu?.find(id)?.img.orEmpty()
        enqueue(JSONObject().put("t", "delete").put("id", id).put("img", img))
        publishPending("تم حذف المنتج")
    }

    fun savePrices(prices: Map<String, String>, currency: String) = launchTask {
        val m = menu ?: throw IllegalStateException("المنيو ما انحمّل")
        var changed = 0
        for (item in m.items) {
            val text = prices[item.id] ?: continue
            val newPrice = text.trim().replace(',', '.').toDoubleOrNull()
            if (newPrice != item.price) {
                enqueue(update(item.id, JSONObject().put("price", newPrice ?: JSONObject.NULL)))
                changed++
            }
        }
        if (currency.trim() != m.currency) {
            enqueue(JSONObject().put("t", "cur").put("v", currency.trim()))
            changed++
        }
        if (changed == 0) {
            notice = "ما في أسعار متغيرة"
            return@launchTask
        }
        publishPending("تم حفظ الأسعار ونشرها على الموقع")
    }

    // ---------- Categories ----------

    private fun categoriesOp(list: List<String>): JSONObject =
        JSONObject().put("t", "cats").put("v", JSONArray(list))

    fun addCategory(name: String) = launchTask {
        val m = menu ?: throw IllegalStateException("المنيو ما انحمّل")
        val n = name.trim()
        if (n.isEmpty()) {
            notice = "اكتب اسم القسم"
            return@launchTask
        }
        if (n in m.cats) {
            notice = "القسم موجود"
            return@launchTask
        }
        enqueue(categoriesOp(m.cats + n))
        publishPending("تمت إضافة القسم")
    }

    fun renameCategory(old: String, new: String) = launchTask {
        val m = menu ?: throw IllegalStateException("المنيو ما انحمّل")
        val n = new.trim()
        if (n.isEmpty()) {
            notice = "اكتب اسم القسم"
            return@launchTask
        }
        if (n != old && n in m.cats) {
            notice = "فيه قسم بنفس الاسم"
            return@launchTask
        }
        enqueue(categoriesOp(m.cats.map { if (it == old) n else it }))
        for (item in m.items.filter { it.cat == old }) {
            enqueue(update(item.id, JSONObject().put("cat", n)))
        }
        publishPending("تم تعديل اسم القسم")
    }

    fun moveCategory(name: String, delta: Int) = launchTask {
        val m = menu ?: throw IllegalStateException("المنيو ما انحمّل")
        val list = m.cats.toMutableList()
        val from = list.indexOf(name)
        val to = from + delta
        if (from < 0 || to !in list.indices) return@launchTask
        list[from] = list[to].also { list[to] = list[from] }
        enqueue(categoriesOp(list))
        publishPending("تم تغيير ترتيب الأقسام")
    }

    fun deleteCategory(name: String) = launchTask {
        val m = menu ?: throw IllegalStateException("المنيو ما انحمّل")
        if (m.items.any { it.cat == name }) {
            notice = "انقل المنتجات من هذا القسم قبل الحذف"
            return@launchTask
        }
        enqueue(categoriesOp(m.cats - name))
        publishPending("تم حذف القسم")
    }

    fun moveProducts(ids: Set<String>, category: String) = launchTask {
        val m = menu ?: throw IllegalStateException("المنيو ما انحمّل")
        var moved = 0
        for (id in ids) {
            val item = m.find(id) ?: continue
            if (item.cat != category) {
                enqueue(update(id, JSONObject().put("cat", category)))
                moved++
            }
        }
        if (moved == 0) {
            notice = "المنتجات موجودة في هذا القسم"
            return@launchTask
        }
        publishPending("تم نقل $moved منتج إلى $category")
    }

    fun categoryOf(itemId: String): String = menu?.find(itemId)?.cat ?: "أخرى"

    // ---------- Cart and checkout ----------

    fun addToCart(id: String) {
        val item = menu?.find(id) ?: return
        if (!item.avail) {
            notice = "${item.ar} غير متوفر"
            return
        }
        cart[id] = (cart[id] ?: 0) + 1
    }

    fun saveExtras(list: List<Extra>) {
        extras = list
        prefs.set(Keys.EXTRAS, Extra.toJson(list))
    }

    fun setLineExtra(itemId: String, extra: Extra, on: Boolean) {
        val rest = lineExtras[itemId].orEmpty().filterNot { it.name == extra.name }
        val next = if (on) rest + extra else rest
        if (next.isEmpty()) lineExtras.remove(itemId) else lineExtras[itemId] = next
    }

    /** Add-ons on the cart lines, as invoice lines: "+ milk" at its price, once per unit. */
    fun cartExtraLines(): List<SaleLine> = cart.flatMap { (id, qty) ->
        lineExtras[id].orEmpty().map { e -> SaleLine("extra:${e.name}", "+ ${e.name}", qty, e.price, "") }
    }

    fun changeQty(id: String, delta: Int) {
        val n = (cart[id] ?: 0) + delta
        if (n <= 0) {
            cart.remove(id)
            notes.remove(id)
            lineExtras.remove(id)
        } else {
            cart[id] = n
        }
    }

    fun cartLines(): List<Pair<MenuItem, Int>> {
        val items = menu?.items ?: return emptyList()
        return cart.mapNotNull { (id, qty) -> items.find { it.id == id }?.let { it to qty } }
    }

    fun cartSubtotal(): Double =
        cartLines().sumOf { (it.first.price ?: 0.0) * it.second } + cartExtraLines().sumOf { it.total }

    fun discountAmount(): Double {
        val v = discountText.trim().replace(',', '.').toDoubleOrNull() ?: return 0.0
        val subtotal = cartSubtotal()
        val amount = if (discountPercent) subtotal * v / 100.0 else v
        return amount.coerceIn(0.0, subtotal)
    }

    fun cartTotal(): Double = cartSubtotal() - discountAmount()

    fun clearCart() {
        cart.clear()
        notes.clear()
        lineExtras.clear()
        discountText = ""
        receivedText = ""
    }

    fun chooseStaff(name: String) {
        staff = name
        prefs.set(Keys.STAFF_CURRENT, name)
    }

    fun staffList(): List<String> =
        prefs.get(Keys.STAFF).split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Saves the sale, then prints the receipt (and the bar ticket if asked). */
    fun checkout() {
        val lines = cartLines()
        if (lines.isEmpty()) {
            notice = "السلة فاضية"
            return
        }
        if (lines.any { it.first.price == null }) {
            notice = "فيه أصناف بدون سعر، سعّرها أول"
            return
        }
        val total = cartTotal()
        val received = receivedText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
        val change: Double
        val recorded: Double
        if (method == "cash") {
            if (received < total) {
                notice = "المبلغ المستلم أقل من المجموع"
                return
            }
            change = received - total
            recorded = received
        } else {
            change = 0.0
            recorded = total
        }

        val sale = Sale(
            id = prefs.nextInvoiceNumber(),
            time = System.currentTimeMillis(),
            staff = staff,
            currency = menu?.currency.orEmpty(),
            lines = lines.map { (item, qty) ->
                SaleLine(item.id, item.ar, qty, item.price ?: 0.0, notes[item.id].orEmpty().trim())
            } + cartExtraLines(),
            discount = discountAmount(),
            method = method,
            received = recorded,
            change = change,
        )
        store.addSale(sale)
        sales = store.sales()
        val barista = withBarista
        clearCart()
        launchTask {
            try {
                printSale(sale, barista)
                notice = "تمت الطباعة"
            } catch (e: Exception) {
                notice = "تم حفظ الفاتورة ${sale.id} لكن الطباعة فشلت: ${e.message}"
            }
        }
    }

    private fun printerIp(): String =
        prefs.get(Keys.PRINTER).ifBlank { throw IllegalStateException("حدّد عنوان الطابعة من الإعدادات") }

    private fun paperWidth(): Int = if (prefs.get(Keys.PAPER) == "58") 384 else 576

    private fun logo(): Bitmap? =
        BitmapFactory.decodeResource(ctx.resources, R.drawable.logo_gold)

    private suspend fun printSale(sale: Sale, barista: Boolean) {
        val ip = printerIp()
        val logo = logo()
        val width = paperWidth()
        val shop = prefs.get(Keys.SHOP)
        val bytes = withContext(Dispatchers.Default) {
            val out = ByteArrayOutputStream()
            out.write(Receipt.toEscPos(Receipt.invoice(width, logo, receiptBlocks(), sale, shop, prefs.get(Keys.SITE))))
            if (barista) out.write(Receipt.toEscPos(Receipt.barista(width, sale)))
            out.toByteArray()
        }
        Printer.send(ip, bytes)
    }

    fun reprintLast() {
        val last = sales.lastOrNull() ?: run {
            notice = "ما في فواتير بعد"
            return
        }
        launchTask {
            printSale(last, false)
            notice = "أُعيدت طباعة الفاتورة ${last.id}"
        }
    }

    fun testPrint() {
        launchTask {
            val fake = Sale(
                id = 0,
                time = System.currentTimeMillis(),
                staff = staff,
                currency = menu?.currency.orEmpty(),
                lines = listOf(SaleLine("", "اختبار الطابعة", 1, 0.0, "")),
                discount = 0.0,
                method = "cash",
                received = 0.0,
                change = 0.0,
            )
            printSale(fake, false)
            notice = "وصلت الطباعة التجريبية"
        }
    }

    fun printQr() = launchTask {
        val url = prefs.get(Keys.SITE)
        val ip = printerIp()
        val width = paperWidth()
        val shop = prefs.get(Keys.SHOP)
        val logo = logo()
        val bytes = withContext(Dispatchers.Default) {
            Receipt.toEscPos(Receipt.qrTicket(width, logo, shop, url))
        }
        Printer.send(ip, bytes)
        notice = "طُبع رمز المنيو"
    }

    fun scanPrinters() {
        launchTask {
            foundPrinters = Printer.scan()
            notice = if (foundPrinters.isEmpty()) "ما لقينا طابعة على نفس الشبكة" else "لقينا ${foundPrinters.size} جهاز"
        }
    }

    // ---------- Sales and shift ----------

    fun shiftSince(): Long = prefs.get(Keys.SHIFT_START).toLongOrNull() ?: 0L

    fun shiftSummary(): Summary = Reports.summarize(sales.filter { it.time >= shiftSince() })

    fun closeShift() = launchTask {
        val since = shiftSince()
        val summary = Reports.summarize(store.sales().filter { it.time >= since })
        val ip = printerIp()
        val width = paperWidth()
        val shop = prefs.get(Keys.SHOP)
        val currency = menu?.currency.orEmpty()
        val bytes = withContext(Dispatchers.Default) {
            Receipt.toEscPos(Receipt.zReport(width, shop, summary, since, currency))
        }
        Printer.send(ip, bytes)
        prefs.set(Keys.SHIFT_START, System.currentTimeMillis().toString())
        notice = "أُغلقت الوردية وطُبع التقرير"
    }

    fun exportSales() = launchTask {
        val file = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "sales.csv")
        withContext(Dispatchers.IO) { file.writeText(Reports.csv(store.sales())) }
        share(file, "text/csv")
    }

    fun exportMenuBackup() = launchTask {
        val js = menu?.toJs() ?: throw IllegalStateException("المنيو ما انحمّل")
        val file = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "menu-backup.js")
        withContext(Dispatchers.IO) { file.writeText(js) }
        share(file, "application/javascript")
    }

    private fun share(file: File, mime: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------- Invoice design ----------

    fun receiptBlocks(): List<ReceiptBlock> = ReceiptTemplate.parse(prefs.get(Keys.RECEIPT))

    fun saveReceipt(blocks: List<ReceiptBlock>) {
        prefs.set(Keys.RECEIPT, ReceiptTemplate.toJson(blocks))
        notice = "تم حفظ تصميم الفاتورة"
    }

    /** Draws the invoice with the given layout and a sample sale. Nothing is printed. */
    fun renderReceipt(blocks: List<ReceiptBlock>, highlight: Int): Receipt.Rendered {
        val staff = staffList().firstOrNull() ?: "موظف"
        val sale = ReceiptTemplate.sample(menu?.currency.orEmpty(), staff)
        return Receipt.render(paperWidth(), logo(), blocks, sale, prefs.get(Keys.SHOP), prefs.get(Keys.SITE), highlight)
    }

    fun printReceiptTest(blocks: List<ReceiptBlock>) = launchTask {
        val ip = printerIp()
        val sale = ReceiptTemplate.sample(menu?.currency.orEmpty(), staffList().firstOrNull().orEmpty())
        val width = paperWidth()
        val shop = prefs.get(Keys.SHOP)
        val bytes = withContext(Dispatchers.Default) {
            Receipt.toEscPos(Receipt.invoice(width, logo(), blocks, sale, shop, prefs.get(Keys.SITE)))
        }
        Printer.send(ip, bytes)
        notice = "طُبعت الفاتورة التجريبية"
    }

    // ---------- Settings and PIN ----------

    fun saveSettings(values: Map<String, String>) {
        val link = listOf(Keys.OWNER, Keys.REPO, Keys.BRANCH)
        val before = link.map { prefs.get(it) }
        values.forEach { (k, v) -> prefs.set(k, v.trim()) }
        notice = "تم حفظ التكوين"
        if (before != link.map { prefs.get(it) } || remoteJs == null) reload()
    }

    fun isPinSet(): Boolean = prefs.get(Keys.PIN).isNotEmpty()

    fun unlock(pin: String): Boolean {
        val ok = !isPinSet() || prefs.get(Keys.PIN) == pin
        if (ok) unlocked = true
        return ok
    }
}
