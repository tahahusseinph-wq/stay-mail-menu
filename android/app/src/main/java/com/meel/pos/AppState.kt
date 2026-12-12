package com.meel.pos

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meel.pos.data.GitHubRepo
import com.meel.pos.data.Keys
import com.meel.pos.data.MenuFile
import com.meel.pos.data.MenuItem
import com.meel.pos.data.Prefs
import com.meel.pos.data.bumpDataVersion
import com.meel.pos.data.newItemId
import com.meel.pos.image.Cutout
import com.meel.pos.print.Printer
import com.meel.pos.print.Receipt
import com.meel.pos.print.ReceiptLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Holds the menu, the cart and the background work for all screens. */
class AppState(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)

    var menu by mutableStateOf<MenuFile?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
    var foundPrinters by mutableStateOf<List<String>>(emptyList())
        private set
    var cutPreview by mutableStateOf<Bitmap?>(null)
        private set

    /** itemId -> quantity */
    val cart = mutableStateMapOf<String, Int>()

    init {
        reload()
    }

    private fun repo() = GitHubRepo(
        prefs.get(Keys.OWNER),
        prefs.get(Keys.REPO),
        prefs.get(Keys.BRANCH),
        prefs.get(Keys.TOKEN),
    )

    private fun launchTask(success: String? = null, block: suspend () -> Unit) {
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

    fun reload() = launchTask {
        val r = repo()
        menu = withContext(Dispatchers.IO) { r.loadMenu() }
    }

    /** Writes data-pub.js and index.html (version bump) plus extra files, in one commit. */
    private fun publish(r: GitHubRepo, m: MenuFile, message: String, extra: Map<String, ByteArray> = emptyMap()) {
        val index = bumpDataVersion(r.fetchText("index.html"))
        val files = linkedMapOf(
            "data-pub.js" to m.toJs().toByteArray(Charsets.UTF_8),
            "index.html" to index.toByteArray(Charsets.UTF_8),
        )
        files.putAll(extra)
        r.commit(message, files)
    }

    // ---------- Cart ----------

    fun addToCart(id: String) {
        cart[id] = (cart[id] ?: 0) + 1
    }

    fun changeQty(id: String, delta: Int) {
        val n = (cart[id] ?: 0) + delta
        if (n <= 0) cart.remove(id) else cart[id] = n
    }

    fun cartLines(): List<Pair<MenuItem, Int>> {
        val items = menu?.items ?: return emptyList()
        return cart.mapNotNull { (id, qty) -> items.find { it.id == id }?.let { it to qty } }
    }

    fun cartTotal(): Double = cartLines().sumOf { (it.first.price ?: 0.0) * it.second }

    /** Prints the receipt right away, then empties the cart. */
    fun checkout() {
        val lines = cartLines()
        if (lines.isEmpty()) {
            notice = "السلة فاضية"
            return
        }
        val receiptLines = lines.map { (item, qty) ->
            ReceiptLine(item.ar, qty, (item.price ?: 0.0) * qty)
        }
        val invoice = prefs.nextInvoiceNumber()
        launchTask(success = "تمت الطباعة") {
            printReceipt(receiptLines, invoice)
            cart.clear()
        }
    }

    private suspend fun printReceipt(lines: List<ReceiptLine>, invoice: Int) {
        val ip = prefs.get(Keys.PRINTER)
        if (ip.isBlank()) error("حدّد عنوان الطابعة من الإعدادات")
        val app = getApplication<Application>()
        val logo = BitmapFactory.decodeResource(app.resources, R.drawable.logo_gold)
        val width = if (prefs.get(Keys.PAPER) == "58") 384 else 576
        val total = lines.sumOf { it.lineTotal }
        val currency = menu?.currency.orEmpty()
        val shop = prefs.get(Keys.SHOP)
        val bytes = withContext(Dispatchers.Default) {
            val image = Receipt.render(width, logo, shop, invoice, lines, total, currency)
            Receipt.toEscPos(image)
        }
        Printer.send(ip, bytes)
    }

    fun testPrint() {
        launchTask(success = "وصلت الطباعة التجريبية") {
            printReceipt(listOf(ReceiptLine("اختبار الطابعة", 1, 0.0)), 0)
        }
    }

    fun scanPrinters() {
        launchTask {
            foundPrinters = Printer.scan()
            notice = if (foundPrinters.isEmpty()) "ما لقينا طابعة على نفس الشبكة" else "لقينا ${foundPrinters.size} جهاز"
        }
    }

    // ---------- Settings ----------

    fun saveSettings(values: Map<String, String>) {
        values.forEach { (k, v) -> prefs.set(k, v.trim()) }
        notice = "تم حفظ الإعدادات"
        reload()
    }

    // ---------- Pricing ----------

    /** Applies the prices typed on the pricing screen to a fresh copy of the menu and publishes it. */
    fun savePrices(prices: Map<String, String>, currency: String) {
        launchTask(success = "تم حفظ الأسعار ونشرها على الموقع") {
            val r = repo()
            val fresh = withContext(Dispatchers.IO) { r.loadMenu() }
            for (item in fresh.items) {
                val text = prices[item.id] ?: continue
                item.setPrice(text.trim().replace(',', '.').toDoubleOrNull())
            }
            fresh.currency = currency.trim()
            withContext(Dispatchers.IO) { publish(r, fresh, "Update prices") }
            menu = fresh
        }
    }

    // ---------- Adding products ----------

    /** Reads a photo chosen by the user and removes its background. */
    fun loadPhoto(uri: Uri) {
        launchTask {
            val app = getApplication<Application>()
            val bmp = withContext(Dispatchers.IO) {
                val src = ImageDecoder.createSource(app.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
            cutPreview = withContext(Dispatchers.Default) { Cutout.cut(Cutout.downscale(bmp)) }
        }
    }

    fun clearPhoto() {
        cutPreview = null
    }

    fun publishProduct(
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
        launchTask(success = "تم نشر المنتج على الموقع") {
            val r = repo()
            val fresh = withContext(Dispatchers.IO) { r.loadMenu() }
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
            fresh.addItem(obj)

            val webp = withContext(Dispatchers.Default) { Cutout.toWebp(cut) }
            withContext(Dispatchers.IO) {
                publish(r, fresh, "Add product: $ar", mapOf("cut4/$id.webp" to webp))
            }
            menu = fresh
            cutPreview = null
            onDone()
        }
    }
}
