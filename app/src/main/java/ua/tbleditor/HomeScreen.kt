package ua.tbleditor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: Vm, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.Bg).systemBarsPadding().padding(horizontal = 20.dp)
    ) {
        Column(Modifier.padding(start = 4.dp, top = 24.dp, bottom = 20.dp)) {
            Text(
                buildAnnotatedString {
                    append("TBL ")
                    withStyle(SpanStyle(color = C.Accent)) { append("редактор") }
                },
                fontSize = 26.sp, fontWeight = FontWeight.Bold, color = C.Text
            )
            Text("Таблиці символів для ромхакінгу", fontSize = 14.sp, color = C.Muted)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(Modifier.weight(1f), Icons.Filled.Add, "Нова таблиця", "Почати з нуля", accent = true) {
                vm.newTable()
            }
            BigButton(Modifier.weight(1f), AppIcons.Folder, "Відкрити файл", ".tbl з телефону", accent = false, onClick = onOpen)
        }

        Text(
            "ОСТАННІ ФАЙЛИ", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.Muted,
            letterSpacing = 1.sp, modifier = Modifier.padding(start = 4.dp, top = 28.dp, bottom = 10.dp)
        )

        Box(Modifier.weight(1f)) {
            if (vm.recent.isEmpty()) {
                Text(
                    "Тут з'являться таблиці, які ти відкривав або зберігав.",
                    fontSize = 14.sp, color = C.Muted, modifier = Modifier.padding(start = 4.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(vm.recent, key = { it.uri }) { r ->
                        RecentRow(r, onClick = { vm.openRecent(r) }, onRemove = { vm.removeRecent(r) })
                    }
                }
            }
        }

        Row(Modifier.padding(start = 4.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.Info, null, tint = C.Muted, modifier = Modifier.size(18.dp).padding(top = 1.dp))
            Spacer(Modifier.size(10.dp))
            Text(
                "Файл зберігається туди ж, звідки ти його відкрив. Можна відкривати .tbl із Завантажень, Google Диска чи Telegram.",
                fontSize = 13.sp, lineHeight = 19.sp, color = C.Muted
            )
        }
    }
}

@Composable
private fun BigButton(
    modifier: Modifier, icon: ImageVector, title: String, sub: String, accent: Boolean, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (accent) C.Accent else C.Surface)
            .then(if (accent) Modifier else Modifier.border(BorderStroke(1.dp, C.Line), shape))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Icon(icon, null, tint = if (accent) C.OnAccent else C.Accent, modifier = Modifier.size(28.dp))
        Column {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (accent) C.OnAccent else C.Text)
            Text(sub, fontSize = 13.sp, color = if (accent) C.OnAccent.copy(alpha = 0.8f) else C.Muted)
        }
    }
}

private val dateFmt = SimpleDateFormat("d MMM, HH:mm", Locale("uk"))

@Composable
private fun RecentRow(r: Recent, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(C.Surface)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface2),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (r.enc == Enc.SJIS.title) "JP" else "TBL",
                fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Accent
            )
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.name, fontFamily = Mono, fontSize = 15.sp, color = C.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(
                "${records(r.count)} · ${r.enc} · ${dateFmt.format(Date(r.time))}",
                fontSize = 13.sp, color = C.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (r.errors > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                    Icon(Icons.Filled.Warning, null, tint = C.Err, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(errorsText(r.errors), fontSize = 12.sp, color = C.Err)
                }
            }
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Close, "Прибрати зі списку", tint = C.Faint, modifier = Modifier.size(18.dp))
        }
    }
}
