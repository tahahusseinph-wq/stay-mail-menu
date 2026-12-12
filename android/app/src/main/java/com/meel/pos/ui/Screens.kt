package com.meel.pos.ui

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.meel.pos.data.Keys
import com.meel.pos.data.MenuItem
import com.meel.pos.print.Receipt

private val tabLabels = listOf("الكاشير", "المنتجات", "الأسعار", "الإعدادات")
private val tabIcons = listOf("🧾", "➕", "🏷", "⚙")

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

    androidx.compose.material3.Scaffold(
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
            when (tab) {
                0 -> CashierScreen(vm)
                1 -> ProductsScreen(vm)
                2 -> PricesScreen(vm)
                else -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun BrandHeader(title: String) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)) {
        Text("ابقى ميل", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Gold)
        Text(title, fontFamily = Tajawal, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Mute)
    }
}

@Composable
private fun NavBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .neu(radius = 26.dp, depth = 8.dp)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                Text(tabIcons[i], fontSize = 18.sp)
                Text(
                    label,
                    fontFamily = Tajawal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (on) Gold else Mute,
                )
            }
        }
    }
}

private fun money(value: Double?, currency: String): String =
    if (value == null) "بدون سعر" else Receipt.formatMoney(value, currency)

private fun imageUrl(vm: AppState, item: MenuItem): String {
    val base = vm.prefs.get(Keys.SITE).trimEnd('/')
    return "$base/${item.img}"
}

// ---------------------------------------------------------------- Cashier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierScreen(vm: AppState) {
    val menu = vm.menu
    var selectedCat by rememberSaveable { mutableStateOf<String?>(null) }
    var showCart by remember { mutableStateOf(false) }

    if (menu == null) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("ما انحمّل المنيو بعد", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("تأكد من بيانات GitHub في الإعدادات", color = Mute, modifier = Modifier.padding(vertical = 8.dp))
            NeuButton("إعادة التحميل", onClick = { vm.reload() })
        }
        return
    }

    val visible = if (selectedCat == null) menu.items else menu.items.filter { it.cat == selectedCat }
    val count = vm.cart.values.sum()

    Column(Modifier.fillMaxSize()) {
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
                        .neu(radius = 22.dp, depth = 7.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(interactionSource = interaction, indication = null) { vm.addToCart(item.id) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(ArchShape)
                            .background(Iv2),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = imageUrl(vm, item),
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
                        money(item.price, menu.currency),
                        fontFamily = Tajawal,
                        fontWeight = FontWeight.Bold,
                        color = Gold,
                    )
                    if (qty > 0) {
                        Text("في السلة: $qty", color = Wood, fontSize = 12.sp, fontFamily = Tajawal)
                    }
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
        ModalBottomSheet(
            onDismissRequest = { showCart = false },
            containerColor = Iv,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("الفاتورة", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Gold)
                val lines = vm.cartLines()
                if (lines.isEmpty()) Text("السلة فاضية", color = Mute)
                lines.forEach { (item, qty) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(item.ar, fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
                            Text(money(item.price, menu.currency), color = Mute, fontFamily = Tajawal)
                        }
                        NeuButton("−", onClick = { vm.changeQty(item.id, -1) }, primary = false, modifier = Modifier.width(52.dp))
                        Text("$qty", modifier = Modifier.padding(horizontal = 12.dp), fontWeight = FontWeight.Bold)
                        NeuButton("+", onClick = { vm.changeQty(item.id, 1) }, primary = false, modifier = Modifier.width(52.dp))
                    }
                }
                HorizontalDivider(color = Gold2)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("المجموع", fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(money(vm.cartTotal(), menu.currency), fontFamily = ElMessiri, fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
                NeuButton("تفريغ السلة", onClick = { vm.cart.clear() }, primary = false, modifier = Modifier.fillMaxWidth())
                Spacer16()
            }
        }
    }
}

@Composable
private fun Spacer16() = Box(Modifier.height(16.dp))

// ---------------------------------------------------------------- Products

