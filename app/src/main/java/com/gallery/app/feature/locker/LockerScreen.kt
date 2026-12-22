package com.gallery.app.feature.locker

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gallery.app.core.database.entity.LockerItemEntity
import com.gallery.app.core.security.BiometricHelper
import com.gallery.app.ui.components.GalleryEmptyState
import com.gallery.app.ui.components.GallerySelectionTopBar
import com.gallery.app.ui.designsystem.GalleryColors
import com.gallery.app.ui.designsystem.GalleryDimensions
import com.gallery.app.ui.designsystem.GalleryShapes
import com.gallery.app.ui.designsystem.GalleryTypography
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LockerScreen(
    onBack: () -> Unit,
    viewModel: LockerViewModel = viewModel(factory = LockerViewModel.Factory),
    isDarkTheme: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val isAuthenticated by viewModel.isAuthenticated.collectAsState()
    val hasPin by viewModel.hasPin.collectAsState()
    val lockerItems by viewModel.lockerItems.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()

    val biometricHelper = remember { BiometricHelper(context) }
    var showPinDialog by remember { mutableStateOf(false) }
    var previewItem by remember { mutableStateOf<LockerItemEntity?>(null) }

    // Prevent screenshots and recents thumbnails while Locker is visible
    DisposableEffect(context) {
        val window = (context as? FragmentActivity)?.window
        val hadSecureFlag = window != null &&
            (window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!hadSecureFlag) {
                window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Auto-lock and wipe decrypted temp files whenever app goes to background
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                previewItem = null
                viewModel.lock()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun triggerAuth() {
        val activity = context as? FragmentActivity
        if (activity != null && biometricHelper.canAuthenticate()) {
            biometricHelper.authenticate(
                activity = activity,
                onSuccess = { viewModel.authenticate() },
                onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                onFailed = { Toast.makeText(context, "Authentication failed", Toast.LENGTH_SHORT).show() }
            )
        } else {
            Toast.makeText(
                context,
                if (hasPin) "Biometrics unavailable. Please use your PIN."
                else "Set up device lock or create a Locker PIN to continue.",
                Toast.LENGTH_SHORT
            ).show()
            showPinDialog = true
        }
    }

    Scaffold(
        containerColor = GalleryColors.Background,
        topBar = {
            if (isAuthenticated && isSelectionMode) {
                GallerySelectionTopBar(
                    selectedCount = selectedIds.size,
                    onCancel = { viewModel.clearSelection() },
                    onSelectAll = { viewModel.selectAll() }
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = "Locker",
                            style = GalleryTypography.screenTitle,
                            color = GalleryColors.TextPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = GalleryColors.TextPrimary
                            )
                        }
                    },
                    actions = {
                        if (isAuthenticated) {
                            if (lockerItems.isNotEmpty()) {
                                IconButton(onClick = { viewModel.enterSelectionMode() }) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Select",
                                        tint = GalleryColors.TextPrimary
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.lock() }) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Lock",
                                    tint = GalleryColors.TextPrimary
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = GalleryColors.Background
                    )
                )
            }
        },
        bottomBar = {
            if (isAuthenticated && isSelectionMode && selectedIds.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = GalleryColors.SurfaceContainer,
                    tonalElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 10.dp)
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                viewModel.restoreSelected { count ->
                                    Toast.makeText(context, "$count item(s) restored to Gallery", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GalleryColors.Primary),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Restore to Gallery")
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.deleteSelected()
                                Toast.makeText(context, "Items permanently deleted", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GalleryColors.DestructiveRed),
                            border = BorderStroke(1.dp, GalleryColors.DestructiveRed),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!isAuthenticated) {
            // Locker Auth Screen
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(GalleryColors.SurfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = "Unlock to view",
                        style = GalleryTypography.sectionHeader.copy(fontWeight = FontWeight.Bold),
                        color = GalleryColors.TextPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "your private photos and videos",
                        style = GalleryTypography.bodyMedium,
                        color = GalleryColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(48.dp))

                    Box(
                        modifier = Modifier
                            .size(GalleryDimensions.fingerprintCircleSize)
                            .clip(CircleShape)
                            .background(GalleryColors.LockerBlue)
                            .clickable { triggerAuth() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = "Authenticate with fingerprint",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Use fingerprint",
                        style = GalleryTypography.caption,
                        color = GalleryColors.TextSecondary
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    Surface(
                        modifier = Modifier
                            .width(180.dp)
                            .height(44.dp)
                            .clickable { showPinDialog = true },
                        shape = GalleryShapes.pill,
                        color = GalleryColors.SurfaceContainer,
                        border = BorderStroke(1.dp, GalleryColors.Outline)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Use PIN",
                                style = GalleryTypography.actionButton,
                                color = GalleryColors.TextPrimary
                            )
                        }
                    }
                }
            }
        } else {
            // Locker Contents (Authenticated)
            if (lockerItems.isEmpty()) {
                GalleryEmptyState(
                    message = "No items in Locker",
                    icon = Icons.Outlined.Lock,
                    modifier = Modifier.padding(innerPadding)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(GalleryDimensions.photoGridColumns),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding() + 80.dp,
                        start = GalleryDimensions.spaceXxs,
                        end = GalleryDimensions.spaceXxs
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = lockerItems, key = { it.id }) { item ->
                        val isSelected = item.id in selectedIds
                        val decryptedFile by produceState<java.io.File?>(initialValue = null, item.id) {
                            value = viewModel.getDecryptedFile(item)
                        }

                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .padding(GalleryDimensions.photoGridSpacing / 2)
                                .clip(GalleryShapes.thumbnail)
                                .background(GalleryColors.SurfaceContainer)
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            viewModel.toggleSelection(item.id)
                                        } else {
                                            previewItem = item
                                        }
                                    },
                                    onLongClick = {
                                        viewModel.enterSelectionMode()
                                        viewModel.toggleSelection(item.id)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (decryptedFile != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(decryptedFile)
                                        .size(500)
                                        .precision(coil.size.Precision.INEXACT)
                                        .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                                        .diskCachePolicy(coil.request.CachePolicy.DISABLED)
                                        .allowHardware(true)
                                        .allowRgb565(false)
                                        .crossfade(100)
                                        .build(),
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = GalleryColors.Primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(GalleryColors.SelectionOverlay)
                                )
                            }

                            if (isSelectionMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                                        contentDescription = null,
                                        tint = if (isSelected) GalleryColors.SelectionBlue else Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            if (item.mimeType.startsWith("video/")) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Preview Dialog
    previewItem?.let { item ->
        val decryptedFile by produceState<java.io.File?>(initialValue = null, item.id) {
            value = viewModel.getDecryptedFile(item)
        }
        AlertDialog(
            onDismissRequest = { previewItem = null },
            containerColor = Color(0xFF222328),
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = item.displayName.ifEmpty { "Locked Item" },
                    style = MaterialTheme.typography.titleMedium,
                    color = GalleryColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        if (decryptedFile != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(decryptedFile)
                                    .size(1600)
                                    .precision(coil.size.Precision.INEXACT)
                                    .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                                    .diskCachePolicy(coil.request.CachePolicy.DISABLED)
                                    .build(),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CircularProgressIndicator(
                                color = GalleryColors.Primary,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Size: ${Formatter.formatFileSize(context, item.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GalleryColors.TextSecondary
                        )
                        Text(
                            text = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(item.dateAdded)),
                            style = MaterialTheme.typography.bodySmall,
                            color = GalleryColors.TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toRestore = item
                        previewItem = null
                        viewModel.restoreLockerItem(toRestore) { success ->
                            val msg = if (success) "Restored to Gallery" else "Failed to restore item"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GalleryColors.Primary),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restore to Gallery")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val toDelete = item
                        previewItem = null
                        viewModel.deleteLockerItem(toDelete)
                        Toast.makeText(context, "Item deleted permanently", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Delete", color = GalleryColors.DestructiveRed)
                }
            }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }
        var isVerifying by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isVerifying) showPinDialog = false },
            title = {
                Text(
                    text = if (hasPin) "Enter PIN" else "Create Locker PIN",
                    style = GalleryTypography.sectionHeader
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!hasPin) {
                        Text(
                            text = "Set a 6-digit PIN to protect your Locker when biometrics aren't used.",
                            style = GalleryTypography.bodyMedium,
                            color = GalleryColors.TextSecondary
                        )
                    }
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }
                            if (digits.length <= 6) {
                                pin = digits
                                pinError = null
                            }
                        },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                        ),
                        placeholder = { Text("6-digit PIN") },
                        isError = pinError != null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!hasPin) {
                        OutlinedTextField(
                            value = confirmPin,
                            onValueChange = { input ->
                                val digits = input.filter { it.isDigit() }
                                if (digits.length <= 6) {
                                    confirmPin = digits
                                    pinError = null
                                }
                            },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                            ),
                            placeholder = { Text("Confirm 6-digit PIN") },
                            isError = pinError != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    pinError?.let { msg ->
                        Text(
                            text = msg,
                            style = GalleryTypography.caption,
                            color = GalleryColors.DestructiveRed
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isVerifying,
                    onClick = {
                        if (!hasPin) {
                            when {
                                pin.length != 6 -> pinError = "PIN must be 6 digits"
                                pin != confirmPin -> pinError = "PINs do not match"
                                else -> {
                                    isVerifying = true
                                    viewModel.setPin(pin) {
                                        isVerifying = false
                                        showPinDialog = false
                                    }
                                }
                            }
                        } else {
                            if (pin.length != 6) {
                                pinError = "Enter your 6-digit PIN"
                            } else {
                                isVerifying = true
                                viewModel.verifyPin(pin) { valid ->
                                    isVerifying = false
                                    if (valid) {
                                        showPinDialog = false
                                    } else {
                                        pin = ""
                                        pinError = "Incorrect PIN"
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(if (hasPin) "Unlock" else "Save & Unlock", color = GalleryColors.Primary)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isVerifying,
                    onClick = { showPinDialog = false }
                ) {
                    Text("Cancel", color = GalleryColors.TextSecondary)
                }
            },
            containerColor = GalleryColors.SurfaceContainerHigh,
            shape = GalleryShapes.dialog
        )
    }
}
