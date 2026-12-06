package app.cobre.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AccountCard = Color(0xFF191816)
private val AccountText = Color(0xFFECE6DF)
private val AccountMuted = Color(0xFF9B938B)
private val AccountGood = Color(0xFF7EB783)
private val AccountError = Color(0xFFE58B78)

@Composable
fun AccountPage(
    repository: CobreIdRepository,
    state: AccountUi,
    desktopOrigin: String,
    desktopStatus: String,
    desktopTrackCount: Int,
    onState: (AccountUi) -> Unit,
    onDesktopGrantChanged: () -> Unit = {},
    onAccountDeleted: () -> Unit = {},
    onScanDesktop: () -> Unit = {},
    onDiscoveredDesktop: (DiscoveredDesktop) -> Unit = {},
    onConnectRemoteDesktop: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val desktopDiscovery = remember(context) { DesktopDiscovery(context) }
    var serverUrl by remember { mutableStateOf(repository.serverUrl) }
    var showServerEditor by remember { mutableStateOf(repository.serverUrl.isBlank()) }
    var tvCode by remember { mutableStateOf("") }
    var showDevices by remember { mutableStateOf(false) }
    var showConnect by remember { mutableStateOf(false) }
    val jam = remember { MobileJamState() }
    var showJam by remember { mutableStateOf(false) }
    if (showJam) MobileJamDialog(jam, repository.serverUrl, onDismiss = { showJam = false })
    var showTv by remember { mutableStateOf(false) }
    var desktopNowPlaying by remember(desktopOrigin) { mutableStateOf("") }
    var desktopVolume by remember(desktopOrigin) { mutableFloatStateOf(50f) }
    var desktopPlaying by remember(desktopOrigin) { mutableStateOf(false) }
    var email by remember { mutableStateOf(state.email.ifBlank { repository.savedEmail }) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberPassword by remember { mutableStateOf(false) }
    var savedLoginEmail by remember { mutableStateOf<String?>(null) }
    var filledFromSaved by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }

    fun clearFilledPassword() {
        if (filledFromSaved) {
            password = ""
            filledFromSaved = false
            rememberPassword = false
        }
        passwordVisible = false
    }

    LaunchedEffect(serverUrl, state.signedIn) {
        savedLoginEmail = if (state.signedIn) null else repository.savedLoginEmail(serverUrl)
        if (email.isBlank()) email = savedLoginEmail.orEmpty()
    }
    var showDesktopDiscovery by remember { mutableStateOf(false) }
    var discoveredDesktops by remember { mutableStateOf(emptyList<DiscoveredDesktop>()) }
    var discoveryMessage by remember { mutableStateOf("Buscando Cobre Desktop nesta rede…") }
    var showDeleteAccount by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var useAnotherAccount by remember { mutableStateOf(false) }
    var showTailnetDialog by remember { mutableStateOf(false) }
    var selectedTailnetHost by remember { mutableStateOf("") }
    var tailnetAddress by remember(desktopOrigin) { mutableStateOf(desktopOrigin.takeIf(DesktopEndpoint::isTailscaleOrigin).orEmpty()) }
    var tailnetServerAddress by remember(serverUrl) { mutableStateOf(serverUrl.takeIf(DesktopEndpoint::isTailscaleOrigin).orEmpty()) }

    DisposableEffect(showDesktopDiscovery) {
        if (showDesktopDiscovery) {
            discoveredDesktops = emptyList()
            discoveryMessage = "Buscando Cobre Desktop nesta rede…"
            desktopDiscovery.start(
                onChanged = { discoveredDesktops = it },
                onError = { discoveryMessage = it },
            )
        } else desktopDiscovery.stop()
        onDispose { desktopDiscovery.stop() }
    }

    LaunchedEffect(repository.desktopGrantId(), desktopOrigin) {
        if (repository.desktopGrantId() != null && desktopOrigin.isNotBlank()) {
            runCatching { repository.readDesktopNowPlaying(desktopOrigin) }.onSuccess {
                desktopNowPlaying = listOf(it.optString("title"), it.optString("artist"))
                    .filter(String::isNotBlank).joinToString(" · ").ifBlank { "Nenhuma faixa informada" }
                desktopVolume = it.optDouble("volume", 50.0).toFloat()
                desktopPlaying = it.optBoolean("playing")
            }
        }
    }

    val wide = LocalWideMobileLayout.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
        (if (wide) Modifier.widthIn(max = 730.dp) else Modifier).fillMaxSize()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = if (wide) 4.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 14.dp),
    ) {
        if (wide) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Conta Cobre ID", color = AccountMuted, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1)
                OutlinedButton(onClick = { showJam = true }) { Text("Cobre Jam") }
            }
        } else {
            Text("Conexões", color = AccountText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Uma conta Cobre ID para conectar este celular ao computador.", color = AccountMuted)
            OutlinedButton(onClick = { showJam = true }) { Text("Cobre Jam") }
        }

        if (state.signedIn) ShareLibraryCard(repository)

        if (state.message.isNotBlank()) {
            Surface(
                color = (if (state.error) AccountError else AccountGood).copy(alpha = .12f),
                shape = RoundedCornerShape(13.dp),
            ) {
                Text(
                    state.message,
                    color = if (state.error) AccountError else AccountGood,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(13.dp),
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = AccountCard), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (state.signedIn && !state.error) Icons.Default.CheckCircle else Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = if (state.signedIn && !state.error) AccountGood else AccountMuted,
                    )
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(if (state.signedIn) "Conta conectada" else if (state.sessionSaved) "Conta salva" else "Entrar no Cobre ID", color = AccountText, fontWeight = FontWeight.SemiBold)
                        Text(if (state.signedIn || state.sessionSaved) state.email else "Entre uma vez para vincular seus aparelhos.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!state.signedIn && state.sessionSaved && !useAnotherAccount) {
                    Text("Sua sessão do Cobre ID pode ser retomada neste aparelho.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    if (showServerEditor) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { clearFilledPassword(); serverUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Endereço do Cobre Server") },
                            placeholder = { Text("http://192.168.1.20:8080") },
                            singleLine = true,
                            colors = accountFieldColors(),
                        )
                    } else {
                        TextButton(onClick = { showServerEditor = true }, contentPadding = PaddingValues(0.dp)) {
                            Text("Alterar Cobre Server", color = AccountMuted)
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                onState(state.copy(busy = true, message = "Reconectando à conta salva…", error = false))
                                runCatching {
                                    repository.saveServerUrl(serverUrl)
                                    repository.restoreSession()
                                    repository.sendPresence()
                                    repository.loadDevices()
                                }.onSuccess { devices ->
                                    showServerEditor = false
                                    onState(AccountUi(true, repository.savedEmail, devices, message = "Conta reconectada.", sessionSaved = true))
                                }.onFailure { error ->
                                    onState(state.copy(busy = false, message = error.message ?: "Não foi possível reconectar.", error = true, sessionSaved = repository.hasSavedSession))
                                }
                            }
                        },
                        enabled = !state.busy && serverUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Reconectar")
                    }
                    TextButton(onClick = { useAnotherAccount = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Entrar com outra conta", color = MaterialTheme.colorScheme.primary)
                    }
                } else if (!state.signedIn) {
                    if (showServerEditor) {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { clearFilledPassword(); serverUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Endereço do Cobre Server") },
                            placeholder = { Text("http://192.168.1.20:8080") },
                            singleLine = true,
                            colors = accountFieldColors(),
                        )
                        Text("Em casa, use o endereço local. Fora de casa, instale Tailscale no celular e no PC e use http://IP-TAILSCALE-DO-PC:8080. O túnel VPN protege a conexão; não abra portas no roteador.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        TextButton(onClick = { showServerEditor = true }, contentPadding = PaddingValues(0.dp)) {
                            Text("Alterar Cobre Server", color = AccountMuted)
                        }
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { clearFilledPassword(); email = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("E-mail") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = accountFieldColors(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Senha") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordVisible) "Ocultar senha" else "Mostrar senha")
                            }
                        },
                        colors = accountFieldColors(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = rememberPassword, onCheckedChange = { rememberPassword = it }, enabled = !state.busy)
                        Text("Lembrar senha neste celular", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    val savedForThisEmail = !create && savedLoginEmail == email.trim().lowercase()
                    if (savedForThisEmail) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(enabled = !state.busy, onClick = {
                                val origin = serverUrl
                                val account = email
                                scope.launch {
                                    val saved = repository.savedLoginPassword(origin, account)
                                    if (serverUrl == origin && email == account && saved != null) {
                                        password = saved
                                        rememberPassword = true
                                        passwordVisible = false
                                        filledFromSaved = true
                                    }
                                }
                            }) { Text("Usar senha salva") }
                            TextButton(enabled = !state.busy, onClick = {
                                scope.launch {
                                    runCatching { repository.forgetSavedLogin() }.onSuccess {
                                        savedLoginEmail = null
                                        clearFilledPassword()
                                        rememberPassword = false
                                    }.onFailure { onState(state.copy(error = true, message = it.message.orEmpty())) }
                                }
                            }) { Text("Esquecer senha", color = AccountMuted) }
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                onState(state.copy(busy = true, message = "Conectando…", error = false))
                                runCatching {
                                    val preferenceSaved = repository.login(serverUrl, email, password, create, rememberPassword)
                                    repository.sendPresence()
                                    repository.loadDevices() to preferenceSaved
                                }.onSuccess { (devices, preferenceSaved) ->
                                    password = ""
                                    clearFilledPassword()
                                    showServerEditor = false
                                    useAnotherAccount = false
                                    val message = if (preferenceSaved) "Conta conectada."
                                        else "Conta conectada. Não consegui alterar a senha lembrada."
                                    onState(AccountUi(true, email.trim(), devices, message = message, sessionSaved = true))
                                }.onFailure { error ->
                                    onState(state.copy(busy = false, message = error.message ?: "Não foi possível entrar.", error = true))
                                }
                            }
                        },
                        enabled = !state.busy && email.isNotBlank() && password.length >= 8 && serverUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text(if (create) "Criar conta e continuar" else "Entrar e continuar")
                    }
                    TextButton(onClick = { clearFilledPassword(); create = !create }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (create) "Já tenho uma conta" else "Criar uma conta Cobre ID", color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    TextButton(onClick = { showServerEditor = !showServerEditor }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (showServerEditor) "Ocultar endereço do Server" else "Alterar Cobre Server", color = AccountMuted)
                    }
                    if (showServerEditor) {
                        OutlinedTextField(serverUrl, { serverUrl = it }, Modifier.fillMaxWidth(), label = { Text("Endereço do Cobre Server") }, singleLine = true, colors = accountFieldColors())
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { repository.saveServerUrl(serverUrl); repository.restoreSession(); repository.loadDevices() }
                                    .onSuccess { onState(state.copy(devices = it, message = "Cobre Server atualizado.", error = false)); showServerEditor = false }
                                    .onFailure { onState(state.copy(message = it.message ?: "Não foi possível validar o Server.", error = true)) }
                            }
                        }) { Text("Salvar endereço", color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }

        if (state.signedIn) {
            Card(colors = CardDefaults.cardColors(containerColor = AccountCard), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Devices, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text("Biblioteca do computador", color = AccountText, fontWeight = FontWeight.SemiBold)
                            Text(
                                when {
                                    desktopStatus.startsWith("Computador conectado") -> "$desktopTrackCount faixas disponíveis · ${if (DesktopEndpoint.isTailscaleOrigin(desktopOrigin)) "VPN" else "rede local"}"
                                    desktopStatus.startsWith("Conectando") -> if (DesktopEndpoint.isTailscaleOrigin(desktopOrigin))
                                        "Verificando a biblioteca pela VPN…" else "Verificando a biblioteca na rede local…"
                                    desktopStatus.isNotBlank() -> desktopStatus
                                    repository.desktopGrantId() != null -> "Autorização salva · aguardando conexão local"
                                    else -> "Conecte o Desktop ou a TV pelo QR"
                                },
                                color = if (desktopStatus.startsWith("Computador conectado")) AccountGood else AccountMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Text("Leia o QR da tela Conexões do Desktop ou do Cobre TV. Aprove no Desktop quando aparecer um pedido de acesso à biblioteca.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = onScanDesktop,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(Icons.Default.QrCodeScanner, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Ler QR de conexão")
                    }
                    OutlinedButton(
                        onClick = { showDesktopDiscovery = true },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Icon(Icons.Default.Search, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Encontrar na rede local")
                    }
                    OutlinedButton(
                        onClick = {
                            selectedTailnetHost = state.devices.firstOrNull { it.type.equals("desktop", true) }?.id.orEmpty()
                            showTailnetDialog = true
                        },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Icon(Icons.Default.Cloud, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Conectar fora de casa pela VPN")
                    }

                    if (repository.desktopGrantId() != null) {
                        HorizontalDivider(color = Color(0xFF302C28))
                        Text("CONTROLES DO DESKTOP", color = AccountMuted, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
                        val canControl = desktopOrigin.isNotBlank()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(enabled = canControl, onClick = { scope.launch { runCatching { repository.sendDesktopCommand(desktopOrigin, "previous") }.onFailure { onState(state.copy(message = it.message ?: "Falha no controle remoto.", error = true)) } } }) {
                                Icon(Icons.Default.SkipPrevious, "Faixa anterior", tint = if (canControl) AccountText else AccountMuted)
                            }
                            IconButton(enabled = canControl, onClick = { scope.launch { runCatching { repository.sendDesktopCommand(desktopOrigin, "toggle") }.onSuccess { desktopPlaying = !desktopPlaying }.onFailure { onState(state.copy(message = it.message ?: "Falha no controle remoto.", error = true)) } } }) {
                                Icon(if (desktopPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Reproduzir ou pausar no Desktop", tint = if (canControl) MaterialTheme.colorScheme.primary else AccountMuted)
                            }
                            IconButton(enabled = canControl, onClick = { scope.launch { runCatching { repository.sendDesktopCommand(desktopOrigin, "next") }.onFailure { onState(state.copy(message = it.message ?: "Falha no controle remoto.", error = true)) } } }) {
                                Icon(Icons.Default.SkipNext, "Próxima faixa", tint = if (canControl) AccountText else AccountMuted)
                            }
                            IconButton(enabled = canControl, onClick = { scope.launch { runCatching { repository.readDesktopNowPlaying(desktopOrigin) }.onSuccess { desktopNowPlaying = listOf(it.optString("title"), it.optString("artist")).filter(String::isNotBlank).joinToString(" · ").ifBlank { "Nenhuma faixa informada" }; desktopVolume = it.optDouble("volume", 50.0).toFloat(); desktopPlaying = it.optBoolean("playing") }.onFailure { onState(state.copy(message = it.message ?: "Não foi possível consultar o Desktop.", error = true)) } } }) {
                                Icon(Icons.Default.Refresh, "Atualizar estado", tint = if (canControl) AccountMuted else AccountMuted)
                            }
                        }
                        if (desktopNowPlaying.isNotBlank()) Text("No computador: $desktopNowPlaying", color = AccountMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VolumeUp, null, tint = AccountMuted)
                            Slider(
                                enabled = canControl,
                                value = desktopVolume,
                                onValueChange = { desktopVolume = it },
                                onValueChangeFinished = { scope.launch { runCatching { repository.sendDesktopCommand(desktopOrigin, "volume", desktopVolume.toDouble()) }.onFailure { onState(state.copy(message = it.message ?: "Falha ao ajustar o volume.", error = true)) } } },
                                valueRange = 0f..100f,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${desktopVolume.toInt()}%", color = AccountMuted, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    onState(state.copy(busy = true, message = "Removendo autorização…", error = false))
                                    runCatching { repository.revokeDesktopGrant() }
                                        .onSuccess { onDesktopGrantChanged(); onState(state.copy(busy = false, message = "Acesso do celular revogado.", error = false)) }
                                        .onFailure { onState(state.copy(busy = false, message = it.message ?: "Não foi possível revogar.", error = true)) }
                                }
                            },
                            enabled = !state.busy,
                            modifier = Modifier.align(Alignment.End),
                        ) { Text("Remover este computador", color = AccountError) }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = AccountCard), shape = RoundedCornerShape(18.dp)) {
                Column {
                    TextButton(onClick = { showConnect = !showConnect }, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Icon(Icons.Default.Devices, contentDescription = null)
                        Text("  Cobre Connect", modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ExpandMore, contentDescription = null)
                    }
                    if (showConnect) Column(Modifier.padding(horizontal = 17.dp)) {
                        ConnectHandoffPanel(repository::connectDevices, repository::sendHandoff, repository::controlTv) { label, enabled, action ->
                            TextButton(enabled = enabled, onClick = action) { Text(label) }
                        }
                    }
                    TextButton(onClick = { showDevices = !showDevices }, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Icon(Icons.Default.Devices, null, tint = MaterialTheme.colorScheme.primary)
                        Text("  Aparelhos da conta (${state.devices.size})", color = AccountText, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ExpandMore, null, tint = AccountMuted)
                    }
                    if (showDevices) Column(Modifier.padding(start = 17.dp, end = 17.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.devices.forEach { device ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(if (device.online) AccountGood else AccountMuted, CircleShape))
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(device.name + if (device.current) " · Este celular" else "", color = AccountText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(device.nowPlaying ?: if (device.online) "Online" else "Offline", color = if (device.nowPlaying != null) MaterialTheme.colorScheme.primary else AccountMuted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = AccountCard), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 4.dp)) {
                    TextButton(onClick = { showTv = !showTv }, modifier = Modifier.fillMaxWidth()) {
                        Text("Vincular Cobre TV", color = AccountText, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ExpandMore, null, tint = AccountMuted)
                    }
                    if (showTv) {
                        Text("Digite o código exibido na TV. Ele expira em poucos minutos.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = tvCode,
                            onValueChange = { value -> tvCode = value.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(9) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            label = { Text("Código da TV") },
                            placeholder = { Text("ABCD-EFGH") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            colors = accountFieldColors(),
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    onState(state.copy(busy = true, message = "Autorizando TV…", error = false))
                                    runCatching { val device = repository.authorizeTv(tvCode); val devices = repository.loadDevices(); device to devices }
                                        .onSuccess { (device, devices) -> tvCode = ""; onState(state.copy(busy = false, devices = devices, message = "${device.name} autorizada na sua conta.", error = false)) }
                                        .onFailure { onState(state.copy(busy = false, message = it.message ?: "Não foi possível autorizar a TV.", error = true)) }
                                }
                            },
                            enabled = !state.busy && tvCode.matches(Regex("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}")),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White),
                            shape = RoundedCornerShape(24.dp),
                        ) { Text("Autorizar TV") }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showDeleteAccount = true }, enabled = !state.busy) {
                    Text("Excluir conta Cobre ID", color = AccountError)
                }
                TextButton(onClick = {
                    scope.launch {
                        runCatching { repository.logout() }
                        onDesktopGrantChanged()
                        onState(AccountUi(message = "Sessão encerrada."))
                    }
                }, enabled = !state.busy) { Text("Sair da conta", color = AccountMuted) }
            }
        }
        Text("O Cobre Server confirma a permissão. Biblioteca e áudio seguem diretamente do computador ao celular; pela VPN Tailscale, a conexão também funciona fora de casa sem abrir portas no roteador.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
    }
    }

    if (showDesktopDiscovery) {
        AlertDialog(
            onDismissRequest = { showDesktopDiscovery = false },
            title = { Text("Computadores na rede") },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("A descoberta mostra apenas computadores Cobre próximos. O acesso ainda precisa ser aprovado no Desktop.", color = AccountMuted)
                    if (discoveredDesktops.isEmpty()) Text(discoveryMessage, color = AccountMuted)
                    discoveredDesktops.forEach { desktop ->
                        OutlinedButton(
                            onClick = { showDesktopDiscovery = false; onDiscoveredDesktop(desktop) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(desktop.name, color = AccountText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(desktop.origin, color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDesktopDiscovery = false }) { Text("Fechar") } },
        )
    }

    if (showTailnetDialog) {
        val desktopDevices = state.devices.filter { it.type.equals("desktop", true) }
        val selectedDesktop = desktopDevices.firstOrNull { it.id == selectedTailnetHost }
        AlertDialog(
            onDismissRequest = { if (!state.busy) showTailnetDialog = false },
            title = { Text("Conectar pela VPN") },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Abra o Tailscale no celular e nos computadores que executam o Server e o Desktop; entre na mesma rede privada. Se os dois apps de computador estão no mesmo PC, use o mesmo IP com portas diferentes.", color = AccountMuted)
                    OutlinedTextField(
                        value = tailnetServerAddress,
                        onValueChange = { tailnetServerAddress = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Endereço VPN do Cobre Server") },
                        placeholder = { Text("http://100.x.x.x:8080") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        enabled = !state.busy,
                        colors = accountFieldColors(),
                    )
                    Text("Copie o endereço 100.x mostrado no painel do Server. Se Server e Desktop estiverem no mesmo PC, o IP pode ser igual; a porta muda.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    if (desktopDevices.isEmpty()) {
                        Text("Não encontrei um Desktop nesta conta Cobre ID. Entre com a mesma conta usada no computador e atualize os aparelhos.", color = AccountError)
                    } else {
                        Text("Escolha o Desktop", color = AccountText, fontWeight = FontWeight.SemiBold)
                        desktopDevices.forEach { device ->
                            OutlinedButton(onClick = { selectedTailnetHost = device.id }, modifier = Modifier.fillMaxWidth(), enabled = !state.busy) {
                                Text("${device.name} · ${if (device.online) "online" else "última presença"}", color = AccountText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = tailnetAddress,
                        onValueChange = { tailnetAddress = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Endereço VPN do Desktop") },
                        placeholder = { Text("http://100.90.80.70:8787") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        enabled = !state.busy,
                        colors = accountFieldColors(),
                    )
                    Text("O endereço 100.x ou o nome MagicDNS aparece em Conexões no Desktop. Ao continuar, o endereço do Server será salvo e o pedido será enviado. Aprove no Desktop.", color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                    if (state.busy && state.message.isNotBlank()) Text(state.message, color = AccountMuted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !state.busy && selectedDesktop != null &&
                        DesktopEndpoint.isTailscaleOrigin(safeLocalDesktopOrigin(tailnetServerAddress)) &&
                        runCatching { android.net.Uri.parse(tailnetServerAddress.trim()).port == 8080 }.getOrDefault(false) &&
                        DesktopEndpoint.isTailscaleOrigin(safeLocalDesktopOrigin(tailnetAddress)) &&
                        runCatching { android.net.Uri.parse(tailnetAddress.trim()).port == 8787 }.getOrDefault(false),
                    onClick = {
                        val endpoint = safeLocalDesktopOrigin(tailnetAddress)
                        val hostId = selectedDesktop?.id
                        if (endpoint == null || hostId == null) return@TextButton
                        showTailnetDialog = false
                        scope.launch {
                            onState(state.copy(busy = true, message = "Solicitando acesso ao Desktop…", error = false))
                            runCatching {
                                repository.saveServerUrl(tailnetServerAddress)
                                serverUrl = repository.serverUrl
                                val request = repository.requestDesktopAccess(hostId)
                                var approved: DesktopAccessStatus.Approved? = null
                                val deadline = SystemClock.elapsedRealtime() + request.expiresInSeconds * 1_000L
                                while (SystemClock.elapsedRealtime() < deadline) {
                                    delay(2_000)
                                    when (val result = repository.pollDesktopAccess(hostId, request.requestId)) {
                                        DesktopAccessStatus.Pending -> onState(state.copy(busy = true, message = "Aprove o pedido de acesso no Cobre Desktop.", error = false))
                                        is DesktopAccessStatus.Approved -> { approved = result; break }
                                    }
                                }
                                approved ?: throw CobreIdException("O pedido expirou. Tente novamente e aprove no Desktop dentro do prazo.")
                                endpoint
                            }.onSuccess { origin ->
                                onConnectRemoteDesktop(origin)
                                onState(state.copy(busy = false, message = "Acesso aprovado. Conectando ao Desktop pela VPN…", error = false))
                            }.onFailure { error ->
                                onState(state.copy(busy = false, message = error.message ?: "Não foi possível conectar pela VPN.", error = true))
                            }
                        }
                    },
                ) { Text("Solicitar acesso") }
            },
            dismissButton = { TextButton(onClick = { showTailnetDialog = false }, enabled = !state.busy) { Text("Cancelar") } },
        )
    }

    if (showDeleteAccount) {
        AlertDialog(
            onDismissRequest = { if (!state.busy) { showDeleteAccount = false; deletePassword = "" } },
            title = { Text("Excluir conta Cobre ID?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("A exclusão é permanente. O Server apagará a conta, os aparelhos vinculados, sessões e permissões. Músicas e preferências salvas neste celular serão mantidas.", color = AccountMuted)
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Confirme sua senha") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !state.busy,
                        colors = accountFieldColors(),
                    )
                    if (state.error && state.message.isNotBlank()) Text(state.message, color = AccountError, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !state.busy && deletePassword.isNotBlank(),
                    onClick = {
                        scope.launch {
                            onState(state.copy(busy = true, message = "Excluindo conta…", error = false))
                            runCatching { repository.deleteAccount(deletePassword) }
                                .onSuccess {
                                    deletePassword = ""
                                    showDeleteAccount = false
                                    onDesktopGrantChanged()
                                    onAccountDeleted()
                                    onState(AccountUi(message = "Conta Cobre ID excluída."))
                                }
                                .onFailure { onState(state.copy(busy = false, message = it.message ?: "Não foi possível excluir a conta.", error = true)) }
                        }
                    },
                ) { Text(if (state.busy) "Excluindo…" else "Excluir permanentemente", color = AccountError) }
            },
            dismissButton = { TextButton(onClick = { showDeleteAccount = false; deletePassword = "" }, enabled = !state.busy) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun accountFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = Color(0xFF302C28),
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = AccountMuted,
    focusedTextColor = AccountText,
    unfocusedTextColor = AccountText,
    cursorColor = MaterialTheme.colorScheme.primary,
)
