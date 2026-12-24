@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ua.tbleditor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class Filter { ALL, SERVICE, MULTI, ERRORS, RAW }

@Composable
fun EditorScreen(vm: Vm, onBack: () -> Unit, onSaveAs: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(Filter.ALL) }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    // Перетягування рядків
    val listState = rememberLazyListState()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val canReorder = query.isBlank() && filter == Filter.ALL

    fun checkSwap() {
        val id = draggingId ?: return
        val idx = vm.entries.indexOfFirst { it.id == id }
        val items = listState.layoutInfo.visibleItemsInfo
        val cur = items.firstOrNull { it.key == id } ?: return
        if (cur.index != idx) return // список ще не перемалювався після попереднього кроку
        val center = cur.offset + dragOffset + cur.size / 2f
        if (dragOffset > 0) {
            val next = items.firstOrNull { it.index == idx + 1 } ?: return
            if (center > next.offset + next.size / 2f) {
                vm.moveLive(idx, idx + 1)
                dragOffset -= next.size
            }
        } else if (dragOffset < 0) {
            val prev = items.firstOrNull { it.index == idx - 1 } ?: return
            if (center < prev.offset + prev.size / 2f) {
                vm.moveLive(idx, idx - 1)
                dragOffset += prev.size
            }
        }
    }

    // Автопрокрутка, коли тягнеш рядок до краю списку
    LaunchedEffect(draggingId) {
        while (draggingId != null) {
            val info = listState.layoutInfo
            val cur = info.visibleItemsInfo.firstOrNull { it.key == draggingId }
            if (cur != null) {
                val top = cur.offset + dragOffset
                val bottom = top + cur.size
                val edge = 140f
                val delta = when {
                    top < info.viewportStartOffset + edge -> -((info.viewportStartOffset + edge - top) / 6f).coerceIn(2f, 40f)
                    bottom > info.viewportEndOffset - edge -> ((bottom - info.viewportEndOffset + edge) / 6f).coerceIn(2f, 40f)
                    else -> 0f
                }
                if (delta != 0f) {
                    val used = listState.scrollBy(delta)
                    dragOffset += used
                    checkSwap()
                }
            }
            delay(16)
        }
    }

    val analysis by remember { derivedStateOf { Tbl.analyze(vm.entries) } }
    val shown by remember {
        derivedStateOf {
            val q = query.trim()
            val a = analysis
            vm.entries.filter { e ->
                val passFilter = when (filter) {
                    Filter.ALL -> true
                    Filter.SERVICE -> e.kind == Kind.END || e.kind == Kind.NEWLINE
                    Filter.MULTI -> e.kind != Kind.RAW && e.hex.length > 2
                    Filter.ERRORS -> e.id in a.errors
                    Filter.RAW -> e.kind == Kind.RAW
                }
                passFilter && (q.isEmpty() || e.hex.contains(q, ignoreCase = true) || e.value.contains(q, ignoreCase = true))
            }
        }
    }
    val count = vm.entries.size - analysis.raw

    Column(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding().imePadding()) {
        // ---------- верхня панель ----------
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = C.Text) }
            Column(Modifier.weight(1f)) {
                Text(
                    vm.fileName, fontFamily = Mono, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vm.dirty) {
                        Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(C.Accent))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        records(count) + if (vm.dirty) " · не збережено" else " · ${vm.enc.title}" + if (vm.style == Style.KRUPTAR) " · Kruptar" else "",
                        fontSize = 12.sp, color = C.Muted
                    )
                }
            }
            IconButton(onClick = { vm.undo() }, enabled = vm.canUndo) {
                Icon(AppIcons.Undo, "Скасувати дію", tint = if (vm.canUndo) C.Text else C.Faint)
            }
            IconButton(onClick = { showSave = true }) { Icon(AppIcons.Save, "Зберегти", tint = C.Accent) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Ще", tint = C.Text) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = C.Surface2) {
                    DropdownMenuItem(text = { Text("Сортувати за кодом") }, onClick = { menu = false; vm.sortNow() })
                    DropdownMenuItem(text = { Text("Зберегти як…") }, onClick = { menu = false; showSave = true })
                    DropdownMenuItem(text = { Text("Закрити таблицю") }, onClick = { menu = false; onBack() })
                }
            }
        }

        // ---------- пошук ----------
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Пошук за кодом або символом", color = C.Muted) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = C.Muted) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Очистити", tint = C.Muted) }
            },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = C.Text, unfocusedTextColor = C.Text, cursorColor = C.Accent
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // ---------- фільтри ----------
        val chips = buildList {
            add(Triple(Filter.ALL, "Усі ${vm.entries.size}", false))
            add(Triple(Filter.SERVICE, "Службові ${analysis.service}", false))
            add(Triple(Filter.MULTI, "Кілька байтів ${analysis.multi}", false))
            if (analysis.errors.isNotEmpty()) add(Triple(Filter.ERRORS, "Помилки ${analysis.errors.size}", true))
            if (analysis.raw > 0) add(Triple(Filter.RAW, "Інші рядки ${analysis.raw}", false))
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chips, key = { it.first }) { (f, label, bad) ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(label, fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(18.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = if (bad) C.ErrBg else C.Surface,
                        labelColor = if (bad) C.Err else C.Text,
                        selectedContainerColor = if (bad) C.Err else C.Accent,
                        selectedLabelColor = C.OnAccent
                    )
                )
            }
        }

        Row(Modifier.padding(start = 24.dp, top = 10.dp, bottom = 8.dp)) {
            Text("КОД", Modifier.width(96.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.Muted, letterSpacing = 1.sp)
            Text("СИМВОЛ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.Muted, letterSpacing = 1.sp)
        }
        HorizontalDivider(color = C.Line)

        // ---------- список ----------
        Box(Modifier.weight(1f)) {
            if (shown.isEmpty()) {
                Text(
                    if (vm.entries.isEmpty()) "Таблиця порожня. Натисни «+», щоб додати запис, або «Автозаповнення», щоб додати цілий алфавіт."
                    else "Нічого не знайдено.",
                    fontSize = 14.sp, lineHeight = 20.sp, color = C.Muted,
                    modifier = Modifier.padding(24.dp)
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(shown, key = { it.id }) { e ->
                        val dragging = draggingId == e.id
                        val handle = if (!canReorder) null else Modifier.pointerInput(e.id) {
                            detectDragGestures(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.beginMove()
                                    dragOffset = 0f
                                    draggingId = e.id
                                },
                                onDragEnd = { draggingId = null; dragOffset = 0f; vm.endMove() },
                                onDragCancel = { draggingId = null; dragOffset = 0f; vm.endMove() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    checkSwap()
                                }
                            )
                        }
                        EntryRow(
                            e, analysis.errors[e.id], vm.style, dragging, handle,
                            modifier = if (dragging) {
                                Modifier.zIndex(1f).graphicsLayer { translationY = dragOffset }
                            } else {
                                Modifier.animateItem()
                            }
                        ) { editing = e }
                    }
                }
            }
        }

        // ---------- нижня панель ----------
        HorizontalDivider(color = C.Line)
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { vm.screen = Screen.FILL },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(26.dp)
            ) {
                Icon(AppIcons.Fill, null, tint = C.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Автозаповнення", color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = { creating = true },
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.Accent, contentColor = C.OnAccent)
            ) {
                Icon(Icons.Filled.Add, "Додати запис", modifier = Modifier.size(26.dp))
            }
        }
    }

    if (editing != null || creating) {
        EntrySheet(
            original = editing,
            entries = vm.entries,
            style = vm.style,
            onDismiss = { editing = null; creating = false },
            onSave = { hex, value, kind, removeIds ->
                vm.applyEdit(editing, hex, value, kind, removeIds)
                editing = null; creating = false
            },
            onDelete = {
                editing?.let { vm.delete(it) }
                editing = null; creating = false
            }
        )
    }

    if (showSave) {
        SaveSheet(
            vm = vm,
            onDismiss = { showSave = false },
            onSave = { asNew, name, sort ->
                showSave = false
                if (sort) vm.sortNow()
                val target = vm.fileUri
                if (asNew || target == null) {
                    onSaveAs(if (name.endsWith(".tbl", ignoreCase = true)) name else "$name.tbl")
                } else {
                    vm.saveTo(target)
                }
            }
        )
    }
}

