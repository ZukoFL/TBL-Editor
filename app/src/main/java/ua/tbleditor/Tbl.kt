package ua.tbleditor

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.atomic.AtomicLong

/** Тип рядка в .tbl файлі. */
enum class Kind {
    NORMAL,   // 80=А
    END,      // /FF=<end>   кінець тексту
    NEWLINE,  // *FE         перенос рядка
    RAW       // будь-який інший рядок — зберігаємо як є, щоб нічого не загубити
}

data class Entry(val id: Long, val hex: String, val value: String, val kind: Kind)

enum class Enc(val title: String, val hint: String) {
    UTF8("UTF-8", "Сучасний стандарт, кирилиця працює всюди"),
    UTF8_BOM("UTF-8 з BOM", "Для старих програм під Windows"),
    SJIS("Shift-JIS", "Японські таблиці та старі утиліти"),
    UTF16LE("UTF-16 LE", "«Юнікод» з Блокнота Windows"),
    UTF16BE("UTF-16 BE", "Рідкісний варіант UTF-16"),
    CP1251("Windows-1251", "Стара кирилиця Windows (cp1251)");

    /** Номер кодування для рядка «cp…» на початку таблиці Kruptar. */
    val cp: Int get() = when (this) {
        UTF8, UTF8_BOM -> 65001
        SJIS -> 932
        UTF16LE -> 1200
        UTF16BE -> 1201
        CP1251 -> 1251
    }
}

/** Як у файлі записані службові коди. */
enum class Style(val title: String, val hint: String) {
    STANDARD("Стандартний", "/FF=<end> і *FE — WindHex, Atlas, Cartographer"),
    KRUPTAR("Kruptar", "Перенос — просто код, кінці рядків після «ends»")
}

data class ParsedTable(val entries: List<Entry>, val style: Style)

data class Analysis(
    val errors: Map<Long, String>,   // id запису → опис помилки
    val service: Int,
    val multi: Int,
    val raw: Int
)

data class FillPlan(val items: List<Pair<String, String>>, val error: String?)

object Tbl {
    private val ids = AtomicLong(1)
    fun newId(): Long = ids.getAndIncrement()

    private val SJIS: Charset by lazy { Charset.forName("Shift_JIS") }
    private val WIN1251: Charset by lazy { Charset.forName("windows-1251") }
    private val CP_HEADER = Regex("^cp(\\d+)$", RegexOption.IGNORE_CASE)

    fun isCpHeader(line: String) = CP_HEADER.matches(line.trim())

    private fun charsetOf(enc: Enc): Charset = when (enc) {
        Enc.SJIS -> SJIS
        Enc.CP1251 -> WIN1251
        Enc.UTF16LE -> Charsets.UTF_16LE
        Enc.UTF16BE -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }

    /** Рядок «cp1251» на початку файлу (так кодування вказує Kruptar). */
    private fun headerEnc(bytes: ByteArray): Enc? {
        val end = bytes.indexOf('\n'.code.toByte()).let { if (it < 0) minOf(bytes.size, 16) else it }
        if (end > 16) return null
        val m = CP_HEADER.matchEntire(String(bytes, 0, end, Charsets.ISO_8859_1).trim()) ?: return null
        return Enc.entries.firstOrNull { it.cp == m.groupValues[1].toInt() && it != Enc.UTF8_BOM }
    }

    private fun strict(cs: Charset, bytes: ByteArray): String? = try {
        cs.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        null
    }

    fun normHex(s: String): String = s.filter { !it.isWhitespace() }.uppercase()

    fun isHexChars(h: String): Boolean = h.all { it in '0'..'9' || it in 'A'..'F' }

    fun isValidHex(h: String): Boolean = h.isNotEmpty() && h.length % 2 == 0 && isHexChars(h)

    // ---------- читання ----------

    private fun splitKeyValue(body: String): Pair<String, String> {
        val eq = body.indexOf('=')
        return if (eq < 0) normHex(body) to "" else normHex(body.substring(0, eq)) to body.substring(eq + 1)
    }

    fun parseLine(raw: String): Entry {
        val l = raw.trimEnd('\r')
        if (l.startsWith("/") || l.startsWith("*")) {
            val (hex, value) = splitKeyValue(l.substring(1))
            if (isValidHex(hex)) {
                val kind = if (l[0] == '/') Kind.END else Kind.NEWLINE
                return Entry(newId(), hex, value, kind)
            }
        } else {
            val eq = l.indexOf('=')
            if (eq > 0) {
                val hex = normHex(l.substring(0, eq))
                if (isValidHex(hex)) return Entry(newId(), hex, l.substring(eq + 1), Kind.NORMAL)
            }
        }
        return Entry(newId(), "", l, Kind.RAW)
    }

