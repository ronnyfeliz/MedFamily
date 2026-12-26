package com.feliz.medfamilia.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Fondo global opaco y uniforme para toda la aplicación.
 * Elimina por completo degradados oscuros y transparencias que filtraban el fondo del sistema,
 * y establece el color de contenido semántico raíz para evitar texto negro heredado en modo oscuro.
 */
@Composable
fun AppBackground(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = LocalAppDarkTheme.current,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        content = content
    )
}