fun shownHex(e: Entry, style: Style): String = when (e.kind) {
    Kind.END -> if (style == Style.KRUPTAR) e.hex else "/" + e.hex
    Kind.NEWLINE -> if (style == Style.KRUPTAR) e.hex else "*" + e.hex
    Kind.RAW -> "—"
    Kind.NORMAL -> e.hex
}

@Composable
private fun EntryRow(
    e: Entry,
    error: String?,
    style: Style,
    dragging: Boolean,
    handle: Modifier?,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val note = error ?: when {
        e.kind == Kind.END -> "службовий · кінець тексту"
        e.kind == Kind.NEWLINE -> "службовий · перенос рядка"
        e.kind == Kind.RAW && Tbl.isCpHeader(e.value) -> "кодування файлу для Kruptar"
        e.kind == Kind.RAW -> "інший рядок · збережеться як є"
        e.value == " " -> "пробіл"
        e.hex.length > 2 -> "${e.hex.length / 2} ${plural(e.hex.length / 2, "байт", "байти", "байтів")}"
        else -> null
    }
    val shownValue = when {
        e.value.isEmpty() && e.kind == Kind.END -> "<кінець>"
        e.value.isEmpty() && e.kind == Kind.NEWLINE -> "<перенос>"
        e.value.isEmpty() -> "(порожньо)"
        e.value == " " -> "␣"
        else -> e.value
    }
    Column(modifier.background(if (dragging) C.Surface2 else C.Bg)) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (error != null && !dragging) C.ErrBg else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(start = 24.dp, end = if (handle != null) 4.dp else 24.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            shownHex(e, style), Modifier.width(96.dp), fontFamily = Mono, fontSize = 15.sp,
            fontWeight = FontWeight.Medium, color = C.Accent, maxLines = 1
        )
        Column(Modifier.weight(1f)) {
            Text(
                shownValue, fontFamily = Mono, fontSize = if (e.kind == Kind.RAW) 14.sp else 17.sp,
                color = if (e.value.isEmpty() || e.kind == Kind.RAW) C.Muted else C.Text,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (note != null) Text(note, fontSize = 12.sp, color = if (error != null) C.Err else C.Muted)
        }
        if (error != null) Icon(Icons.Filled.Warning, "Помилка", tint = C.Err, modifier = Modifier.size(18.dp))
        if (handle != null) {
            Box(Modifier.size(44.dp).then(handle), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Drag, "Перетягнути", tint = if (dragging) C.Accent else C.Faint, modifier = Modifier.size(22.dp))
            }
        }
    }
    HorizontalDivider(color = C.Surface)
    }
}
