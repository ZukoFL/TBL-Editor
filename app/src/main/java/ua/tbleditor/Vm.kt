package ua.tbleditor

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class Screen { HOME, EDITOR, FILL }

data class Recent(val uri: String, val name: String, val count: Int, val enc: String, val time: Long, val errors: Int)

private object Recents {
    fun load(p: SharedPreferences): List<Recent> = try {
        val a = JSONArray(p.getString("recent", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Recent(o.getString("uri"), o.getString("name"), o.optInt("count"), o.optString("enc"), o.optLong("time"), o.optInt("errors"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(p: SharedPreferences, list: List<Recent>) {
        val a = JSONArray()
        for (r in list) a.put(
            JSONObject().put("uri", r.uri).put("name", r.name).put("count", r.count)
                .put("enc", r.enc).put("time", r.time).put("errors", r.errors)
        )
        p.edit().putString("recent", a.toString()).apply()
    }
}

class Vm(app: Application) : AndroidViewModel(app) {
    private val cr get() = getApplication<Application>().contentResolver
    private val prefs = app.getSharedPreferences("tbl", Context.MODE_PRIVATE)

    var screen by mutableStateOf(Screen.HOME)
    val entries = mutableStateListOf<Entry>()
    var fileName by mutableStateOf("нова_таблиця.tbl")
    var fileUri by mutableStateOf<Uri?>(null)
    var enc by mutableStateOf(Enc.UTF8)
    var crlf by mutableStateOf(true)
    var style by mutableStateOf(Style.STANDARD)
    var dirty by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var recent by mutableStateOf(Recents.load(prefs))
    var canUndo by mutableStateOf(false)

    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private val undoStack = ArrayDeque<List<Entry>>()

    fun toast(s: String) { messages.tryEmit(s) }

    // ---------- скасування ----------

    private fun snapshot() {
        undoStack.addLast(entries.toList())
        if (undoStack.size > 100) undoStack.removeFirst()
        canUndo = true
        dirty = true
    }

    fun undo() {
        val s = undoStack.removeLastOrNull() ?: return
        entries.clear()
        entries.addAll(s)
        canUndo = undoStack.isNotEmpty()
        dirty = true
    }

    private fun resetDoc(list: List<Entry>, name: String, uri: Uri?, e: Enc, nl: Boolean, st: Style = Style.STANDARD) {
        style = st
        entries.clear()
        entries.addAll(list)
        fileName = name
        fileUri = uri
        enc = e
        crlf = nl
        undoStack.clear()
        canUndo = false
        dirty = false
    }

    // ---------- файли ----------

    fun newTable() {
        resetDoc(emptyList(), "нова_таблиця.tbl", null, Enc.UTF8, true)
        screen = Screen.EDITOR
    }

    fun close() {
        resetDoc(emptyList(), "нова_таблиця.tbl", null, Enc.UTF8, true)
        screen = Screen.HOME
    }

    private fun queryName(uri: Uri): String? = try {
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }

    private fun persist(uri: Uri) {
        try {
            cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (e: Exception) {
            try {
                cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
    }

    fun open(uri: Uri, fromRecent: Recent? = null) {
        viewModelScope.launch {
            busy = true
            try {
                val (bytes, name) = withContext(Dispatchers.IO) {
                    val b = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("файл недоступний")
                    b to queryName(uri)
                }
                if (bytes.size > 8_000_000) {
                    toast("Файл завеликий — це точно таблиця .tbl?")
                    return@launch
                }
                val (text, e) = Tbl.decode(bytes)
                val parsed = Tbl.parseTable(text)
                val list = parsed.entries
                persist(uri)
                resetDoc(list, name ?: fromRecent?.name ?: "table.tbl", uri, e, text.contains("\r\n") || !text.contains('\n'), parsed.style)
                screen = Screen.EDITOR
                addRecent()
                val raw = list.count { it.kind == Kind.RAW }
                if (raw > 0) toast("Відкрито. ${records(raw)} нестандартного вигляду збережуться як є.")
            } catch (ex: Exception) {
                if (fromRecent != null) {
                    removeRecent(fromRecent)
                    toast("Файл «${fromRecent.name}» більше недоступний. Відкрий його ще раз через «Відкрити файл».")
                } else {
                    toast("Не вдалося відкрити файл: ${ex.message}")
                }
            } finally {
                busy = false
            }
        }
    }

    fun openRecent(r: Recent) = open(Uri.parse(r.uri), r)

    fun saveTo(uri: Uri) {
        viewModelScope.launch {
            busy = true
            try {
                val bytes = Tbl.encode(Tbl.serialize(Tbl.withHeaderFor(entries, enc), crlf, style), enc)
                val name = withContext(Dispatchers.IO) {
                    val os = (try {
                        cr.openOutputStream(uri, "wt")
                    } catch (e: Exception) {
                        cr.openOutputStream(uri, "rwt")
                    }) ?: error("немає доступу на запис")
                    os.use { it.write(bytes) }
                    queryName(uri)
                }
                persist(uri)
                fileUri = uri
                if (name != null) fileName = name
                dirty = false
                addRecent()
                toast("Збережено: $fileName")
            } catch (ex: Exception) {
                toast("Не вдалося зберегти сюди. Спробуй «Зберегти як…» (${ex.message})")
            } finally {
                busy = false
            }
        }
    }

    private fun addRecent() {
        val uri = fileUri ?: return
        val r = Recent(
            uri.toString(), fileName, entries.count { it.kind != Kind.RAW }, enc.title,
            System.currentTimeMillis(), Tbl.analyze(entries).errors.size
        )
        recent = (listOf(r) + recent.filter { it.uri != r.uri }).take(12)
        Recents.save(prefs, recent)
    }

    fun removeRecent(r: Recent) {
        recent = recent.filter { it.uri != r.uri }
        Recents.save(prefs, recent)
    }

    // ---------- редагування ----------

    fun applyEdit(original: Entry?, hex: String, value: String, kind: Kind, removeIds: Set<Long>) {
        snapshot()
        entries.removeAll { it.id in removeIds && it.id != original?.id }
        val i = if (original == null) -1 else entries.indexOfFirst { it.id == original.id }
        if (i >= 0) {
            entries[i] = entries[i].copy(hex = hex, value = value, kind = kind)
        } else {
            val e = Entry(Tbl.newId(), hex, value, kind)
            entries.add(Tbl.insertIndex(entries, e), e)
        }
    }

    fun delete(e: Entry) {
        snapshot()
        entries.removeAll { it.id == e.id }
    }

    // ---------- перетягування рядків ----------

    private var moveStartOrder: List<Long>? = null
    private var dirtyBeforeMove = false

    fun beginMove() {
        dirtyBeforeMove = dirty
        moveStartOrder = entries.map { it.id }
        snapshot()
    }

    fun moveLive(from: Int, to: Int) {
        if (from !in entries.indices || to !in entries.indices || from == to) return
        val e = entries.removeAt(from)
        entries.add(to, e)
    }

    fun endMove() {
        val start = moveStartOrder ?: return
        moveStartOrder = null
        if (start == entries.map { it.id }) {
            // Нічого не зрушили — прибираємо зайвий крок скасування.
            undoStack.removeLastOrNull()
            canUndo = undoStack.isNotEmpty()
            dirty = dirtyBeforeMove
        }
    }

    fun sortNow() {
        snapshot()
        val s = Tbl.sorted(entries)
        entries.clear()
        entries.addAll(s)
    }

    /** Повертає кількість доданих/змінених записів. */
    fun fill(items: List<Pair<String, String>>, replace: Boolean): Int {
        snapshot()
        var n = 0
        for ((hex, value) in items) {
            val i = entries.indexOfFirst { it.kind != Kind.RAW && it.hex == hex }
            if (i >= 0) {
                if (replace) {
                    entries[i] = entries[i].copy(value = value, kind = Kind.NORMAL)
                    n++
                }
            } else {
                val e = Entry(Tbl.newId(), hex, value, Kind.NORMAL)
                entries.add(Tbl.insertIndex(entries, e), e)
                n++
            }
        }
        return n
    }
}
