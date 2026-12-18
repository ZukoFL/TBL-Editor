@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ua.tbleditor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun fieldColors(error: Boolean = false) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = if (error) C.Err else C.Accent,
    unfocusedBorderColor = if (error) C.Err else C.Line2,
    focusedContainerColor = C.Bg,
    unfocusedContainerColor = C.Bg,
    focusedTextColor = C.Text,
    unfocusedTextColor = C.Text,
    cursorColor = C.Accent,
    focusedLabelColor = C.Muted,
    unfocusedLabelColor = C.Muted,
    focusedPrefixColor = C.Accent,
    unfocusedPrefixColor = C.Accent
)

@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = C.Surface,
        contentColor = C.Text,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) { content() }
    }
}

@Composable
private fun Label(text: String) = Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.Muted)

// =====================================================================
// Редагування одного запису
// =====================================================================

@Composable
fun EntrySheet(
    original: Entry?,
    entries: List<Entry>,
    style: Style,
    onDismiss: () -> Unit,
    onSave: (hex: String, value: String, kind: Kind, removeIds: Set<Long>) -> Unit,
    onDelete: () -> Unit
) {
    val isRaw = original?.kind == Kind.RAW
    var hex by remember { mutableStateOf(original?.hex ?: "") }
    var value by remember { mutableStateOf(original?.value ?: "") }
    var kind by remember { mutableStateOf(original?.kind ?: Kind.NORMAL) }

    val dups = entries.filter { it.kind != Kind.RAW && it.hex == hex && it.id != original?.id }
    val error: String? = when {
        isRaw -> null
        hex.isEmpty() -> "Введи код, наприклад 80"
        hex.length % 2 != 0 -> "Потрібна парна кількість цифр: 1 байт = 2 цифри (8 → 08)"
        kind == Kind.NORMAL && value.isEmpty() -> "Введи символ або текст"
        else -> null
    }
    val dupText = if (dups.isNotEmpty() && error == null)
        "Код $hex уже є в таблиці — там «${dups.first().value}». Зміни код або заміни старий запис."
    else null

    Sheet(onDismiss) {
        Text(
            when {
                original == null -> "Новий запис"
                isRaw -> "Інший рядок"
                else -> "Редагувати запис"
            },
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )

        if (isRaw) {
            Text(
                "Цей рядок не схожий на звичайний запис (можливо, це коментар або назва таблиці). Програма збереже його як є.",
                fontSize = 14.sp, lineHeight = 20.sp, color = C.Muted
            )
            OutlinedTextField(
                value = value, onValueChange = { value = it },
                label = { Text("Текст рядка") },
                textStyle = TextStyle(fontFamily = Mono, fontSize = 16.sp),
                colors = fieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = hex,
                    onValueChange = { s -> hex = s.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(16) },
                    label = { Text("Hex-код") },
                    prefix = {
                        if (style == Style.STANDARD && kind == Kind.END) Text("/")
                        if (style == Style.STANDARD && kind == Kind.NEWLINE) Text("*")
                    },
                    singleLine = true,
                    isError = error != null && hex.isNotEmpty() || dupText != null,
                    textStyle = TextStyle(fontFamily = Mono, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii
                    ),
                    colors = fieldColors(error = (error != null && hex.isNotEmpty()) || dupText != null),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                if (kind == Kind.NORMAL || style == Style.STANDARD) OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(if (kind == Kind.NORMAL) "Символ" else "Позначка") },
                    placeholder = { if (kind != Kind.NORMAL) Text(if (kind == Kind.END) "<end>" else "<br>", color = C.Faint) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Mono, fontSize = 22.sp),
                    colors = fieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            val msg = dupText ?: error.takeIf { hex.isNotEmpty() }
            if (msg != null) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Warning, null, tint = C.Err, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(msg, fontSize = 13.sp, lineHeight = 18.sp, color = C.Err)
                }
            }

            Label("Тип запису")
            val kinds = listOf(Kind.NORMAL to "Звичайний", Kind.END to "Кінець", Kind.NEWLINE to "Перенос")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { i, (k, title) ->
                    SegmentedButton(
                        selected = kind == k,
                        onClick = { kind = k },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = kinds.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = C.Accent,
                            activeContentColor = C.OnAccent,
                            inactiveContainerColor = C.Surface,
                            inactiveContentColor = C.Text,
                            activeBorderColor = C.Line2,
                            inactiveBorderColor = C.Line2
                        ),
                        icon = {}
                    ) { Text(title, fontWeight = FontWeight.SemiBold) }
                }
            }
            Text(
                when (kind) {
                    Kind.END -> "Кінець тексту: тут гра закінчує рядок діалогу."
                    Kind.NEWLINE -> "Перенос: гра переходить на новий рядок у віконці."
                    else -> "Звичайна буква, знак або кілька букв разом."
                },
                fontSize = 13.sp, color = C.Muted
            )

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Bg).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Рядок у файлі", fontSize = 13.sp, color = C.Muted, modifier = Modifier.weight(1f))
                Text(
                    Tbl.lineOf(Entry(0, hex.ifEmpty { "??" }, value, kind), style),
                    fontFamily = Mono, fontSize = 16.sp, color = C.Text
                )
            }
        }

        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (original != null) {
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, C.ErrLine)
                ) {
                    Icon(Icons.Filled.Delete, null, tint = C.Err, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Видалити", color = C.Err, fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = { onSave(hex, if (kind != Kind.NORMAL && style == Style.KRUPTAR) "" else value, kind, dups.map { it.id }.toSet()) },
                enabled = error == null,
                modifier = Modifier.weight(1.4f).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = C.Accent, contentColor = C.OnAccent,
                    disabledContainerColor = C.Surface2, disabledContentColor = C.Faint
                )
            ) {
                Text(if (dupText != null) "Замінити старий" else "Зберегти", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

// =====================================================================
// Збереження файлу
// =====================================================================

@Composable
fun SaveSheet(vm: Vm, onDismiss: () -> Unit, onSave: (asNew: Boolean, name: String, sort: Boolean) -> Unit) {
    var name by remember { mutableStateOf(vm.fileName) }
    var sort by remember { mutableStateOf(false) }
    val bad = remember(vm.enc) { Tbl.unencodable(vm.entries, vm.enc) }
    val errors = remember { Tbl.analyze(vm.entries).errors.size }

    Sheet(onDismiss) {
        Text("Зберегти таблицю", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = name, onValueChange = { name = it.replace("/", "") },
            label = { Text("Назва файлу") },
            singleLine = true,
            textStyle = TextStyle(fontFamily = Mono, fontSize = 16.sp),
            colors = fieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (vm.fileUri != null) {
            Text(
                "Назва використовується для «Зберегти як…». Звичайне збереження перезапише відкритий файл.",
                fontSize = 12.sp, color = C.Muted, modifier = Modifier.padding(top = 0.dp)
            )
        }

        Label("Формат таблиці")
        Column {
            for (st in Style.entries) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { vm.style = st },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = vm.style == st, onClick = { vm.style = st },
                        colors = RadioButtonDefaults.colors(selectedColor = C.Accent, unselectedColor = C.Muted)
                    )
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(st.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(st.hint, fontSize = 12.sp, color = C.Muted)
                    }
                }
            }
        }

        Label("Кодування")
        Column {
            for (e in Enc.entries) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { vm.enc = e },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = vm.enc == e, onClick = { vm.enc = e },
                        colors = RadioButtonDefaults.colors(selectedColor = C.Accent, unselectedColor = C.Muted)
                    )
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(e.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(e.hint, fontSize = 12.sp, color = C.Muted)
                    }
                }
            }
        }
        if (bad.isNotEmpty()) {
            Text(
                "Ці символи не можна записати в ${vm.enc.title}, вони стануть «?»: $bad",
                fontSize = 13.sp, lineHeight = 18.sp, color = C.Err
            )
        }

        Label("Кінці рядків")
        val nls = listOf(true to "Windows (CRLF)", false to "Unix (LF)")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            nls.forEachIndexed { i, (v, title) ->
                SegmentedButton(
                    selected = vm.crlf == v,
                    onClick = { vm.crlf = v },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = nls.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = C.Accent,
                        activeContentColor = C.OnAccent,
                        inactiveContainerColor = C.Surface,
                        inactiveContentColor = C.Text,
                        activeBorderColor = C.Line2,
                        inactiveBorderColor = C.Line2
                    ),
                    icon = {}
                ) { Text(title, fontWeight = FontWeight.SemiBold) }
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { sort = !sort },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Сортувати за кодом", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("00, 01, 02… перед збереженням", fontSize = 12.sp, color = C.Muted)
            }
            Checkbox(
                checked = sort, onCheckedChange = { sort = it },
                colors = CheckboxDefaults.colors(checkedColor = C.Accent, checkmarkColor = C.OnAccent, uncheckedColor = C.Muted)
            )
        }

        if (errors > 0) {
            Text(
                "У таблиці ${errorsText(errors)} (дублікати кодів). Зберегти можна, але гра може показувати не ті букви.",
                fontSize = 13.sp, lineHeight = 18.sp, color = C.Err
            )
        }

        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.fileUri != null) {
                OutlinedButton(
                    onClick = { onSave(true, name.trim().ifEmpty { "table.tbl" }, sort) },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(26.dp)
                ) { Text("Зберегти як…", color = C.Text, fontWeight = FontWeight.SemiBold) }
            }
            Button(
                onClick = { onSave(false, name.trim().ifEmpty { "table.tbl" }, sort) },
                modifier = Modifier.weight(1.2f).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.Accent, contentColor = C.OnAccent)
            ) {
                Text(if (vm.fileUri == null) "Вибрати місце…" else "Зберегти", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}
