package ua.tbleditor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private val vm: Vm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (savedInstanceState == null) handleIntent(intent)
        setContent { AppTheme { App(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** «Відкрити за допомогою…» з файлового менеджера чи Telegram. */
    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) i.data?.let { vm.open(it) }
    }
}

@Composable
fun App(vm: Vm) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.open(uri)
    }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) vm.saveTo(uri)
    }

    var askLeave by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (vm.dirty) {
            askLeave = true
        } else {
            vm.close()
        }
    }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        when (vm.screen) {
            Screen.HOME -> HomeScreen(vm, onOpen = { openLauncher.launch(arrayOf("*/*")) })
            Screen.EDITOR -> EditorScreen(vm, onBack = leave, onSaveAs = { name -> createLauncher.launch(name) })
            Screen.FILL -> FillScreen(vm)
        }
        SnackbarHost(
            snack,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp)
        ) { data ->
            Snackbar(data, containerColor = C.Surface2, contentColor = C.Text)
        }
        if (vm.busy) CircularProgressIndicator(Modifier.align(Alignment.Center), color = C.Accent)
    }

    BackHandler(enabled = vm.screen != Screen.HOME) {
        if (vm.screen == Screen.FILL) vm.screen = Screen.EDITOR else leave()
    }

    if (askLeave) {
        AlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text("Закрити без збереження?") },
            text = { Text("У таблиці є незбережені зміни. Якщо закрити зараз, вони пропадуть.") },
            confirmButton = {
                TextButton(onClick = { askLeave = false; vm.close() }) { Text("Закрити", color = C.Err) }
            },
            dismissButton = {
                TextButton(onClick = { askLeave = false }) { Text("Скасувати") }
            },
            containerColor = C.Surface,
            titleContentColor = C.Text,
            textContentColor = C.Muted
        )
    }
}
