@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package ua.tbleditor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val presets = listOf(
    "Укр. великі" to "АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯ",
    "Укр. малі" to "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя",
    "Латиниця A–Z" to "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
    "Латиниця a–z" to "abcdefghijklmnopqrstuvwxyz",
    "Цифри 0–9" to "0123456789",
    "Знаки" to ".,!?:;-'\"()…"
)

@Composable
fun FillScreen(vm: Vm) {
    var start by rememberSaveable { mutableStateOf("80") }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var chars by rememberSaveable { mutableStateOf(presets[0].second) }
    var replace by rememberSaveable { mutableStateOf(false) }

    val plan = remember(start, step, chars) { Tbl.fillPlan(start, step, chars) }
    val existing = remember(vm.entries.size) { vm.entries.filter { it.kind != Kind.RAW }.map { it.hex }.toSet() }
    val conflicts = plan.items.filter { it.first in existing }.map { it.first }
    val willAdd = if (replace) plan.items.size else plan.items.size - conflicts.size

    Column(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.screen = Screen.EDITOR }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = C.Text)
            }
            Text("Автозаповнення", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.Text)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Введи перший код і рядок символів — програма сама присвоїть кожному символу наступний код. Пробіл теж рахується як символ.",
                fontSize = 14.sp, lineHeight = 20.sp, color = C.Muted
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    value = start,
                    onValueChange = { s -> start = s.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(8) },
                    label = { Text("Перший код") },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Mono, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.Accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                    colors = fieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Column(Modifier.weight(1f)) {
                    Text("Крок", fontSize = 12.sp, color = C.Muted, modifier = Modifier.padding(bottom = 4.dp))
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).border(BorderStroke(1.dp, C.Line2), RoundedCornerShape(14.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepButton("−", "Менше") { if (step > 1) step-- }
                        Text(
                            "$step", Modifier.weight(1f), textAlign = TextAlign.Center,
                            fontFamily = Mono, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Text
                        )
                        StepButton("+", "Більше") { if (step < 16) step++ }
                    }
                }
            }

            OutlinedTextField(
                value = chars,
                onValueChange = { chars = it },
                label = { Text("Символи по порядку") },
                minLines = 2,
                textStyle = TextStyle(fontFamily = Mono, fontSize = 17.sp, lineHeight = 26.sp, letterSpacing = 1.sp),
                colors = fieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                for ((title, text) in presets) {
                    FilterChip(
                        selected = chars == text,
                        onClick = { chars = text },
                        label = { Text(title, fontWeight = FontWeight.SemiBold) },
                        shape = RoundedCornerShape(18.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = C.Surface, labelColor = C.Text,
                            selectedContainerColor = C.Accent, selectedLabelColor = C.OnAccent
                        )
                    )
                }
            }

            plan.error?.let { Text(it, fontSize = 14.sp, color = C.Err) }

            if (plan.items.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Surface).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row {
                        Text("Попередній перегляд", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.Muted, modifier = Modifier.weight(1f))
                        Text("${plan.items.first().first} → ${plan.items.last().first}", fontFamily = Mono, fontSize = 13.sp, color = C.Muted)
                    }
                    Spacer(Modifier.height(2.dp))
                    for (row in plan.items.take(12).chunked(4)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for ((h, c) in row) {
                                val busy = h in existing
                                Text(
                                    "$h=$c",
                                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                        .background(if (busy) C.ErrBg else C.Surface2).padding(vertical = 6.dp),
                                    textAlign = TextAlign.Center, fontFamily = Mono, fontSize = 13.sp, maxLines = 1,
                                    color = if (busy) C.Err else C.Text,
                                    textDecoration = if (busy && !replace) TextDecoration.LineThrough else null
                                )
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (plan.items.size > 12) {
                        val rest = plan.items.size - 12
                        Text("…і ще ${records(rest)}", fontSize = 13.sp, color = C.Muted)
                    }
                }
            }

            if (conflicts.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.ErrBg)
                        .border(BorderStroke(1.dp, C.ErrLine), RoundedCornerShape(16.dp)).padding(14.dp)
                ) {
                    val list = conflicts.take(6).joinToString(", ") + if (conflicts.size > 6) "…" else ""
                    Text(
                        "${conflicts.size} ${plural(conflicts.size, "код уже зайнятий", "коди вже зайняті", "кодів уже зайнято")}: $list",
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.Err
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Choice("Пропустити", !replace) { replace = false }
                        Spacer(Modifier.width(16.dp))
                        Choice("Замінити", replace) { replace = true }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)) {
            Button(
                onClick = {
                    val n = vm.fill(plan.items, replace)
                    vm.screen = Screen.EDITOR
                    vm.toast("Додано ${records(n)}")
                },
                enabled = plan.error == null && willAdd > 0,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = C.Accent, contentColor = C.OnAccent,
                    disabledContainerColor = C.Surface2, disabledContentColor = C.Faint
                )
            ) {
                Text(
                    if (willAdd > 0) "Додати ${records(willAdd)}" else "Немає що додавати",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun StepButton(sign: String, desc: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Text(sign, fontSize = 22.sp, color = C.Text)
    }
}

@Composable
private fun Choice(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(
            selected = selected, onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = C.Accent, unselectedColor = C.Muted)
        )
        Text(title, fontSize = 14.sp, color = C.Text)
    }
}
