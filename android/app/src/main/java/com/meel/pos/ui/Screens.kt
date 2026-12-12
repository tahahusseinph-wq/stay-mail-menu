package com.meel.pos.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.meel.pos.AppState
import com.meel.pos.data.Keys
import com.meel.pos.data.MenuItem
import com.meel.pos.print.Receipt
import androidx.compose.ui.unit.sp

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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                tabLabels.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(tabIcons[i]) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when (tab) {
                0 -> CashierScreen(vm)
                1 -> ProductsScreen(vm)
                2 -> PricesScreen(vm)
                else -> SettingsScreen(vm)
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
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("ما انحمّل المنيو بعد", style = MaterialTheme.typography.titleMedium)
            Text("تأكد من بيانات GitHub في الإعدادات", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { vm.reload() }, modifier = Modifier.padding(top = 16.dp)) { Text("إعادة التحميل") }
        }
        return
    }

    val visible = if (selectedCat == null) menu.items else menu.items.filter { it.cat == selectedCat }
    val count = vm.cart.values.sum()

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = selectedCat == null,
                    onClick = { selectedCat = null },
                    label = { Text("الكل") },
                )
            }
            items(menu.cats) { c ->
                FilterChip(
                    selected = selectedCat == c,
                    onClick = { selectedCat = c },
                    label = { Text(c) },
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(visible, key = { it.id }) { item ->
                val qty = vm.cart[item.id] ?: 0
                Card(
                    onClick = { vm.addToCart(item.id) },
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                ) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = imageUrl(vm, item),
                            contentDescription = item.ar,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                        )
                        Text(item.ar, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(money(item.price, menu.currency), color = MaterialTheme.colorScheme.primary)
                        if (qty > 0) {
                            Text("في السلة: $qty", color = MaterialTheme.colorScheme.secondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "المجموع: ${money(vm.cartTotal(), menu.currency)}",
                    fontWeight = FontWeight.Bold,
                )
                Button(onClick = { showCart = true }, enabled = count > 0) {
                    Text("السلة ($count)")
                }
            }
        }
    }

    if (showCart) {
        ModalBottomSheet(onDismissRequest = { showCart = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الفاتورة", style = MaterialTheme.typography.titleLarge)
                val lines = vm.cartLines()
                if (lines.isEmpty()) {
                    Text("السلة فاضية")
                }
                lines.forEach { (item, qty) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.ar, fontWeight = FontWeight.Bold)
                            Text(money(item.price, menu.currency), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { vm.changeQty(item.id, -1) }) { Text("−") }
                        Text(" $qty ", modifier = Modifier.padding(horizontal = 8.dp))
                        OutlinedButton(onClick = { vm.changeQty(item.id, 1) }) { Text("+") }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("المجموع", fontWeight = FontWeight.Bold)
                    Text(money(vm.cartTotal(), menu.currency), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        vm.checkout()
                        showCart = false
                    },
                    enabled = lines.isNotEmpty() && !vm.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("طباعة الفاتورة وإتمام البيع")
                }
                TextButton(onClick = { vm.cart.clear() }, modifier = Modifier.fillMaxWidth()) {
                    Text("تفريغ السلة")
                }
                Text("", modifier = Modifier.height(16.dp))
            }
        }
    }
}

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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("إضافة منتج جديد", style = MaterialTheme.typography.titleLarge)
        Text(
            "اختر صورة المنتج، التطبيق يقصّ الخلفية تلقائياً، وبعدها تعبّي البيانات وتنشر.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
            onClick = { picker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !vm.busy,
        ) { Text("اختر صورة") }

        vm.cutPreview?.let { bmp ->
            Box(
                Modifier.fillMaxWidth().height(220.dp).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "المنتج بعد القص",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
            }
            TextButton(onClick = { vm.clearPhoto() }) { Text("إلغاء الصورة") }
        }

        OutlinedTextField(
            value = ar, onValueChange = { ar = it }, singleLine = true,
            label = { Text("الاسم بالعربي") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = en, onValueChange = { en = it }, singleLine = true,
            label = { Text("الاسم بالإنجليزي (اختياري)") }, modifier = Modifier.fillMaxWidth(),
        )

        Text("التصنيف")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cats.forEach { c ->
                FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
            }
        }

        OutlinedTextField(
            value = price, onValueChange = { price = it }, singleLine = true,
            label = { Text("السعر") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = hot, onCheckedChange = { hot = it })
            Text("مشروب ساخن", modifier = Modifier.padding(start = 10.dp))
        }
        OutlinedTextField(
            value = ingredients, onValueChange = { ingredients = it }, minLines = 2,
            label = { Text("المكونات (افصلها بفاصلة)") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = about, onValueChange = { about = it }, minLines = 2,
            label = { Text("وصف قصير (اختياري)") }, modifier = Modifier.fillMaxWidth(),
        )

        Button(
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
        ) { Text("نشر على الموقع") }
    }
}

// ---------------------------------------------------------------- Prices

@Composable
fun PricesScreen(vm: AppState) {
    val menu = vm.menu
    if (menu == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ما انحمّل المنيو بعد")
            Button(onClick = { vm.reload() }, modifier = Modifier.padding(top = 12.dp)) { Text("إعادة التحميل") }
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تسعير الأصناف", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = currency, onValueChange = { currency = it }, singleLine = true,
                    label = { Text("رمز العملة (مثال: د.أ أو ₪)") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        groups.forEach { (cat, list) ->
            if (list.isNotEmpty()) {
                item(key = "h-$cat") {
                    Text(cat, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                }
                items(list, key = { it.id }) { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.ar, fontWeight = FontWeight.Bold)
                            if (item.en.isNotBlank()) Text(item.en, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                        OutlinedTextField(
                            value = texts[item.id].orEmpty(),
                            onValueChange = { texts[item.id] = it },
                            singleLine = true,
                            label = { Text("السعر") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(120.dp),
                        )
                    }
                }
            }
        }
        item {
            Button(
                onClick = { vm.savePrices(texts.toMap(), currency) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) { Text("حفظ كل الأسعار ونشرها") }
        }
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("GitHub", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(owner, { owner = it }, label = { Text("المالك (owner)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(repo, { repo = it }, label = { Text("اسم المستودع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(branch, { branch = it }, label = { Text("الفرع الذي يُنشر منه الموقع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            token, { token = it }, label = { Text("توكن GitHub (صلاحية Contents: Read & Write)") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(site, { site = it }, label = { Text("رابط الموقع") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("الفاتورة", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(shop, { shop = it }, label = { Text("اسم المحل على الفاتورة") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("عرض ورق الطابعة", modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = paper == "80", onClick = { paper = "80" }, label = { Text("80 مم") })
            FilterChip(selected = paper == "58", onClick = { paper = "58" }, label = { Text("58 مم") })
        }

        Text("الطابعة", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(
            printer, { printer = it }, label = { Text("عنوان IP للطابعة") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.scanPrinters() }, enabled = !vm.busy) { Text("بحث على الشبكة") }
            OutlinedButton(onClick = { vm.testPrint() }, enabled = !vm.busy && printer.isNotBlank()) { Text("طباعة تجريبية") }
        }
        vm.foundPrinters.forEach { ip ->
            OutlinedButton(onClick = { printer = ip }, modifier = Modifier.fillMaxWidth()) { Text("طابعة على $ip") }
        }

        Button(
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
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) { Text("حفظ الإعدادات") }

        OutlinedButton(onClick = { vm.reload() }, modifier = Modifier.fillMaxWidth()) {
            Text("تحديث المنيو من الموقع")
        }
    }
}
