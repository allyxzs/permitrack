package com.permitrack.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.permitrack.app.data.PermissionRepository
import com.permitrack.app.data.PermissionRiskClassifier
import com.permitrack.app.data.ReportBuilder
import com.permitrack.app.data.TextSearch
import com.permitrack.app.model.AppRecord
import com.permitrack.app.model.PermissionChange
import com.permitrack.app.model.PermissionRecord
import com.permitrack.app.model.RiskLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val createReport =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
            if (uri != null) {
                val repository = (application as PermiTrackApplication).repository
                lifecycleScope.launch { repository.exportReport(uri) }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as PermiTrackApplication).repository
        setContent {
            PermiTrackUi(repository) { createReport.launch("permitrack-relatorio.md") }
        }
    }
}

class MainVm(private val repo: PermissionRepository) : ViewModel() {
    val apps: StateFlow<List<AppRecord>> = repo.apps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val stats: StateFlow<PermissionRepository.Stats> = repo.stats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PermissionRepository.Stats(0, 0, 0))
    val changes: StateFlow<List<PermissionChange>> = repo.recentChanges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var query by mutableStateOf("")
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun onQueryChange(value: String) {
        query = value
    }

    fun refresh() {
        if (refreshing) return
        viewModelScope.launch {
            refreshing = true
            error = null
            runCatching { repo.refreshInventory() }
                .onFailure { error = it.message ?: "Não foi possível atualizar o inventário." }
            refreshing = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermiTrackUi(repo: PermissionRepository, onExport: () -> Unit) {
    val vm: MainVm = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainVm(repo) as T
    })
    val apps by vm.apps.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val changes by vm.changes.collectAsStateWithLifecycle()
    val filtered = apps.filter { TextSearch.matches(vm.query, it.label, it.packageName) }
    val lastScan = apps.maxOfOrNull { it.lastScanned }

    // Inventário fresco ao abrir: sem isso a primeira tela era uma lista
    // vazia esperando um toque no ícone de atualizar.
    LaunchedEffect(Unit) { vm.refresh() }

    val colorScheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF9DB8D2))
    } else {
        lightColorScheme(primary = Color(0xFF365A7A))
    }
    MaterialTheme(colorScheme = colorScheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("PermiTrack ${BuildConfig.VERSION_NAME}") },
                    actions = {
                        IconButton(onClick = { vm.refresh() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Atualizar inventário")
                        }
                        IconButton(onClick = onExport) {
                            Icon(Icons.Filled.FileDownload, contentDescription = "Exportar relatório")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .padding(horizontal = 16.dp)
                    .fillMaxSize()
            ) {
                OutlinedTextField(
                    value = vm.query,
                    onValueChange = vm::onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Pesquisar aplicativos") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "${stats.apps} apps · ${stats.granted} permissões concedidas · " +
                        "${stats.highRisk} de alto risco",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (lastScan != null) {
                    Text(
                        "Última varredura: ${formatDate(lastScan)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (vm.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                vm.error?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                when {
                    apps.isEmpty() && !vm.refreshing -> Text(
                        "Nenhum aplicativo inventariado ainda. Toque em atualizar para varrer o aparelho.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    filtered.isEmpty() && apps.isNotEmpty() -> Text(
                        "Nenhum aplicativo encontrado para \"${vm.query}\".",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        AppCard(app, repo)
                    }
                    if (changes.isNotEmpty()) {
                        item(key = "historico-titulo") {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Mudanças recentes",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        items(changes.take(20), key = { "mudanca-${it.id}" }) { change ->
                            ChangeRow(change)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCard(app: AppRecord, repo: PermissionRepository) {
    var expanded by rememberSaveable(app.packageName) { mutableStateOf(false) }
    val permissions by repo.permissions(app.packageName)
        .collectAsStateWithLifecycle(emptyList())
    val grantedCount = permissions.count { it.granted }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${app.packageName} · v${app.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("$grantedCount/${permissions.size} concedidas")
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Ocultar permissões" else "Ver permissões")
            }
            if (expanded) {
                if (permissions.isEmpty()) {
                    Text(
                        "Nenhuma permissão declarada.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                permissions.forEach { permission -> PermissionRow(permission) }
            }
        }
    }
}

@Composable
private fun PermissionRow(permission: PermissionRecord) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(
            "${permission.risk} · ${PermissionRiskClassifier.shortName(permission.permissionName)} · " +
                (if (permission.granted) "concedida" else "negada") +
                (if (permission.granted && permission.potentiallyExcessive) {
                    " · potencialmente excessiva"
                } else {
                    ""
                }),
            style = MaterialTheme.typography.bodySmall,
            color = riskColor(permission.risk)
        )
        Text(
            PermissionRiskClassifier.explanation(permission.permissionName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChangeRow(change: PermissionChange) {
    val permission = if (change.permissionName.isEmpty()) {
        ""
    } else {
        " · ${PermissionRiskClassifier.shortName(change.permissionName)}"
    }
    Text(
        "${formatDate(change.detectedAt)} — ${change.packageName}$permission: " +
            ReportBuilder.changeLabel(change.changeType),
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun riskColor(risk: RiskLevel): Color = when (risk) {
    RiskLevel.CRITICAL -> MaterialTheme.colorScheme.error
    RiskLevel.HIGH -> Color(0xFFB26A00)
    RiskLevel.MEDIUM -> MaterialTheme.colorScheme.onSurface
    RiskLevel.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun formatDate(epochMillis: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date(epochMillis))
