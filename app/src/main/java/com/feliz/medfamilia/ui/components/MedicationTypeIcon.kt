package com.feliz.medfamilia.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.MedicationIconCatalog

/**
 * Resuelve el recurso local de respaldo (res/drawable-nodpi) para cada categoría de medicamento.
 * Las ilustraciones principales se cargan y cachean con Coil desde Health Icons (@2x PNG, CC0 1.0).
 */
@DrawableRes
fun medicationTypeIconRes(tipo: String): Int {
    return when (MedicationIconCatalog.resolveCategory(tipo)) {
        MedicationIconCatalog.CATEGORY_PASTILLA -> R.drawable.med_icon_pastilla
        MedicationIconCatalog.CATEGORY_CAPSULA -> R.drawable.med_icon_capsula
        MedicationIconCatalog.CATEGORY_JARABE -> R.drawable.med_icon_jarabe
        MedicationIconCatalog.CATEGORY_GOTAS -> R.drawable.med_icon_gotas
        MedicationIconCatalog.CATEGORY_POLVO -> R.drawable.med_icon_polvo
        MedicationIconCatalog.CATEGORY_INYECCION -> R.drawable.med_icon_inyeccion
        MedicationIconCatalog.CATEGORY_CREMA -> R.drawable.med_icon_crema
        MedicationIconCatalog.CATEGORY_INHALADOR,
        MedicationIconCatalog.CATEGORY_SPRAY -> R.drawable.med_icon_inhalador
        MedicationIconCatalog.CATEGORY_SUPOSITORIO,
        MedicationIconCatalog.CATEGORY_PARCHE,
        MedicationIconCatalog.CATEGORY_OTRO -> R.drawable.med_icon_otros
        else -> R.drawable.med_icon_otros
    }
}

/**
 * Ilustración representativa del tipo de medicamento.
 * Restaura las ilustraciones 3D a todo color de Microsoft Fluent UI Emoji (sin alterar colores con tint)
 * con caché persistente (memoria + disco vía Coil) y respaldo offline instantáneo en res/drawable-nodpi.
 */
@Composable
fun MedicationTypeIcon(
    tipo: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null
) {
    val resolvedTint = if (tint != Color.Unspecified) tint else MaterialTheme.colorScheme.primary
    val colorFilter = remember(resolvedTint) { ColorFilter.tint(resolvedTint) }
    val fallbackRes = remember(tipo) { medicationTypeIconRes(tipo) }
    val description = contentDescription ?: MedicationIconCatalog.resolveDisplayLabel(tipo)
    val iconModifier = modifier.size(size)

    if (LocalInspectionMode.current) {
        Image(
            painter = painterResource(id = fallbackRes),
            contentDescription = description,
            colorFilter = colorFilter,
            contentScale = ContentScale.Fit,
            modifier = iconModifier
        )
        return
    }

    val context = LocalContext.current
    val imageUrl = remember(tipo) { MedicationIconCatalog.resolveUrl(tipo) }
    val imageLoader = remember(context) { ChatMediaService.getImageLoader(context) }
    val imageRequest = remember(context, imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    SubcomposeAsyncImage(
        model = imageRequest,
        imageLoader = imageLoader,
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = iconModifier,
        loading = {
            Image(
                painter = painterResource(id = fallbackRes),
                contentDescription = description,
                colorFilter = colorFilter,
                alpha = 0.72f,
                contentScale = ContentScale.Fit,
                modifier = iconModifier
            )
        },
        error = {
            Image(
                painter = painterResource(id = fallbackRes),
                contentDescription = description,
                colorFilter = colorFilter,
                contentScale = ContentScale.Fit,
                modifier = iconModifier
            )
        },
        success = {
            SubcomposeAsyncImageContent(
                contentScale = ContentScale.Fit
            )
        }
    )
}