    private fun isEndsLine(l: String) = l.trim().equals("ends", ignoreCase = true)

    fun parseTable(text: String): ParsedTable {
        val lines = text.removePrefix("\uFEFF").split('\n').map { it.trimEnd('\r') }.filter { it.isNotBlank() }
        if (lines.none { isEndsLine(it) }) return ParsedTable(lines.map { parseLine(it) }, Style.STANDARD)
        // Формат Kruptar: код без «=» — перенос рядка, після «ends» — кінці рядків.
        var afterEnds = false
        val out = ArrayList<Entry>()
        for (l in lines) {
            if (isEndsLine(l)) { afterEnds = true; continue }
            val bare = normHex(l)
            if (!l.contains('=') && isValidHex(bare)) {
                out.add(Entry(newId(), bare, "", if (afterEnds) Kind.END else Kind.NEWLINE))
            } else {
                out.add(parseLine(l))
            }
        }
        return ParsedTable(out, Style.KRUPTAR)
    }

    fun parse(text: String): List<Entry> = parseTable(text).entries

    /** Байти файлу → текст + кодування, яке вдалося розпізнати. */
    fun decode(bytes: ByteArray): Pair<String, Enc> {
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        if (bytes.size >= 3 && b(0) == 0xEF && b(1) == 0xBB && b(2) == 0xBF) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to Enc.UTF8_BOM
        }
        if (bytes.size >= 2 && b(0) == 0xFF && b(1) == 0xFE) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to Enc.UTF16LE
        }
        if (bytes.size >= 2 && b(0) == 0xFE && b(1) == 0xFF) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to Enc.UTF16BE
        }
        // UTF-16 без BOM: латиниця дає нульовий байт у кожній парі.
        if (bytes.size >= 4) {
            val n = minOf(bytes.size, 2000) / 2 * 2
            var zeroOdd = 0
            var zeroEven = 0
            for (i in 0 until n) if (bytes[i].toInt() == 0) { if (i % 2 == 1) zeroOdd++ else zeroEven++ }
            val half = n / 2
            if (zeroOdd > half * 0.3 && zeroEven < half * 0.05) return String(bytes, Charsets.UTF_16LE) to Enc.UTF16LE
            if (zeroEven > half * 0.3 && zeroOdd < half * 0.05) return String(bytes, Charsets.UTF_16BE) to Enc.UTF16BE
        }
        headerEnc(bytes)?.let { return String(bytes, charsetOf(it)) to it }
        strict(Charsets.UTF_8, bytes)?.let { return it to Enc.UTF8 }
        strict(SJIS, bytes)?.let { t ->
            // Кирилиця в cp1251 часто «читається» як напівширинна катакана — справжні японські таблиці мають повноширинні знаки.
            val half = t.count { it in '\uFF61'..'\uFF9F' }
            val full = t.count { it.code > 0xFF && it !in '\uFF61'..'\uFF9F' }
            if (full >= half) return t to Enc.SJIS
        }
        return String(bytes, WIN1251) to Enc.CP1251
    }

    // ---------- запис ----------

    fun lineOf(e: Entry, style: Style = Style.STANDARD): String = when {
        style == Style.KRUPTAR && (e.kind == Kind.END || e.kind == Kind.NEWLINE) -> e.hex
        else -> lineOfStandard(e)
    }

    private fun lineOfStandard(e: Entry): String = when (e.kind) {
        Kind.NORMAL -> "${e.hex}=${e.value}"
        Kind.END -> if (e.value.isEmpty()) "/${e.hex}" else "/${e.hex}=${e.value}"
        Kind.NEWLINE -> if (e.value.isEmpty()) "*${e.hex}" else "*${e.hex}=${e.value}"
        Kind.RAW -> e.value
    }

    fun serialize(entries: List<Entry>, crlf: Boolean, style: Style = Style.STANDARD): String {
        val nl = if (crlf) "\r\n" else "\n"
        val lines = if (style == Style.STANDARD) {
            entries.map { lineOf(it) }
        } else {
            entries.filter { it.kind != Kind.END }.map { lineOf(it, style) } +
                "ends" + entries.filter { it.kind == Kind.END }.map { it.hex }
        }
        return lines.joinToString(separator = nl, postfix = if (lines.isEmpty()) "" else nl)
    }

    fun encode(text: String, enc: Enc): ByteArray = when (enc) {
        Enc.UTF8 -> text.toByteArray(Charsets.UTF_8)
        Enc.UTF8_BOM -> byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)
        Enc.SJIS -> text.toByteArray(SJIS)
        Enc.CP1251 -> text.toByteArray(WIN1251)
        Enc.UTF16LE -> byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        Enc.UTF16BE -> byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
    }

    /** Символи, які не можна записати у вибраному кодуванні (лише для Shift-JIS). */
    fun unencodable(entries: List<Entry>, enc: Enc): String {
        if (enc != Enc.SJIS && enc != Enc.CP1251) return ""
        val encoder = charsetOf(enc).newEncoder()
        val bad = LinkedHashSet<String>()
        for (e in entries) {
            var i = 0
            val s = e.value
            while (i < s.length) {
                val cp = s.codePointAt(i)
                val ch = String(Character.toChars(cp))
                if (!encoder.canEncode(ch)) bad.add(ch)
                i += Character.charCount(cp)
            }
        }
        return bad.take(12).joinToString(" ")
    }

    /** Якщо на початку є рядок «cp…», оновлює його під вибране кодування. */
    fun withHeaderFor(entries: List<Entry>, enc: Enc): List<Entry> =
        entries.map { if (it.kind == Kind.RAW && isCpHeader(it.value)) it.copy(value = "cp${enc.cp}") else it }

    // ---------- аналіз ----------

    fun analyze(entries: List<Entry>): Analysis {
        val counts = HashMap<String, Int>()
        for (e in entries) if (e.kind != Kind.RAW) counts[e.hex] = (counts[e.hex] ?: 0) + 1
        val errors = HashMap<Long, String>()
        var service = 0
        var multi = 0
        var raw = 0
        for (e in entries) {
            if (e.kind == Kind.RAW) { raw++; continue }
            if (e.kind == Kind.END || e.kind == Kind.NEWLINE) service++
            if (e.hex.length > 2) multi++
            when {
                !isValidHex(e.hex) -> errors[e.id] = "Неправильний код"
                (counts[e.hex] ?: 0) > 1 -> errors[e.id] = "Код ${e.hex} повторюється"
            }
        }
        return Analysis(errors, service, multi, raw)
    }

    // ---------- сортування ----------

    private fun sortKey(e: Entry): Long =
        if (e.kind == Kind.RAW) -1 else (e.hex.length.toLong() shl 40) + (e.hex.toLongOrNull(16) ?: 0L)

    fun sorted(entries: List<Entry>): List<Entry> = entries.sortedBy { sortKey(it) }

    /** Куди вставити новий запис, щоб список лишався впорядкованим. */
    fun insertIndex(entries: List<Entry>, e: Entry): Int {
        val k = sortKey(e)
        val i = entries.indexOfFirst { it.kind != Kind.RAW && sortKey(it) > k }
        return if (i < 0) entries.size else i
    }

    // ---------- автозаповнення ----------

    fun fillPlan(start: String, step: Int, chars: String): FillPlan {
        val h = normHex(start)
        if (h.isEmpty()) return FillPlan(emptyList(), "Введи перший код")
        if (!isHexChars(h)) return FillPlan(emptyList(), "У коді можуть бути тільки 0–9 і A–F")
        if (h.length % 2 != 0) return FillPlan(emptyList(), "Потрібна парна кількість цифр: 1 байт = 2 цифри")
        if (h.length > 8) return FillPlan(emptyList(), "Код задовгий (максимум 4 байти)")
        val max = 1L shl (h.length * 4)
        var v = h.toLong(16)
        val items = ArrayList<Pair<String, String>>()
        var i = 0
        while (i < chars.length) {
            val cp = chars.codePointAt(i)
            i += Character.charCount(cp)
            if (cp == '\n'.code || cp == '\r'.code) continue
            if (v >= max) return FillPlan(items, "Коди закінчились: після ${"F".repeat(h.length)} місця немає")
            items.add(v.toString(16).uppercase().padStart(h.length, '0') to String(Character.toChars(cp)))
            v += step
        }
        return FillPlan(items, null)
    }
}

fun plural(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> one
        m10 in 2..4 && m100 !in 12..14 -> few
        else -> many
    }
}

fun records(n: Int): String = "$n ${plural(n, "запис", "записи", "записів")}"
fun errorsText(n: Int): String = "$n ${plural(n, "помилка", "помилки", "помилок")}"
