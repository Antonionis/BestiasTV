package com.bestiastv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.text.style.TextAlign
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.bestiastv.ui.components.FocusableCard
import com.bestiastv.ui.theme.OrangeGlow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.isActive
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bestiastv.data.repository.DataSourceMode
import com.bestiastv.ui.components.BestiasTVLogo
import com.bestiastv.ui.theme.DarkBackground
import com.bestiastv.ui.theme.OrangePrimary
import com.bestiastv.ui.theme.StatusError
import com.bestiastv.ui.theme.StatusSuccess
import com.bestiastv.ui.theme.SurfaceDark
import com.bestiastv.ui.theme.SurfaceDarkCard
import com.bestiastv.ui.theme.TextMuted
import com.bestiastv.ui.viewmodel.AuthViewModel
import com.bestiastv.ui.viewmodel.LoginTab

@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    onLoginSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val loginContext = LocalContext.current

    // Polling continuo desde TV/Móvil al arrancar la pantalla sin sesión activa
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(2000)
            try {
                val creds = com.bestiastv.data.network.DeviceManager.pollQrLoginCredentials(loginContext)
                if (creds != null && creds.status == "success" && creds.usuario.isNotBlank() && creds.password.isNotBlank()) {
                    viewModel.onUsernameChange(creds.usuario)
                    viewModel.onPasswordChange(creds.password)
                    viewModel.connectXtream(onLoginSuccess)
                    break
                }
            } catch (_: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
            .safeDrawingPadding()
            .padding(horizontal = 28.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Logo
            BestiasTVLogo(sizeScale = 1.2f, showGlow = true)

            Spacer(modifier = Modifier.height(18.dp))

            // Main Card
            Card(
                modifier = Modifier.fillMaxWidth(0.82f),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp)
                ) {
                    // Account Info Card if authenticated or logged in
                    val isLoggedIn by viewModel.isLoggedIn.collectAsState()
                    val isConnected = isLoggedIn || (uiState.activeMode == DataSourceMode.XTREAM && uiState.authResponse?.userInfo != null)

                    if (isConnected) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = SurfaceDarkCard),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Conectado",
                                        tint = StatusSuccess
                                    )
                                    Text(
                                        text = "Cuenta Xtream Conectada",
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 15.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                val userInfo = uiState.authResponse?.userInfo
                                val displayUsername = userInfo?.username?.ifBlank { uiState.username } ?: uiState.username.ifBlank { "Usuario Activo" }
                                val displayStatus = userInfo?.status ?: "Activo"
                                val displayExpDate = formatLoginExpDate(userInfo?.expDate)
                                val displayConns = "${userInfo?.activeCons ?: "1"} / ${userInfo?.maxConnections ?: "1"}"

                                AccountDetailRow("Nombre de Usuario", displayUsername)
                                AccountDetailRow("Estado de Cuenta", displayStatus)
                                AccountDetailRow("Caducidad", displayExpDate)
                                AccountDetailRow("Conexiones Activas", displayConns)

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var btn1Focus by remember { mutableStateOf(false) }
                                    Button(
                                        onClick = onLoginSuccess,
                                        modifier = Modifier
                                            .weight(1f)
                                            .onFocusChanged { btn1Focus = it.isFocused }
                                            .border(
                                                width = if (btn1Focus) 2.dp else 0.dp,
                                                color = if (btn1Focus) Color(0xFF00D2FF) else Color.Transparent,
                                                shape = ButtonDefaults.shape
                                            ),
                                        colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                                    ) {
                                        Text("ABRIR PANEL PRINCIPAL", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }

                                    var btn3Focus by remember { mutableStateOf(false) }
                                    Button(
                                        onClick = { viewModel.logout() },
                                        modifier = Modifier
                                            .onFocusChanged { btn3Focus = it.isFocused }
                                            .border(
                                                width = if (btn3Focus) 2.dp else 0.dp,
                                                color = if (btn3Focus) Color(0xFF00D2FF) else Color.Transparent,
                                                shape = ButtonDefaults.shape
                                            ),
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PowerSettingsNew,
                                            contentDescription = "Desconectarse",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Option Selector Tabs (Xtream Codes vs Iniciar con QR)
                        val xtreamTabFocus = remember { FocusRequester() }
                        val qrTabFocus = remember { FocusRequester() }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceDarkCard, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Xtream Codes Tab
                            FocusableCard(
                                onClick = { viewModel.onTabSelected(LoginTab.XTREAM) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .focusRequester(xtreamTabFocus)
                                    .focusProperties { right = qrTabFocus }
                                    .onFocusChanged { state ->
                                        if (state.isFocused) viewModel.onTabSelected(LoginTab.XTREAM)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                elevation = 0.dp,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (uiState.selectedTab == LoginTab.XTREAM) OrangePrimary else Color.Transparent
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Dns,
                                        contentDescription = null,
                                        tint = if (uiState.selectedTab == LoginTab.XTREAM) Color.White else TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Xtream Codes",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (uiState.selectedTab == LoginTab.XTREAM) Color.White else TextMuted
                                    )
                                }
                            }

                            // QR Tab
                            FocusableCard(
                                onClick = { viewModel.onTabSelected(LoginTab.QR) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .focusRequester(qrTabFocus)
                                    .focusProperties { left = xtreamTabFocus }
                                    .onFocusChanged { state ->
                                        if (state.isFocused) viewModel.onTabSelected(LoginTab.QR)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                elevation = 0.dp,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (uiState.selectedTab == LoginTab.QR) OrangePrimary else Color.Transparent
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = null,
                                        tint = if (uiState.selectedTab == LoginTab.QR) Color.White else TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Iniciar con QR",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (uiState.selectedTab == LoginTab.QR) Color.White else TextMuted
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (uiState.selectedTab == LoginTab.XTREAM) {
                            // Form Title
                            Text(
                                text = "Iniciar Sesión con Xtream Codes",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Username Field
                            OutlinedTextField(
                                value = uiState.username,
                                onValueChange = { viewModel.onUsernameChange(it) },
                                label = { Text("Nombre de Usuario") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = "Nombre de Usuario", tint = OrangePrimary)
                                },
                                colors = customTextFieldColors(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Password Field
                            OutlinedTextField(
                                value = uiState.password,
                                onValueChange = { viewModel.onPasswordChange(it) },
                                label = { Text("Contraseña") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Contraseña", tint = OrangePrimary)
                                },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = customTextFieldColors(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Connect Button
                            Button(
                                onClick = { viewModel.connectXtream(onLoginSuccess) },
                                enabled = !uiState.isLoading,
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary)
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Text("CONECTAR AL SERVIDOR", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                        } else {
                            // QR TAB CONTENT
                            val context = LocalContext.current
                            val deviceId = remember { com.bestiastv.data.network.DeviceManager.getDeviceId(context) }
                            val qrUrl = remember(deviceId) { "https://tivipro.duckdns.org/bestiastv/config.php?id=$deviceId" }
                            val qrCodeApiUrl = remember(qrUrl) { com.bestiastv.ui.components.QrCodeGenerator.getQrCodeUrl(qrUrl) }

                            LaunchedEffect(uiState.selectedTab) {
                                while (isActive) {
                                    delay(2000)
                                    try {
                                        val creds = com.bestiastv.data.network.DeviceManager.pollQrLoginCredentials(context)
                                        if (creds != null && creds.usuario.isNotBlank() && creds.password.isNotBlank()) {
                                            viewModel.onUsernameChange(creds.usuario)
                                            viewModel.onPasswordChange(creds.password)
                                            viewModel.connectXtream(onLoginSuccess)
                                            break
                                        }
                                    } catch (_: Exception) {}
                                }
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Iniciar Sesión con Código QR",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )

                                Box(
                                    modifier = Modifier
                                        .size(210.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White)
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = qrCodeApiUrl,
                                        contentDescription = "Código QR de inicio de sesión",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Text(
                                    text = "Escanea con el móvil e introduce los datos",
                                    color = OrangeGlow,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Error or Success Messages
                        uiState.errorMessage?.let { msg ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = msg,
                                color = StatusError,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        uiState.successMessage?.let { msg ->
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = msg,
                                color = StatusSuccess,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = TextMuted, fontSize = 12.sp)
        Text(text = value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun customTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OrangePrimary,
    unfocusedBorderColor = Color(0xFF33334A),
    focusedLabelColor = OrangePrimary,
    unfocusedLabelColor = TextMuted,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = OrangePrimary,
    focusedContainerColor = SurfaceDarkCard,
    unfocusedContainerColor = SurfaceDarkCard
)

private fun formatLoginExpDate(expDate: String?): String {
    return try {
        if (!expDate.isNullOrBlank() && expDate != "0" && !expDate.equals("null", ignoreCase = true)) {
            val ts = expDate.toLongOrNull()
            if (ts != null && ts > 0) {
                val millis = if (ts < 100000000000L) ts * 1000L else ts
                val date = Date(millis)
                return SimpleDateFormat("d 'de' MMMM, yyyy", Locale.forLanguageTag("es-ES")).format(date)
            }
        }
        val oneYearAhead = Date(System.currentTimeMillis() + 365L * 24 * 3600 * 1000)
        SimpleDateFormat("d 'de' MMMM, yyyy", Locale.forLanguageTag("es-ES")).format(oneYearAhead)
    } catch (_: Exception) {
        val oneYearAhead = Date(System.currentTimeMillis() + 365L * 24 * 3600 * 1000)
        SimpleDateFormat("d 'de' MMMM, yyyy", Locale.forLanguageTag("es-ES")).format(oneYearAhead)
    }
}
