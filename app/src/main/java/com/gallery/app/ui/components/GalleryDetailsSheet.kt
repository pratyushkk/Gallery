package com.gallery.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gallery.app.core.model.MediaItem
import com.gallery.app.ui.designsystem.GalleryColors
import com.gallery.app.ui.designsystem.GalleryDimensions
import com.gallery.app.ui.designsystem.GalleryShapes
import com.gallery.app.ui.designsystem.GalleryTypography
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryDetailsSheet(
    item: MediaItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val date = remember(item) {
        Date(item.dateTaken.takeIf { it > 0 } ?: item.dateAdded)
    }
    val dateFormatter = remember { SimpleDateFormat("MMMM d, yyyy  h:mm a", Locale.getDefault()) }
    val formattedDate = remember(date) { dateFormatter.format(date) }

    val exifInfo by androidx.compose.runtime.produceState<ExifDetails?>(initialValue = null, item.uri) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            readExifDetails(context, item)
        }
    }

    // Calculate MP and size accurately with explicit Locale
    val megapixels = remember(item.width, item.height) {
        if (item.width > 0 && item.height > 0) {
            val mp = (item.width.toLong() * item.height.toLong()) / 1_000_000.0
            if (mp >= 1.0) String.format(Locale.US, "%.1f MP", mp)
            else String.format(Locale.US, "%.2f MP", mp)
        } else ""
    }
    val fileSizeFormatted = remember(item.size) {
        android.text.format.Formatter.formatFileSize(context, item.size)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = GalleryColors.SurfaceContainer,
        shape = GalleryShapes.bottomSheet,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = GalleryColors.TextTertiary,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header: Date & Details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedDate,
                    style = GalleryTypography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = GalleryColors.TextPrimary
                )
                Text(
                    text = "Details",
                    style = GalleryTypography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = GalleryColors.AccentBlue
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Filename and storage path
            Text(
                text = item.displayName,
                style = GalleryTypography.cardSubtitle,
                color = GalleryColors.TextSecondary
            )
            if (item.relativePath.isNotEmpty()) {
                Text(
                    text = "/internal storage/${item.relativePath}",
                    style = GalleryTypography.caption,
                    color = GalleryColors.TextTertiary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Camera / Tech Details Box (populated from real EXIF when available)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = GalleryShapes.card,
                color = GalleryColors.SurfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    val cameraTitle = exifInfo?.deviceName?.takeIf { it.isNotBlank() }
                        ?: if (item.isVideo) "Video" else "Image"
                    Text(
                        text = cameraTitle,
                        style = GalleryTypography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = GalleryColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val specLine = listOfNotNull(
                        megapixels.takeIf { it.isNotEmpty() },
                        if (item.width > 0 && item.height > 0) "${item.width} x ${item.height}" else null,
                        fileSizeFormatted
                    ).joinToString("  ")
                    Text(
                        text = specLine,
                        style = GalleryTypography.bodyMedium,
                        color = GalleryColors.TextSecondary
                    )
                    exifInfo?.exposureSummary?.takeIf { it.isNotBlank() }?.let { exposure ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = exposure,
                            style = GalleryTypography.caption,
                            color = GalleryColors.TextTertiary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Location preview box (matching reference)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = GalleryShapes.card,
                color = GalleryColors.SurfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    // Map mockup background with pin
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF2C3E50)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = "Location Pin",
                            tint = GalleryColors.DestructiveRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = exifInfo?.coordinatesText ?: item.bucketName.ifEmpty { "Device Gallery" },
                        style = GalleryTypography.bodyMedium,
                        color = GalleryColors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Add location button row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { /* Location hook */ }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add location",
                    tint = GalleryColors.AccentBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Add location",
                    style = GalleryTypography.bodyMedium,
                    color = GalleryColors.AccentBlue
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private data class ExifDetails(
    val deviceName: String?,
    val exposureSummary: String?,
    val coordinatesText: String?
)

private fun readExifDetails(context: android.content.Context, item: MediaItem): ExifDetails? {
    if (!item.isImage) return null
    return try {
        context.contentResolver.openInputStream(item.uri)?.use { stream ->
            val exif = androidx.exifinterface.media.ExifInterface(stream)
            val make = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_MAKE)?.trim()
            val model = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_MODEL)?.trim()
            val deviceName = when {
                !make.isNullOrEmpty() && !model.isNullOrEmpty() ->
                    if (model.startsWith(make, ignoreCase = true)) model else "$make $model"
                !model.isNullOrEmpty() -> model
                !make.isNullOrEmpty() -> make
                else -> null
            }

            val fNumber = exif.getAttributeDouble(androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER, -1.0)
            val exposure = exif.getAttributeDouble(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME, -1.0)
            val iso = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)

            val exposureParts = buildList {
                if (fNumber > 0.0) add(String.format(Locale.US, "f/%.1f", fNumber))
                if (exposure > 0.0) {
                    if (exposure < 1.0) {
                        add("1/${Math.round(1.0 / exposure)} s")
                    } else {
                        add(String.format(Locale.US, "%.1f s", exposure))
                    }
                }
                if (!iso.isNullOrBlank()) add("ISO $iso")
            }

            val latLong = exif.latLong
            val coords = if (latLong != null) {
                String.format(Locale.US, "%.5f, %.5f", latLong[0], latLong[1])
            } else null

            ExifDetails(
                deviceName = deviceName,
                exposureSummary = exposureParts.joinToString("  ").ifEmpty { null },
                coordinatesText = coords
            )
        }
    } catch (_: Exception) {
        null
    }
}
