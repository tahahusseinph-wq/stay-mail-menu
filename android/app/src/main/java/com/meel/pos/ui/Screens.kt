package com.meel.pos.ui

import android.graphics.Bitmap
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalContext
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.viewinterop.AndroidView
import com.meel.pos.R
import com.meel.pos.print.ReceiptBlock
import com.meel.pos.print.ReceiptTemplate
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.meel.pos.AppState
import com.meel.pos.data.Extra
import com.meel.pos.data.Keys
import com.meel.pos.data.MenuItem
import com.meel.pos.data.Reports
import com.meel.pos.data.Sale
import com.meel.pos.print.Receipt
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val tabLabels = listOf("الداشبورد", "الكاشير", "المنتجات", "الأسعار", "الإعدادات")
private val lockedTabs = setOf(0, 2, 3, 4)
private val errorColor = Color(0xFFB3261E)

@Composable
fun AppRoot(vm: AppState = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm.notice) {
        val msg = vm.notice
        if (msg != null) {
            snackbar.showSnackbar(msg)
            vm.notice = null
        }
    }

    Scaffold(
        containerColor = Iv,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { NavBar(selected = tab, onSelect = { tab = it }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).latticeBackground()) {
            BrandHeader(tabLabels[tab])
            if (vm.busy) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    color = Gold,
                    trackColor = Iv2,
                )
            }
            when {
                tab in lockedTabs && vm.isPinSet() && !vm.unlocked -> PinGate(vm)
                tab == 0 -> DashboardScreen(vm)
                tab == 1 -> CashierScreen(vm)
                tab == 2 -> ProductsScreen(vm)
                tab == 3 -> PricesScreen(vm)
                else -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun BrandHeader(title: String) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Image(
                painter = painterResource(R.drawable.logo_gold),
                contentDescription = "ابقى ميل",
                modifier = Modifier.height(64.dp).aspectRatio(200f / 379f),
            )
            Text(title, fontFamily = Tajawal, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Mute)
        }
        // Small credit badge at the end of the header, away from the text and the content
        Image(
            painter = painterResource(R.drawable.obscorn_badge),
            contentDescription = "تم تصميم التطبيق بواسطة OBSCORN",
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://obscorn.com/")))
                },
        )
    }
}