@Composable
fun ProductsScreen(vm: AppState) {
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
        Text(
            "اختر الصورة، والتطبيق يقصّ الخلفية تلقائياً.",
            color = Mute, fontFamily = Tajawal, fontSize = 14.sp,
        )

        NeuButton(
            "اختيار صورة",
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !vm.busy,
            primary = false,
            modifier = Modifier.fillMaxWidth(),
        )

        vm.cutPreview?.let { bmp ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .neu(radius = 24.dp, depth = 6.dp, pressed = true, fill = Iv2)
                    .padding(14.dp),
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
            "نشر على الموقع",
            onClick = {
                vm.publishProduct(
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
        Spacer16()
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
        item {
            NeuField(currency, { currency = it }, "رمز العملة (مثال: د.أ أو ₪)")
        }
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
                        Modifier
                            .fillMaxWidth()
                            .neu(radius = 16.dp, depth = 5.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.ar, fontFamily = ElMessiri, fontWeight = FontWeight.Bold)
                            if (item.en.isNotBlank()) {
                                Text(item.en, color = Mute, fontSize = 12.sp, fontFamily = Tajawal)
                            }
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

@Composable
fun SettingsScreen(vm: AppState) {
    val p = vm.prefs
    var owner by rememberSaveable { mutableStateOf(p.get(Keys.OWNER)) }
    var repo by rememberSaveable { mutableStateOf(p.get(Keys.REPO)) }
    var branch by rememberSaveable { mutableStateOf(p.get(Keys.BRANCH)) }
    var token by rememberSaveable { mutableStateOf(p.get(Keys.TOKEN)) }
    var site by rememberSaveable { mutableStateOf(p.get(Keys.SITE)) }
    var shop by rememberSaveable { mutableStateOf(p.get(Keys.SHOP)) }
    var printer by rememberSaveable { mutableStateOf(p.get(Keys.PRINTER)) }
    var paper by rememberSaveable { mutableStateOf(p.get(Keys.PAPER)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("GitHub", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold)
        NeuField(owner, { owner = it }, "المالك (owner)")
        NeuField(repo, { repo = it }, "اسم المستودع")
        NeuField(branch, { branch = it }, "الفرع الذي يُنشر منه الموقع")
        NeuField(token, { token = it }, "توكن GitHub (Contents: Read & Write)", visual = PasswordVisualTransformation())
        NeuField(site, { site = it }, "رابط الموقع")

        Text("الفاتورة", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold, modifier = Modifier.padding(top = 8.dp))
        NeuField(shop, { shop = it }, "اسم المحل على الفاتورة")
        Text("عرض ورق الطابعة", fontFamily = Tajawal, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeuChip("80 مم", selected = paper == "80", onClick = { paper = "80" })
            NeuChip("58 مم", selected = paper == "58", onClick = { paper = "58" })
        }

        Text("الطابعة", fontFamily = ArefRuqaa, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Gold, modifier = Modifier.padding(top = 8.dp))
        NeuField(printer, { printer = it }, "عنوان IP للطابعة")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeuButton("بحث على الشبكة", onClick = { vm.scanPrinters() }, enabled = !vm.busy)
            NeuButton("طباعة تجريبية", onClick = { vm.testPrint() }, enabled = !vm.busy && printer.isNotBlank(), primary = false)
        }
        vm.foundPrinters.forEach { ip ->
            NeuButton("طابعة على $ip", onClick = { printer = ip }, primary = false, modifier = Modifier.fillMaxWidth())
        }

        NeuButton(
            "حفظ الإعدادات",
            onClick = {
                vm.prefs.set(Keys.PRINTER, printer.trim())
                vm.saveSettings(
                    mapOf(
                        Keys.OWNER to owner,
                        Keys.REPO to repo,
                        Keys.BRANCH to branch,
                        Keys.TOKEN to token,
                        Keys.SITE to site,
                        Keys.SHOP to shop,
                        Keys.PAPER to paper,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        NeuButton("تحديث المنيو من الموقع", onClick = { vm.reload() }, primary = false, modifier = Modifier.fillMaxWidth())
        Spacer16()
    }
}
