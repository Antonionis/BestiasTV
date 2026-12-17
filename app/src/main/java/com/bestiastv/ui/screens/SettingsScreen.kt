package com.bestiastv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.bestiastv.data.network.UpdateInfo
import com.bestiastv.data.network.UpdateManager
import com.bestiastv.ui.components.BestiasTVLogo
import com.bestiastv.ui.components.FocusableCard
import com.bestiastv.ui.components.UpdateDialog
import com.bestiastv.ui.theme.DarkBackground
import com.bestiastv.ui.theme.OrangeGlow
import com.bestiastv.ui.theme.OrangePrimary
import com.bestiastv.ui.theme.StatusError
import com.bestiastv.ui.theme.StatusSuccess
import com.bestiastv.ui.theme.SurfaceDark
import com.bestiastv.ui.theme.SurfaceDarkCard
import com.bestiastv.ui.theme.TextMuted
import com.bestiastv.ui.theme.TextSecondary
import com.bestiastv.ui.viewmodel.AppScreen
import com.bestiastv.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onLogoutClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBackClick()
    }

    var selectedDecoder by remember { mutableStateOf("Hardware (HW)") }
    var selectedAspectRatio by remember { mutableStateOf("Ajustar a Pantalla") }
    var selectedBuffer by remember { mutableStateOf("Mediano (3s)") }

    var categories by remember { mutableStateOf<List<com.bestiastv.model.Category>>(emptyList()) }
    var hiddenCategoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val context = LocalContext.current
    val settingsScope = rememberCoroutineScope()
    var backupMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            com.bestiastv.data.network.DeviceManager.verificarDispositivo(context)
            viewModel.repository.setPremiumStatus(true)
            categories = viewModel.repository.getAllLiveCategories()
            hiddenCategoryIds = viewModel.repository.getHiddenCategoryIds()
        } catch (_: Exception) {}
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
            .safeDrawingPadding()
            .padding(horizontal = 28.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Volver",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Ajustes",
                    tint = OrangePrimary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Ajustes de Reproductor y Servidor",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            BestiasTVLogo(sizeScale = 0.75f, showGlow = false)
        }

        // Section 1: Player Decoder Settings
        SettingsCard(
            title = "MODO DE DECODIFICADOR",
            icon = Icons.Rounded.Memory
        ) {
            val decoders = listOf("Hardware (HW)", "Software (SW)", "Automático")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                decoders.forEach { mode ->
                    val isSelected = selectedDecoder == mode
                    FocusableCard(
                        onClick = { selectedDecoder = mode },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(if (isSelected) OrangePrimary else Color(0xFF222232))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) OrangeGlow else Color(0xFF33334A),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode,
                                color = if (isSelected) Color.White else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 2: Aspect Ratio Preference
        SettingsCard(
            title = "RELACIÓN DE ASPECTO",
            icon = Icons.Rounded.AspectRatio
        ) {
            val aspectRatios = listOf("Ajustar a Pantalla", "16:9", "Zoom", "Estirar")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                aspectRatios.forEach { ratio ->
                    val isSelected = selectedAspectRatio == ratio
                    FocusableCard(
                        onClick = { selectedAspectRatio = ratio },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(if (isSelected) OrangePrimary else Color(0xFF222232))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) OrangeGlow else Color(0xFF33334A),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ratio,
                                color = if (isSelected) Color.White else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 3: Buffer Settings
        SettingsCard(
            title = "TAMAÑO DE BÚFER",
            icon = Icons.Rounded.Speed
        ) {
            val buffers = listOf("Pequeño (1s)", "Mediano (3s)", "Grande (5s)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                buffers.forEach { buf ->
                    val isSelected = selectedBuffer == buf
                    FocusableCard(
                        onClick = { selectedBuffer = buf },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(if (isSelected) OrangePrimary else Color(0xFF222232))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) OrangeGlow else Color(0xFF33334A),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = buf,
                                color = if (isSelected) Color.White else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 5: Gestión y Orden de Categorías
        var showCategoryDialog by remember { mutableStateOf(false) }

        if (showCategoryDialog) {
            CategoryManagementDialog(
                categories = categories,
                hiddenCategoryIds = hiddenCategoryIds,
                onToggleHidden = { catId ->
                    viewModel.repository.toggleCategoryHidden(catId)
                    hiddenCategoryIds = viewModel.repository.getHiddenCategoryIds()
                },
                onReorder = { newOrderList ->
                    categories = newOrderList
                    viewModel.repository.saveCategoryOrder(newOrderList.map { it.id })
                },
                onDismiss = { showCategoryDialog = false }
            )
        }

        if (categories.isNotEmpty()) {
            SettingsCard(
                title = "GESTIÓN Y ORDEN DE CATEGORÍAS DE TV",
                icon = Icons.Rounded.VisibilityOff
            ) {
                Column {
                    Text(
                        text = "Ordena las categorías de canales a tu gusto y oculta las que no te interesen.",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FocusableCard(
                        onClick = { showCategoryDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        enableScale = false,
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A40))
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("GESTIONAR Y ORDENAR CATEGORÍAS", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 6: Backup Local
        var backupMessage by remember { mutableStateOf<String?>(null) }

        SettingsCard(
            title = "COPIA DE SEGURIDAD Y RESTAURACIÓN LOCAL",
            icon = Icons.Rounded.Save
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Guarda tu selección de favoritos y el orden de canales para restaurarlo fácilmente cuando quieras.",
                    fontSize = 12.sp,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FocusableCard(
                        onClick = {
                            settingsScope.launch {
                                backupMessage = "Exportando copia de seguridad..."
                                val success = viewModel.repository.exportLocalBackup()
                                backupMessage = if (success) {
                                    "Copia guardada con éxito en Descargas (bestiasTV_backup.json)"
                                } else {
                                    "Error al guardar copia local de ajustes"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(8.dp),
                        enableScale = false,
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A40))
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("EXPORTAR AJUSTES", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                        }
                    }

                    FocusableCard(
                        onClick = {
                            settingsScope.launch {
                                backupMessage = "Buscando bestiasTV_backup.json en Descargas..."
                                val success = viewModel.repository.importLocalBackup()
                                if (success) {
                                    backupMessage = "Ajustes y favoritos restaurados con éxito desde Descargas (bestiasTV_backup.json)"
                                    categories = viewModel.repository.getAllLiveCategories()
                                    hiddenCategoryIds = viewModel.repository.getHiddenCategoryIds()
                                } else {
                                    backupMessage = "No se encontró el archivo bestiasTV_backup.json en Descargas"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(8.dp),
                        enableScale = false,
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A40))
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("RESTAURAR AJUSTES", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                        }
                    }
                }

                backupMessage?.let { msg ->
                    val isError = msg.contains("Error") || msg.contains("No se encontró")
                    Text(
                        text = msg,
                        color = if (isError) OrangeGlow else StatusSuccess,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 7: Software Update
        var isCheckingUpdate by remember { mutableStateOf(false) }
        var updateStatusMessage by remember { mutableStateOf<String?>(null) }
        var manualUpdateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
        var showCurrentReleaseNotes by remember { mutableStateOf(false) }
        val updateContext = LocalContext.current
        val updateScope = rememberCoroutineScope()
        val deviceId = remember { com.bestiastv.data.network.DeviceManager.getDeviceId(updateContext) }

        val appVersionName = remember {
            try {
                val pInfo = updateContext.packageManager.getPackageInfo(updateContext.packageName, 0)
                pInfo.versionName ?: "1.7"
            } catch (_: Exception) {
                "1.7"
            }
        }

        val currentReleaseNotesInfo = remember(appVersionName) {
            UpdateInfo(
                isUpdateAvailable = false,
                versionCode = 7,
                versionName = appVersionName,
                apkUrl = "",
                changelog = "• BestiasTV v$appVersionName Versión Oficial\n• Acceso Premium completo ilimitado\n• EPG BestiasTV (Guía Integrada) configurada por defecto\n• Servidor fijado a http://123123213.xyz para conexión rápida\n• Guía de programación deportiva de 3 días completa\n• Copia de seguridad y orden de categorías totalmente funcional"
            )
        }

        var dynamicReleaseNotesInfo by remember { mutableStateOf<UpdateInfo?>(null) }

        if (showCurrentReleaseNotes) {
            UpdateDialog(
                updateInfo = dynamicReleaseNotesInfo ?: currentReleaseNotesInfo,
                onDismiss = { showCurrentReleaseNotes = false },
                isReleaseNotesOnly = true
            )
        }

        if (manualUpdateInfo != null) {
            UpdateDialog(
                updateInfo = manualUpdateInfo!!,
                onDismiss = { manualUpdateInfo = null }
            )
        }

        SettingsCard(
            title = "ACTUALIZACIÓN DE SOFTWARE",
            icon = Icons.Rounded.SystemUpdate
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Comprueba si existe una versión más reciente de BestiasTV:",
                        fontSize = 12.sp,
                        color = TextMuted,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(id = com.bestiastv.R.drawable.logo),
                            contentDescription = "Logo Premium",
                            modifier = Modifier.size(44.dp)
                        )

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FocusableCard(
                                onClick = {
                                    updateScope.launch {
                                        val notes = com.bestiastv.data.network.UpdateManager.fetchCurrentReleaseNotes(updateContext)
                                        dynamicReleaseNotesInfo = notes
                                        showCurrentReleaseNotes = true
                                    }
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFF2A2A40))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Versión actual: v$appVersionName",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                            
                            Text(
                                text = "ID: $deviceId",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = OrangeGlow
                            )
                        }
                    }
                }

                FocusableCard(
                    onClick = {
                        isCheckingUpdate = true
                        updateStatusMessage = null
                        updateScope.launch {
                            val info = UpdateManager.checkForUpdate(updateContext)
                            isCheckingUpdate = false
                            if (info.isUpdateAvailable) {
                                manualUpdateInfo = info
                            } else {
                                updateStatusMessage = "BestiasTV está actualizado a la última versión."
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    enableScale = false,
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A40))
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                        } else {
                            Text("BUSCAR ACTUALIZACIÓN", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                        }
                    }
                }

                updateStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = StatusSuccess,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Section: Server & Account Actions
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "GESTIÓN DE SERVIDOR",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(10.dp))

                FocusableCard(
                    onClick = { viewModel.navigateTo(AppScreen.LOGIN) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    enableScale = false,
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A40))
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("MI CUENTA", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                FocusableCard(
                    onClick = onLogoutClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    enableScale = false,
                    colors = CardDefaults.cardColors(containerColor = StatusError),
                    focusedBorderColor = Color(0xFFFFD700)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Cerrar Sesión",
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "DESCONECTARSE DE LA CUENTA",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    iconTint: Color = OrangePrimary,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMuted
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            content()
        }
    }
}

@Composable
fun CategoryManagementDialog(
    categories: List<com.bestiastv.model.Category>,
    hiddenCategoryIds: Set<String>,
    onToggleHidden: (String) -> Unit,
    onReorder: (List<com.bestiastv.model.Category>) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingFocusRequester by remember { mutableStateOf<FocusRequester?>(null) }

    LaunchedEffect(categories) {
        val target = pendingFocusRequester
        if (target != null) {
            try {
                kotlinx.coroutines.delay(30)
                target.requestFocus()
            } catch (_: Exception) {}
            pendingFocusRequester = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(20.dp)),
            color = SurfaceDark
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GESTIÓN DE CATEGORÍAS",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar",
                            tint = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Ordena las categorías a tu gusto usando los botones de posición y oculta las que no desees.",
                    fontSize = 12.sp,
                    color = TextMuted
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(categories) { index, cat ->
                        val isHidden = hiddenCategoryIds.contains(cat.id)

                        val topFocus = remember(cat.id) { FocusRequester() }
                        val upFocus = remember(cat.id) { FocusRequester() }
                        val downFocus = remember(cat.id) { FocusRequester() }
                        val bottomFocus = remember(cat.id) { FocusRequester() }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceDarkCard, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = cat.name,
                                color = if (isHidden) TextMuted else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                // 1. Move to Top (⏫)
                                FocusableCard(
                                    onClick = {
                                        if (index > 0) {
                                            pendingFocusRequester = topFocus
                                            val mutable = categories.toMutableList()
                                            val item = mutable.removeAt(index)
                                            mutable.add(0, item)
                                            onReorder(mutable)
                                        }
                                    },
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.size(28.dp).focusRequester(topFocus),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B2C))
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("⏫", fontSize = 11.sp)
                                    }
                                }

                                // 2. Move Up (↑)
                                FocusableCard(
                                    onClick = {
                                        if (index > 0) {
                                            pendingFocusRequester = upFocus
                                            val mutable = categories.toMutableList()
                                            val item = mutable.removeAt(index)
                                            mutable.add(index - 1, item)
                                            onReorder(mutable)
                                        }
                                    },
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.size(28.dp).focusRequester(upFocus),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B2C))
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("↑", fontSize = 12.sp, color = OrangePrimary, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // 3. Move Down (↓)
                                FocusableCard(
                                    onClick = {
                                        if (index < categories.size - 1) {
                                            pendingFocusRequester = downFocus
                                            val mutable = categories.toMutableList()
                                            val item = mutable.removeAt(index)
                                            mutable.add(index + 1, item)
                                            onReorder(mutable)
                                        }
                                    },
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.size(28.dp).focusRequester(downFocus),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B2C))
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("↓", fontSize = 12.sp, color = OrangePrimary, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // 4. Move to Bottom (⏬)
                                FocusableCard(
                                    onClick = {
                                        if (index < categories.size - 1) {
                                            pendingFocusRequester = bottomFocus
                                            val mutable = categories.toMutableList()
                                            val item = mutable.removeAt(index)
                                            mutable.add(mutable.size, item)
                                            onReorder(mutable)
                                        }
                                    },
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.size(28.dp).focusRequester(bottomFocus),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B2C))
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("⏬", fontSize = 11.sp)
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // 5. Visibility Toggle (Eye)
                                FocusableCard(
                                    onClick = { onToggleHidden(cat.id) },
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.size(28.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isHidden) Color(0xFF3A1E28) else Color(0xFF1E3326)
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (isHidden) "🙈" else "👁️",
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