@Composable
private fun NavBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .neu(radius = 26.dp, depth = 8.dp)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabLabels.forEachIndexed { i, label ->
            val on = selected == i
            Column(
                Modifier
                    .weight(1f)
                    .neu(radius = 18.dp, depth = 4.dp, pressed = on, fill = if (on) Iv2 else Iv)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    label,
                    fontFamily = Tajawal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (on) Gold else Mute,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PinGate(vm: AppState) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("رمز الإدارة", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Gold)
        Text("أدخل الرمز لفتح هذه الشاشة", color = Mute, fontFamily = Tajawal, modifier = Modifier.padding(bottom = 16.dp))
        NeuField(
            value = pin,
            onValueChange = {
                pin = it.filter { c -> c.isDigit() }.take(8)
                wrong = false
            },
            label = "الرمز",
            keyboard = KeyboardType.NumberPassword,
            visual = PasswordVisualTransformation(),
        )
        if (wrong) Text("الرمز غلط", color = errorColor, modifier = Modifier.padding(top = 8.dp))
        NeuButton(
            "دخول",
            onClick = { if (!vm.unlock(pin)) wrong = true },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
    }
}

/** A raised card that holds a block of information. */
@Composable
fun NeuCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .neu(radius = 18.dp, depth = 6.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

private fun money(value: Double?, currency: String): String =
    if (value == null) "بدون سعر" else Receipt.formatMoney(value, currency)

private fun imageModel(vm: AppState, item: MenuItem): Any {
    item.localImage?.let { return File(it) }
    val base = vm.prefs.get(Keys.SITE).trimEnd('/')
    return "$base/${item.img}"
}

private fun timeText(ms: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

// ---------------------------------------------------------------- Cashier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierScreen(vm: AppState) {
    val menu = vm.menu
    var selectedCat by rememberSaveable { mutableStateOf<String?>(null) }
    var showCart by remember { mutableStateOf(false) }
    var noteItemId by remember { mutableStateOf<String?>(null) }
    var extrasItemId by remember { mutableStateOf<String?>(null) }
    var freeExtraName by remember { mutableStateOf("") }
    var freeExtraPrice by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    if (menu == null) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("ما انحمّل المنيو بعد", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("تأكد من الاتصال بالإنترنت مرة وحدة لتحميل المنيو", color = Mute, modifier = Modifier.padding(vertical = 8.dp))
            NeuButton("إعادة التحميل", onClick = { vm.reload() })
        }
        return
    }

    val visible = if (selectedCat == null) menu.items else menu.items.filter { it.cat == selectedCat }
    val count = vm.cart.values.sum()
    val staffNames = vm.staffList()

    Column(Modifier.fillMaxSize()) {
        if (staffNames.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(staffNames) { name ->
                    NeuChip(name, selected = vm.staff == name, onClick = { vm.chooseStaff(name) })
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { NeuChip("الكل", selected = selectedCat == null, onClick = { selectedCat = null }) }
            items(menu.cats) { c ->
                NeuChip(c, selected = selectedCat == c, onClick = { selectedCat = c })
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(visible, key = { it.id }) { item ->
                val qty = vm.cart[item.id] ?: 0
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .alpha(if (item.avail) 1f else 0.5f)
                        .neu(radius = 22.dp, depth = 7.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(interactionSource = interaction, indication = null) { vm.addToCart(item.id) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(120.dp).clip(ArchShape).background(Iv2),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = imageModel(vm, item),
                            contentDescription = item.ar,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                        )
                    }
                    Text(
                        item.ar,
                        fontFamily = ElMessiri,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        if (item.avail) money(item.price, menu.currency) else "نفد",
                        fontFamily = Tajawal,
                        fontWeight = FontWeight.Bold,
                        color = if (item.avail) Gold else errorColor,
                    )
                    if (qty > 0) Text("في السلة: $qty", color = Wood, fontSize = 12.sp, fontFamily = Tajawal)
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .neu(radius = 20.dp, depth = 6.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "المجموع: ${money(vm.cartTotal(), menu.currency)}",
                fontFamily = ElMessiri,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
            NeuButton("السلة ($count)", onClick = { showCart = true }, enabled = count > 0)
        }
    }

    if (showCart) {
        ModalBottomSheet(onDismissRequest = { showCart = false }, containerColor = Iv) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("الفاتورة", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Gold)
                val lines = vm.cartLines()
                if (lines.isEmpty()) Text("السلة فاضية", color = Mute)
                lines.forEach { (item, qty) ->
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.ar, fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
                                Text(money(item.price, menu.currency), color = Mute, fontFamily = Tajawal)
                            }
                            NeuButton("−", onClick = { vm.changeQty(item.id, -1) }, primary = false, modifier = Modifier.width(52.dp))
                            Text("$qty", modifier = Modifier.padding(horizontal = 12.dp), fontWeight = FontWeight.Bold)
                            NeuButton("+", onClick = { vm.changeQty(item.id, 1) }, primary = false, modifier = Modifier.width(52.dp))
                        }
                        vm.lineExtras[item.id].orEmpty().forEach { e ->
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("+ ${e.name}", fontFamily = Tajawal, color = Wood)
                                Text(money(e.price, menu.currency), fontFamily = Tajawal, color = Mute)
                            }
                        }
                        NeuButton(
                            "إضافات",
                            onClick = { extrasItemId = item.id },
                            primary = false,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                        val note = vm.notes[item.id].orEmpty()
                        NeuButton(
                            if (note.isBlank()) "ملاحظة" else "ملاحظة: $note",
                            onClick = {
                                noteItemId = item.id
                                noteText = note
                            },
                            primary = false,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                }

                HorizontalDivider(color = Gold2)

                NeuField(vm.discountText, { vm.discountText = it }, "الخصم", keyboard = KeyboardType.Decimal)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeuChip("مبلغ", selected = !vm.discountPercent, onClick = { vm.discountPercent = false })
                    NeuChip("نسبة %", selected = vm.discountPercent, onClick = { vm.discountPercent = true })
                }

                Text("طريقة الدفع", fontFamily = Tajawal, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeuChip("نقدي", selected = vm.method == "cash", onClick = { vm.method = "cash" })
                    NeuChip("بطاقة", selected = vm.method == "card", onClick = { vm.method = "card" })
                    NeuChip("تحويل", selected = vm.method == "transfer", onClick = { vm.method = "transfer" })
                }

                val total = vm.cartTotal()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("المجموع", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(money(total, menu.currency), fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }

                if (vm.method == "cash") {
                    NeuField(vm.receivedText, { vm.receivedText = it }, "المبلغ المستلم", keyboard = KeyboardType.Decimal)
                    val received = vm.receivedText.trim().replace(',', '.').toDoubleOrNull()
                    if (received != null && received >= total && total > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الباقي", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Wood)
                            Text(money(received - total, menu.currency), fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Wood)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = vm.withBarista,
                        onCheckedChange = { vm.withBarista = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Wood,
                            checkedTrackColor = Gold2,
                            uncheckedThumbColor = Mute,
                            uncheckedTrackColor = Iv2,
                        ),
                    )
                    Text("طباعة تذكرة البار أيضاً", modifier = Modifier.padding(start = 10.dp), fontFamily = Tajawal, fontWeight = FontWeight.Bold)
                }

                NeuButton(
                    "طباعة الفاتورة وإتمام البيع",
                    onClick = {
                        vm.checkout()
                        showCart = false
                    },
                    enabled = lines.isNotEmpty() && !vm.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                NeuButton("تفريغ السلة", onClick = { vm.clearCart() }, primary = false, modifier = Modifier.fillMaxWidth())
                Box(Modifier.height(16.dp))
            }
        }
    }

    extrasItemId?.let { id ->
        val itemName = menu.find(id)?.ar.orEmpty()
        val chosen = vm.lineExtras[id].orEmpty()
        AlertDialog(
            onDismissRequest = { extrasItemId = null },
            containerColor = Iv,
            title = { Text("إضافات لـ $itemName", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (vm.extras.isEmpty()) {
                        Text("ما في إضافات محفوظة. تقدر تضيفها من الإعدادات، أو تكتب إضافة تحت.", color = Mute, fontFamily = Tajawal)
                    } else {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            vm.extras.forEach { e ->
                                val on = chosen.any { it.name == e.name }
                                NeuChip(
                                    "${e.name}  ${money(e.price, menu.currency)}",
                                    selected = on,
                                    onClick = { vm.setLineExtra(id, e, on = !on) },
                                )
                            }
                        }
                    }
                    Text("إضافة مرة وحدة", fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
                    NeuField(freeExtraName, { freeExtraName = it }, "اسم الإضافة")
                    NeuField(freeExtraPrice, { freeExtraPrice = it }, "السعر", keyboard = KeyboardType.Decimal)
                    NeuButton(
                        "أضف للصنف",
                        onClick = {
                            val price = freeExtraPrice.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                            vm.setLineExtra(id, Extra(freeExtraName.trim(), price), on = true)
                            freeExtraName = ""
                            freeExtraPrice = ""
                        },
                        enabled = freeExtraName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = { NeuButton("تم", onClick = { extrasItemId = null }) },
        )
    }

    noteItemId?.let { id ->
        AlertDialog(
            onDismissRequest = { noteItemId = null },
            containerColor = Iv,
            title = { Text("ملاحظة على الصنف", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold) },
            text = {
                NeuField(noteText, { noteText = it }, "مثال: بدون سكر، ثلج زيادة")
            },
            confirmButton = {
                NeuButton("حفظ", onClick = {
                    vm.notes[id] = noteText.trim()
                    noteItemId = null
                })
            },
            dismissButton = {
                NeuButton("إلغاء", onClick = { noteItemId = null }, primary = false)
            },
        )
    }
}

// ---------------------------------------------------------------- Products

@Composable
fun ProductsScreen(vm: AppState) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { NeuChip("القائمة", selected = mode == 0, onClick = { mode = 0 }) }
            item { NeuChip("إضافة منتج", selected = mode == 1, onClick = { mode = 1 }) }
            item { NeuChip("الأقسام", selected = mode == 2, onClick = { mode = 2 }) }
        }
        when (mode) {
            0 -> ProductList(vm)
            1 -> AddProductForm(vm)
            else -> CategoriesManager(vm)
        }
    }
}

@Composable
private fun ProductList(vm: AppState) {
    val menu = vm.menu
    var query by rememberSaveable { mutableStateOf("") }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var editing by remember { mutableStateOf<MenuItem?>(null) }
    var deleting by remember { mutableStateOf<MenuItem?>(null) }
    var moving by remember { mutableStateOf(false) }

    if (menu == null) {
        Text("ما انحمّل المنيو بعد", modifier = Modifier.padding(20.dp))
        return
    }
    val list = menu.items.filter { query.isBlank() || it.ar.contains(query, true) || it.en.contains(query, true) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { NeuField(query, { query = it }, "بحث باسم الصنف") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeuChip("تحديد لنقلها", selected = selecting, onClick = {
                    selecting = !selecting
                    selected = emptySet()
                })
                if (selecting && selected.isNotEmpty()) {
                    NeuButton("نقل (${selected.size}) إلى قسم", onClick = { moving = true }, enabled = !vm.busy)
                }
            }
        }
        items(list, key = { it.id }) { item ->
            NeuCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (selecting) {
                        Checkbox(
                            checked = item.id in selected,
                            onCheckedChange = { c -> selected = if (c) selected + item.id else selected - item.id },
                            colors = CheckboxDefaults.colors(checkedColor = Gold, uncheckedColor = Mute),
                        )
                    }
                    Box(
                        Modifier.size(64.dp).clip(ArchShape).background(Iv2),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = imageModel(vm, item),
                            contentDescription = item.ar,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.ar, fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
                        Text(
                            "${money(item.price, menu.currency)} • ${item.cat}",
                            color = Mute, fontSize = 12.sp, fontFamily = Tajawal,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(
                            checked = item.avail,
                            onCheckedChange = { vm.setAvailable(item.id, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Wood,
                                checkedTrackColor = Gold2,
                                uncheckedThumbColor = errorColor,
                                uncheckedTrackColor = Iv2,
                            ),
                        )
                        Text(if (item.avail) "متوفر" else "نفد", fontSize = 11.sp, fontFamily = Tajawal, color = Mute)
                    }
                }
                if (!selecting) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeuButton("تعديل", onClick = { editing = item }, primary = false, modifier = Modifier.weight(1f))
                        NeuButton("حذف", onClick = { deleting = item }, primary = false, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        item { Box(Modifier.height(16.dp)) }
    }

    editing?.let { item -> EditProductDialog(vm, item) { editing = null } }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Iv,
            title = { Text("حذف المنتج؟", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold) },
            text = { Text("راح يُحذف «${item.ar}» من الموقع.", fontFamily = Tajawal) },
            confirmButton = {
                NeuButton("حذف", onClick = {
                    vm.deleteProduct(item.id)
                    deleting = null
                })
            },
            dismissButton = { NeuButton("إلغاء", onClick = { deleting = null }, primary = false) },
        )
    }

    if (moving) {
        AlertDialog(
            onDismissRequest = { moving = false },
            containerColor = Iv,
            title = { Text("نقل المنتجات إلى قسم", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    menu.cats.forEach { c ->
                        NeuButton(c, onClick = {
                            vm.moveProducts(selected, c)
                            selected = emptySet()
                            selecting = false
                            moving = false
                        }, primary = false, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = { NeuButton("إلغاء", onClick = { moving = false }, primary = false) },
        )
    }
}

@Composable
private fun CategoriesManager(vm: AppState) {
    val menu = vm.menu
    val cats = menu?.cats.orEmpty()
    val items = menu?.items.orEmpty()
    var newName by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NeuField(newName, { newName = it }, "اسم قسم جديد")
                NeuButton(
                    "إضافة القسم",
                    onClick = {
                        vm.addCategory(newName)
                        newName = ""
                    },
                    enabled = !vm.busy && newName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        itemsIndexed(cats, key = { _, c -> c }) { index, c ->
            val count = items.count { it.cat == c }
            NeuCard {
                Text(c, fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("$count منتج", color = Mute, fontFamily = Tajawal, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeuButton("أعلى", onClick = { vm.moveCategory(c, -1) }, enabled = index > 0 && !vm.busy, primary = false, modifier = Modifier.weight(1f))
                    NeuButton("أسفل", onClick = { vm.moveCategory(c, 1) }, enabled = index < cats.lastIndex && !vm.busy, primary = false, modifier = Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeuButton("تعديل الاسم", onClick = {
                        renaming = c
                        renameText = c
                    }, primary = false, modifier = Modifier.weight(1f))
                    NeuButton("حذف", onClick = { deleting = c }, primary = false, modifier = Modifier.weight(1f))
                }
            }
        }
        item { Box(Modifier.height(16.dp)) }
    }

    renaming?.let { old ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = Iv,
            title = { Text("تعديل اسم القسم", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold) },
            text = { NeuField(renameText, { renameText = it }, "الاسم الجديد") },
            confirmButton = {
                NeuButton("حفظ", onClick = {
                    vm.renameCategory(old, renameText)
                    renaming = null
                })
            },
            dismissButton = { NeuButton("إلغاء", onClick = { renaming = null }, primary = false) },
        )
    }

    deleting?.let { c ->
        val count = items.count { it.cat == c }
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = Iv,
            title = { Text("حذف القسم؟", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold) },
            text = {
                Text(
                    if (count > 0) "«$c» فيه $count منتج. انقلهم لقسم ثاني قبل الحذف." else "راح يُحذف القسم «$c».",
                    fontFamily = Tajawal,
                )
            },
            confirmButton = {
                NeuButton("حذف", onClick = {
                    vm.deleteCategory(c)
                    deleting = null
                }, enabled = count == 0)
            },
            dismissButton = { NeuButton("إلغاء", onClick = { deleting = null }, primary = false) },
        )
    }
}

@Composable
private fun EditProductDialog(vm: AppState, item: MenuItem, onDismiss: () -> Unit) {
    val cats = vm.menu?.cats.orEmpty()
    var ar by remember { mutableStateOf(item.ar) }
    var en by remember { mutableStateOf(item.en) }
    var cat by remember { mutableStateOf(item.cat) }
    var price by remember { mutableStateOf(item.price?.let { Receipt.formatMoney(it, "") } ?: "") }
    var hot by remember { mutableStateOf(item.hot) }
    var ingredients by remember { mutableStateOf(item.raw.optJSONArray("ing")?.let { arr -> (0 until arr.length()).joinToString(", ") { arr.getString(it) } } ?: "") }
    var about by remember { mutableStateOf(item.raw.optString("about")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Iv,
        title = { Text("تعديل المنتج", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Gold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NeuField(ar, { ar = it }, "الاسم بالعربي")
                NeuField(en, { en = it }, "الاسم بالإنجليزي")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cats.forEach { c -> NeuChip(c, selected = cat == c, onClick = { cat = c }) }
                }
                NeuField(price, { price = it }, "السعر", keyboard = KeyboardType.Decimal)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = hot, onCheckedChange = { hot = it })
                    Text("مشروب ساخن", modifier = Modifier.padding(start = 10.dp), fontFamily = Tajawal)
                }
                NeuField(ingredients, { ingredients = it }, "المكونات (بفاصلة)", singleLine = false, minLines = 2)
                NeuField(about, { about = it }, "الوصف", singleLine = false, minLines = 2)
            }
        },
        confirmButton = {
            NeuButton("حفظ", onClick = {
                vm.updateProduct(
                    id = item.id,
                    ar = ar.trim(),
                    en = en.trim(),
                    cat = cat,
                    price = price.trim().replace(',', '.').toDoubleOrNull(),
                    hot = hot,
                    about = about.trim(),
                    ingredients = ingredients.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                )
                onDismiss()
            })
        },
        dismissButton = { NeuButton("إلغاء", onClick = onDismiss, primary = false) },
    )
}

@Composable
private fun AddProductForm(vm: AppState) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.loadPhoto(uri)
    }
    val cats = vm.menu?.cats.orEmpty()

    var ar by rememberSaveable { mutableStateOf("") }
    var en by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var hot by rememberSaveable { mutableStateOf(false) }
    var ingredients by rememberSaveable { mutableStateOf("") }
    var about by rememberSaveable { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("صورة المنتج", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("اختر الصورة، والتطبيق يقصّ الخلفية تلقائياً.", color = Mute, fontFamily = Tajawal, fontSize = 14.sp)

        NeuButton(
            "اختيار صورة",
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !vm.busy,
            primary = false,
            modifier = Modifier.fillMaxWidth(),
        )

        if (vm.busy && vm.cutPreview == null) {
            Text("جاري قص الخلفية...", color = Gold, fontFamily = Tajawal, fontWeight = FontWeight.Bold)
        }
        vm.cutError?.let { Text(it, color = errorColor, fontFamily = Tajawal) }

        vm.cutPreview?.let { bmp ->
            Box(
                Modifier.fillMaxWidth().height(220.dp).neu(radius = 24.dp, depth = 6.dp, pressed = true, fill = Iv2).padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "المنتج بعد القص",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            NeuButton("إلغاء الصورة", onClick = { vm.clearPhoto() }, primary = false)
        }

        NeuField(ar, { ar = it }, "الاسم بالعربي")
        NeuField(en, { en = it }, "الاسم بالإنجليزي (اختياري)")

        Text("التصنيف", fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
        if (cats.isEmpty()) {
            Text("الأقسام تنحمّل من الموقع مرة وحدة، لما يكون في اتصال", color = Mute, fontFamily = Tajawal, fontSize = 13.sp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            cats.forEach { c -> NeuChip(c, selected = cat == c, onClick = { cat = c }) }
        }

        NeuField(price, { price = it }, "السعر", keyboard = KeyboardType.Decimal)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = hot,
                onCheckedChange = { hot = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Wood,
                    checkedTrackColor = Gold2,
                    uncheckedThumbColor = Mute,
                    uncheckedTrackColor = Iv2,
                ),
            )
            Text("مشروب ساخن", modifier = Modifier.padding(start = 10.dp), fontFamily = Tajawal, fontWeight = FontWeight.Bold)
        }
        NeuField(ingredients, { ingredients = it }, "المكونات (افصلها بفاصلة)", singleLine = false, minLines = 2)
        NeuField(about, { about = it }, "وصف قصير (اختياري)", singleLine = false, minLines = 2)

        NeuButton(
            "إضافة المنتج",
            onClick = {
                vm.addProduct(
                    ar = ar.trim(),
                    en = en.trim(),
                    cat = cat,
                    price = price.trim().replace(',', '.').toDoubleOrNull(),
                    hot = hot,
                    about = about.trim(),
                    ingredients = ingredients.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                ) {
                    ar = ""; en = ""; price = ""; ingredients = ""; about = ""; hot = false
                }
            },
            enabled = !vm.busy && vm.cutPreview != null && ar.isNotBlank() && cat.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.height(16.dp))
    }
}

// ---------------------------------------------------------------- Prices

@Composable
fun PricesScreen(vm: AppState) {
    val menu = vm.menu
    if (menu == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ما انحمّل المنيو بعد", fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
            NeuButton("إعادة التحميل", onClick = { vm.reload() }, modifier = Modifier.padding(top = 12.dp))
        }
        return
    }

    var currency by rememberSaveable(menu) { mutableStateOf(menu.currency) }
    val texts = remember(menu) {
        mutableStateMapOf<String, String>().apply {
            menu.items.forEach { put(it.id, it.price?.let { p -> Receipt.formatMoney(p, "") } ?: "") }
        }
    }
    val groups = menu.cats.map { c -> c to menu.items.filter { it.cat == c } } +
        listOf("أخرى" to menu.items.filter { it.cat !in menu.cats })

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { NeuField(currency, { currency = it }, "رمز العملة (مثال: د.أ أو ₪)") }
        groups.forEach { (cat, list) ->
            if (list.isNotEmpty()) {
                item(key = "h-$cat") {
                    Text(
                        cat,
                        fontFamily = ArefRuqaa,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = Gold,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                items(list, key = { it.id }) { item ->
                    Row(
                        Modifier.fillMaxWidth().neu(radius = 16.dp, depth = 5.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.ar, fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
                            if (item.en.isNotBlank()) Text(item.en, color = Mute, fontSize = 12.sp, fontFamily = Tajawal)
                        }
                        Box(Modifier.width(120.dp)) {
                            NeuField(
                                value = texts[item.id].orEmpty(),
                                onValueChange = { texts[item.id] = it },
                                label = "السعر",
                                keyboard = KeyboardType.Decimal,
                            )
                        }
                    }
                }
            }
        }
        item {
            NeuButton(
                "حفظ كل الأسعار ونشرها",
                onClick = { vm.savePrices(texts.toMap(), currency) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
        }
        item { Box(Modifier.height(16.dp)) }
    }
}

// ---------------------------------------------------------------- Settings

private val textSizes = listOf("s" to "صغير", "n" to "عادي", "l" to "كبير", "t" to "عنوان")
private val alignOptions = listOf("r" to "يمين", "c" to "وسط", "l" to "يسار")
private val logoSizes = listOf("s" to "صغير", "n" to "وسط", "l" to "كبير")
private val spaceSizes = listOf("s" to "قليلة", "n" to "متوسطة", "l" to "كبيرة")
private val qrSizes = listOf("s" to "صغير", "n" to "وسط", "l" to "كبير")

@Composable
fun SettingsScreen(vm: AppState) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    when (page) {
        1 -> ConfigPage(vm) { page = 0 }
        2 -> InvoiceEditor(vm) { page = 0 }
        3 -> SitePage(vm) { page = 0 }
        4 -> ExtrasPage(vm) { page = 0 }
        else -> SettingsHome { page = it }
    }
}

@Composable
private fun SettingsHome(open: (Int) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        NeuButton("التكوين", onClick = { open(1) }, modifier = Modifier.fillMaxWidth())
        NeuButton("تصميم الفاتورة", onClick = { open(2) }, modifier = Modifier.fillMaxWidth())
        NeuButton("الإضافات", onClick = { open(4) }, modifier = Modifier.fillMaxWidth())
        NeuButton("الموقع", onClick = { open(3) }, primary = false, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ConfigPage(vm: AppState, onBack: () -> Unit) {
    val p = vm.prefs
    var owner by rememberSaveable { mutableStateOf(p.get(Keys.OWNER)) }
    var repo by rememberSaveable { mutableStateOf(p.get(Keys.REPO)) }
    var branch by rememberSaveable { mutableStateOf(p.get(Keys.BRANCH)) }
    var token by rememberSaveable { mutableStateOf(p.get(Keys.TOKEN)) }
    var shop by rememberSaveable { mutableStateOf(p.get(Keys.SHOP)) }
    var printer by rememberSaveable { mutableStateOf(p.get(Keys.PRINTER)) }
    var paper by rememberSaveable { mutableStateOf(p.get(Keys.PAPER)) }
    var staffText by rememberSaveable { mutableStateOf(p.get(Keys.STAFF)) }
    var pin by rememberSaveable { mutableStateOf(p.get(Keys.PIN)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NeuButton("رجوع", onClick = onBack, primary = false)

        Text("الربط", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold)
        NeuField(owner, { owner = it }, "المالك (owner)")
        NeuField(repo, { repo = it }, "اسم المستودع")
        NeuField(branch, { branch = it }, "الفرع الذي يُنشر منه الموقع")
        NeuField(token, { token = it }, "مفتاح الربط", visual = PasswordVisualTransformation())
        NeuButton("نشر التغييرات المعلقة", onClick = { vm.syncNowClicked() }, primary = false, modifier = Modifier.fillMaxWidth())
        Text(
            if (vm.pendingCount == 0) "كل التغييرات منشورة على الموقع" else "تغييرات تنتظر النشر: ${vm.pendingCount}",
            fontFamily = Tajawal, fontWeight = FontWeight.Bold, color = if (vm.pendingCount == 0) Wood else errorColor,
        )

        Text("المحل والموظفون", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold, modifier = Modifier.padding(top = 8.dp))
        NeuField(shop, { shop = it }, "اسم المحل على الفاتورة")
        NeuField(staffText, { staffText = it }, "أسماء الموظفين (بفاصلة)")

        Text("الطابعة", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold, modifier = Modifier.padding(top = 8.dp))
        Text("عرض ورق الطابعة", fontFamily = Tajawal, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeuChip("80 مم", selected = paper == "80", onClick = { paper = "80" })
            NeuChip("58 مم", selected = paper == "58", onClick = { paper = "58" })
        }
        NeuField(printer, { printer = it }, "عنوان IP للطابعة")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeuButton("بحث على الشبكة", onClick = { vm.scanPrinters() }, enabled = !vm.busy)
            NeuButton("طباعة تجريبية", onClick = { vm.testPrint() }, enabled = !vm.busy && printer.isNotBlank(), primary = false)
        }
        vm.foundPrinters.forEach { ip ->
            NeuButton("طابعة على $ip", onClick = { printer = ip }, primary = false, modifier = Modifier.fillMaxWidth())
        }
        NeuButton("طباعة رمز QR للمنيو", onClick = { vm.printQr() }, enabled = !vm.busy && printer.isNotBlank(), primary = false, modifier = Modifier.fillMaxWidth())

        Text("الأمان", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold, modifier = Modifier.padding(top = 8.dp))
        NeuField(pin, { pin = it.filter { c -> c.isDigit() }.take(8) }, "رمز الإدارة PIN (اتركه فاضي بدون قفل)", keyboard = KeyboardType.NumberPassword, visual = PasswordVisualTransformation())

        NeuButton(
            "حفظ",
            onClick = {
                vm.saveSettings(
                    mapOf(
                        Keys.OWNER to owner,
                        Keys.REPO to repo,
                        Keys.BRANCH to branch,
                        Keys.TOKEN to token,
                        Keys.SHOP to shop,
                        Keys.PAPER to paper,
                        Keys.PRINTER to printer,
                        Keys.STAFF to staffText,
                        Keys.PIN to pin,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        NeuButton("تحديث المنيو من الموقع", onClick = { vm.reload() }, primary = false, modifier = Modifier.fillMaxWidth())
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun SitePage(vm: AppState, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NeuButton("رجوع", onClick = onBack, primary = false)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl(vm.prefs.get(Keys.SITE))
                }
            },
        )
    }
}

@Composable
private fun ExtrasPage(vm: AppState, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    val list = vm.extras
    val currency = vm.menu?.currency.orEmpty()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { NeuButton("رجوع", onClick = onBack, primary = false) }
        item {
            Text(
                "الإضافات اللي تنحط على الأصناف بالكاشير، مثل الحليب والنسكافيه. كل إضافة تطلع بالفاتورة باسمها وسعرها.",
                color = Mute, fontFamily = Tajawal,
            )
        }
        item {
            NeuCard {
                NeuField(name, { name = it }, "اسم الإضافة")
                NeuField(price, { price = it }, "السعر", keyboard = KeyboardType.Decimal)
                NeuButton(
                    "إضافة",
                    onClick = {
                        val p = price.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
                        vm.saveExtras(list + Extra(name.trim(), p))
                        name = ""
                        price = ""
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(list) { e ->
            NeuCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(e.name, fontFamily = ElMessiri, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(money(e.price, currency), color = Gold, fontFamily = Tajawal, fontWeight = FontWeight.Bold)
                    NeuChip("حذف", selected = false, onClick = { vm.saveExtras(list.filterNot { it == e }) })
                }
            }
        }
        item { Box(Modifier.height(16.dp)) }
    }
}

/** Shows a row of choices; the selected one is raised. */
@Composable
private fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (code, label) ->
            NeuChip(label, selected = selected == code, onClick = { onPick(code) })
        }
    }
}

@Composable
private fun InvoiceEditor(vm: AppState, onBack: () -> Unit) {
    var blocks by remember { mutableStateOf(vm.receiptBlocks()) }
    var selected by remember { mutableIntStateOf(-1) }
    var rendered by remember { mutableStateOf<Receipt.Rendered?>(null) }

    // Redraw the page shortly after each change, so typing stays smooth
    LaunchedEffect(blocks, selected) {
        delay(120)
        rendered = withContext(Dispatchers.Default) { vm.renderReceipt(blocks, selected) }
    }

    fun change(i: Int, b: ReceiptBlock) {
        blocks = blocks.toMutableList().also { it[i] = b }
    }

    fun move(i: Int, delta: Int) {
        val j = i + delta
        if (j !in blocks.indices) return
        val list = blocks.toMutableList()
        list[i] = list[j].also { list[j] = list[i] }
        blocks = list
        selected = j
    }

    fun remove(i: Int) {
        blocks = blocks.filterIndexed { k, _ -> k != i }
        selected = -1
    }

    fun insert(type: String) {
        val at = if (selected >= 0) selected + 1 else blocks.size
        blocks = blocks.toMutableList().also { it.add(at, ReceiptTemplate.newBlock(type)) }
        selected = at
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeuButton("رجوع", onClick = onBack, primary = false)
                NeuButton("حفظ التصميم", onClick = { vm.saveReceipt(blocks) }, enabled = !vm.busy)
            }
        }
        item {
            Text(
                "اضغط على أي جزء من الفاتورة لتعدله. الإطار الذهبي يبيّن الجزء المحدد.",
                color = Mute, fontFamily = Tajawal,
            )
        }
        item {
            val page = rendered
            if (page == null) {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Gold)
                }
            } else {
                Image(
                    bitmap = page.bitmap.asImageBitmap(),
                    contentDescription = "الفاتورة",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White)
                        .pointerInput(page) {
                            detectTapGestures { offset ->
                                // Map the tap from the screen to the page bitmap
                                val y = offset.y * page.bitmap.width / size.width.toFloat()
                                selected = page.boxes.indexOfFirst { box -> box != null && y >= box.top && y < box.bottom }
                            }
                        },
                )
            }
        }
        item {
            Text("أجزاء الفاتورة", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Gold)
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                blocks.forEachIndexed { i, b ->
                    NeuChip(
                        "${i + 1}. ${blockLabel(b)}",
                        selected = selected == i,
                        onClick = { selected = if (selected == i) -1 else i },
                    )
                }
            }
        }
        if (selected in blocks.indices) {
            item {
                NeuCard {
                    BlockEditor(
                        block = blocks[selected],
                        first = selected == 0,
                        last = selected == blocks.lastIndex,
                        onChange = { change(selected, it) },
                        onUp = { move(selected, -1) },
                        onDown = { move(selected, 1) },
                        onDelete = { remove(selected) },
                    )
                }
            }
        }
        item {
            Text(
                if (selected >= 0) "أضف عنصر بعد الجزء المحدد" else "أضف عنصر في آخر الفاتورة",
                fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Gold,
            )
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReceiptTemplate.types.forEach { (type, label) ->
                    NeuChip(label, selected = false, onClick = { insert(type) })
                }
            }
        }
        item {
            NeuButton(
                "طباعة تجريبية",
                onClick = { vm.printReceiptTest(blocks) },
                enabled = !vm.busy,
                primary = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            NeuButton(
                "استرجاع التصميم الافتراضي (احفظ بعدها)",
                onClick = { blocks = ReceiptTemplate.default(); selected = -1 },
                primary = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { Box(Modifier.height(16.dp)) }
    }
}

private fun blockLabel(b: ReceiptBlock): String = when (b.type) {
    "text" -> b.text.take(14).ifBlank { "نص" }
    "row" -> b.right.take(14).ifBlank { "سطر" }
    else -> ReceiptTemplate.types[b.type] ?: b.type
}

@Composable
private fun BlockEditor(
    block: ReceiptBlock,
    first: Boolean,
    last: Boolean,
    onChange: (ReceiptBlock) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                ReceiptTemplate.types[block.type] ?: block.type,
                fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Gold,
                modifier = Modifier.weight(1f),
            )
            if (!first) NeuChip("أعلى", selected = false, onClick = onUp)
            if (!last) NeuChip("أسفل", selected = false, onClick = onDown)
            NeuChip("حذف", selected = false, onClick = onDelete)
        }
        when (block.type) {
            "text" -> {
                NeuField(block.text, { onChange(block.copy(text = it)) }, "النص (يقبل المتغيرات)")
                ChoiceRow(alignOptions, block.align) { onChange(block.copy(align = it)) }
                ChoiceRow(textSizes, block.size) { onChange(block.copy(size = it)) }
                NeuChip("عريض", selected = block.bold, onClick = { onChange(block.copy(bold = !block.bold)) })
            }
            "row" -> {
                NeuField(block.right, { onChange(block.copy(right = it)) }, "الاسم (يمين)")
                NeuField(block.left, { onChange(block.copy(left = it)) }, "القيمة (يسار)")
                ChoiceRow(textSizes, block.size) { onChange(block.copy(size = it)) }
                NeuChip("عريض", selected = block.bold, onClick = { onChange(block.copy(bold = !block.bold)) })
            }
            "logo" -> ChoiceRow(logoSizes, block.size) { onChange(block.copy(size = it)) }
            "qr" -> {
                NeuField(block.right, { onChange(block.copy(right = it)) }, "البيانات في الكود (الرابط)")
                NeuField(block.text, { onChange(block.copy(text = it)) }, "نص تحت الكود (اختياري)")
                ChoiceRow(qrSizes, block.size) { onChange(block.copy(size = it)) }
            }
            "space" -> ChoiceRow(spaceSizes, block.size) { onChange(block.copy(size = it)) }
            "items" -> Text("تنعرض كل الأصناف مع ملاحظاتها تلقائياً", color = Mute, fontFamily = Tajawal, fontSize = 13.sp)
            "line" -> Text("خط فاصل منقّط", color = Mute, fontFamily = Tajawal, fontSize = 13.sp)
        }
    }
}
