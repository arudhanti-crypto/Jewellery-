package com.example.jewellerymanager

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Product(
    val id: Long, val code: String, val name: String, val category: String,
    val quantity: Int, val cost: Double, val price: Double
)

class JewelleryDb(context: Context) : SQLiteOpenHelper(context, "jewellery_business.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE products(
            id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT NOT NULL, name TEXT NOT NULL,
            category TEXT NOT NULL, quantity INTEGER NOT NULL, cost REAL NOT NULL, price REAL NOT NULL)""")
        db.execSQL("""CREATE TABLE expenses(
            id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, amount REAL NOT NULL, date TEXT NOT NULL)""")
        db.execSQL("""CREATE TABLE customers(
            id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '')""")
        db.execSQL("""CREATE TABLE orders(
            id INTEGER PRIMARY KEY AUTOINCREMENT, customer TEXT NOT NULL, description TEXT NOT NULL,
            amount REAL NOT NULL, status TEXT NOT NULL)""")
        db.execSQL("""CREATE TABLE materials(
            id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, unit TEXT NOT NULL,
            quantity REAL NOT NULL, reorder_level REAL NOT NULL, cost REAL NOT NULL)""")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun products(): List<Product> {
        val out = mutableListOf<Product>()
        readableDatabase.rawQuery("SELECT * FROM products ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out.add(Product(c.getLong(0), c.getString(1), c.getString(2),
                c.getString(3), c.getInt(4), c.getDouble(5), c.getDouble(6)))
        }
        return out
    }
    fun saveProduct(p: Product) {
        val v = ContentValues().apply {
            put("code", p.code); put("name", p.name); put("category", p.category)
            put("quantity", p.quantity); put("cost", p.cost); put("price", p.price)
        }
        if (p.id == 0L) writableDatabase.insert("products", null, v)
        else writableDatabase.update("products", v, "id=?", arrayOf(p.id.toString()))
    }
    fun deleteProduct(id: Long) { writableDatabase.delete("products", "id=?", arrayOf(id.toString())) }
    fun backup(): String {
        val root = JSONObject().put("format", "homemade-jewellery-backup")
            .put("version", 1).put("createdAt", System.currentTimeMillis())
        val tables = listOf("products", "expenses", "customers", "orders", "materials")
        for (table in tables) {
            val arr = JSONArray()
            readableDatabase.rawQuery("SELECT * FROM $table", null).use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        when (c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_INTEGER -> row.put(c.getColumnName(i), c.getLong(i))
                            android.database.Cursor.FIELD_TYPE_FLOAT -> row.put(c.getColumnName(i), c.getDouble(i))
                            android.database.Cursor.FIELD_TYPE_NULL -> row.put(c.getColumnName(i), JSONObject.NULL)
                            else -> row.put(c.getColumnName(i), c.getString(i))
                        }
                    }
                    arr.put(row)
                }
            }
            root.put(table, arr)
        }
        return root.toString(2)
    }
    fun restore(json: String) {
        val root = JSONObject(json)
        require(root.optString("format") == "homemade-jewellery-backup") { "This is not a Jewellery Manager backup." }
        require(root.optInt("version") == 1) { "Unsupported backup version." }
        val tables = listOf("products", "expenses", "customers", "orders", "materials")
        val db = writableDatabase
        db.beginTransaction()
        try {
            tables.forEach { table ->
                db.delete(table, null, null)
                val arr = root.optJSONArray(table) ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val values = ContentValues()
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (obj.isNull(key)) values.putNull(key)
                        else when (val value = obj.get(key)) {
                            is Int -> values.put(key, value)
                            is Long -> values.put(key, value)
                            is Double -> values.put(key, value)
                            is String -> values.put(key, value)
                            else -> values.put(key, value.toString())
                        }
                    }
                    db.insertOrThrow(table, null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var db: JewelleryDb
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = JewelleryDb(this)
        setContent { JewelleryApp(db) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JewelleryApp(db: JewelleryDb) {
    var page by remember { mutableStateOf("Dashboard") }
    var refresh by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Product?>(null) }
    var message by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("English") }
    val products = remember(refresh) { db.products() }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            // File writing is handled through the content resolver supplied by the activity context below.
        }.onFailure { message = it.message ?: "Backup failed" }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(db.backup().toByteArray()) }
            message = "Backup exported successfully"
        }.onFailure { message = it.message ?: "Backup failed" }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read selected file")
            db.restore(text); refresh++; message = "Backup restored. Existing records were replaced."
        }.onFailure { message = it.message ?: "Restore failed" }
    }

    MaterialTheme(colorScheme = lightColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF795548),
        secondary = androidx.compose.ui.graphics.Color(0xFFB08D57),
        background = androidx.compose.ui.graphics.Color(0xFFFAF8F5)
    )) {
        Scaffold(
            topBar = { TopAppBar(title = { Column {
                Text("Jewellery Manager", fontWeight = FontWeight.Bold)
                Text("HANDMADE BUSINESS", style = MaterialTheme.typography.labelSmall)
            } }, actions = {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.Language, "Language") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        listOf("English", "ગુજરાતી", "हिन्दी").forEach { DropdownMenuItem(
                            text = { Text(it) }, onClick = { language = it; menu = false }) }
                    }
                }
            }) },
            bottomBar = {
                NavigationBar {
                    listOf("Dashboard", "Products", "Backup").forEach { item ->
                        NavigationBarItem(selected = page == item, onClick = { page = item },
                            icon = { Icon(when(item) {
                                "Dashboard" -> Icons.Default.Dashboard
                                "Products" -> Icons.Default.Inventory2
                                else -> Icons.Default.CloudUpload
                            }, item) }, label = { Text(item) })
                    }
                }
            },
            floatingActionButton = {
                if (page == "Products") FloatingActionButton(onClick = { edit = null; showAdd = true }) {
                    Icon(Icons.Default.Add, "Add product")
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                when (page) {
                    "Dashboard" -> Dashboard(products)
                    "Products" -> ProductList(products, onEdit = { edit = it; showAdd = true },
                        onDelete = { db.deleteProduct(it); refresh++ })
                    else -> BackupScreen(onBackup = { backupLauncher.launch("JewelleryBackup_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.json") },
                        onRestore = { restoreLauncher.launch(arrayOf("application/json", "text/*")) })
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    AssistChip(onClick = { message = "" }, label = { Text(message) }, leadingIcon = {
                        Icon(Icons.Default.Info, null)
                    })
                }
            }
        }
        if (showAdd) ProductDialog(edit, onDismiss = { showAdd = false }, onSave = {
            db.saveProduct(it); refresh++; showAdd = false
        })
    }
}

@Composable
fun Dashboard(products: List<Product>) {
    val stock = products.sumOf { it.quantity }
    val value = products.sumOf { it.quantity * it.cost }
    Text("Business overview", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard("Products", products.size.toString(), Icons.Default.Inventory2, Modifier.weight(1f))
        MetricCard("Units in stock", stock.toString(), Icons.Default.Warehouse, Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    MetricCard("Estimated stock cost", "₹%.2f".format(value), Icons.Default.CurrencyRupee, Modifier.fillMaxWidth())
    Spacer(Modifier.height(18.dp))
    Text("Quick overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Text(if (products.isEmpty()) "Start by adding your first handmade jewellery product." else
        "You have ${products.size} product types recorded. Keep quantities and prices up to date.")
    Spacer(Modifier.height(16.dp))
    Text("Next modules: raw materials, production, customers, orders, sales and expenses.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable
fun MetricCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.bodySmall)
        }
    }
}
@Composable
fun ProductList(products: List<Product>, onEdit: (Product) -> Unit, onDelete: (Long) -> Unit) {
    Text("Jewellery products", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text("Add, update and track your handmade items.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    if (products.isEmpty()) {
        Card { Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Diamond, null, modifier = Modifier.size(42.dp))
            Text("No products yet", fontWeight = FontWeight.SemiBold)
            Text("Tap + to add your first product.")
        } }
    } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(products, key = { it.id }) { p ->
            Card {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        Text("${p.code} • ${p.category}", style = MaterialTheme.typography.bodySmall)
                        Text("Stock: ${p.quantity}  |  Cost: ₹${p.cost}  |  Sell: ₹${p.price}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { onEdit(p) }) { Icon(Icons.Default.Edit, "Edit") }
                    IconButton(onClick = { onDelete(p.id) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
    }
}
@Composable
fun BackupScreen(onBackup: () -> Unit, onRestore: () -> Unit) {
    Text("Backup & restore", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text("Move your business records between phones using a backup file. Each phone keeps its own offline database.")
    Spacer(Modifier.height(16.dp))
    Card {
        Column(Modifier.padding(16.dp)) {
            Icon(Icons.Default.FileUpload, null, tint = MaterialTheme.colorScheme.primary)
            Text("Export backup", fontWeight = FontWeight.SemiBold)
            Text("Save all supported records as a JSON backup file.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Text("Create backup") }
        }
    }
    Spacer(Modifier.height(12.dp))
    Card {
        Column(Modifier.padding(16.dp)) {
            Icon(Icons.Default.FileDownload, null, tint = MaterialTheme.colorScheme.primary)
            Text("Restore backup", fontWeight = FontWeight.SemiBold)
            Text("Restore replaces existing records on this phone. Export a backup first if you need to keep them.")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text("Choose backup file") }
        }
    }
}
@Composable
fun ProductDialog(existing: Product?, onDismiss: () -> Unit, onSave: (Product) -> Unit) {
    var code by remember { mutableStateOf(existing?.code ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Earrings") }
    var quantity by remember { mutableStateOf(existing?.quantity?.toString() ?: "0") }
    var cost by remember { mutableStateOf(existing?.cost?.toString() ?: "0") }
    var price by remember { mutableStateOf(existing?.price?.toString() ?: "0") }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add jewellery product" else "Edit product") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(code, { code = it }, label = { Text("Product code") }, singleLine = true)
                OutlinedTextField(name, { name = it }, label = { Text("Product name *") }, singleLine = true)
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(quantity, { quantity = it }, label = { Text("Stock quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(cost, { cost = it }, label = { Text("Making / unit cost (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text("Selling price (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        }, confirmButton = { Button(onClick = {
            val q = quantity.toIntOrNull(); val c = cost.toDoubleOrNull(); val s = price.toDoubleOrNull()
            if (name.isBlank() || q == null || q < 0 || c == null || s == null || c < 0 || s < 0) error = "Enter a name and valid non-negative numbers."
            else onSave(Product(existing?.id ?: 0L, code.ifBlank { "JWL-${System.currentTimeMillis() % 100000}" },
                name.trim(), category.ifBlank { "Other" }, q, c, s))
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
