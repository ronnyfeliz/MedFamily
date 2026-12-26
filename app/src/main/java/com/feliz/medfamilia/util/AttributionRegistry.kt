package com.feliz.medfamilia.util

enum class AttributionCategory(val title: String) {
    SYSTEM_SOUNDS("Sonidos del sistema y notificaciones"),
    SOUND_EFFECTS("Efectos de sonido de la interfaz"),
    MEDICATION_ILLUSTRATIONS("Ilustraciones de medicamentos"),
    GRAPHIC_RESOURCES("Recursos gráficos, avatares y marca"),
    LIBRARIES_AND_TOOLS("Bibliotecas y software de terceros")
}

enum class AttributionOrigin(val label: String) {
    FIRST_PARTY("Recurso propio (MedFamily / INNOVATECH)"),
    ANDROID_SYSTEM("Sistema Android (AOSP)"),
    THIRD_PARTY_VERIFIED("Tercero verificado"),
    THIRD_PARTY_PENDING("Pendiente de especificación")
}

data class AttributionItem(
    val id: String,
    val name: String,
    val category: AttributionCategory,
    val origin: AttributionOrigin,
    val usage: String,
    val fileOrLocation: String,
    val author: String,
    val sourcePlatform: String,
    val licenseType: String,
    val sourceUrl: String = "",
    val licenseUrl: String = "",
    val isPendingSpecification: Boolean = false
) {
    fun matchesQuery(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return name.lowercase().contains(q) ||
            usage.lowercase().contains(q) ||
            fileOrLocation.lowercase().contains(q) ||
            author.lowercase().contains(q) ||
            sourcePlatform.lowercase().contains(q) ||
            licenseType.lowercase().contains(q) ||
            origin.label.lowercase().contains(q)
    }
}

object AttributionRegistry {
    private const val PENDING_AUDIO_NOTICE =
        "Recurso incorporado en el proyecto — fuente/licencia pendiente de especificación"
    private const val PENDING_GRAPHIC_NOTICE =
        "Recurso incorporado en el proyecto — fuente/licencia pendiente de especificación"

    val items: List<AttributionItem> = listOf(
        // ==================== SONIDOS DE NOTIFICACIONES Y ALARMAS ====================
        AttributionItem(
            id = "snd_chat_message",
            name = "UI Notify New Message V02 (Mensajes del chat familiar)",
            category = AttributionCategory.SYSTEM_SOUNDS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Canal med_familia_chat_messages_v1 y sonido dentro del chat al recibir un mensaje nuevo.",
            fileOrLocation = "res/raw/chat_message_notification.wav (196 KB)",
            author = "zenosounds (Freesound)",
            sourcePlatform = "Freesound (sound 885455)",
            licenseType = "Creative Commons Attribution 4.0 (CC BY 4.0) — requiere atribución",
            sourceUrl = "https://freesound.org/people/zenosounds/sounds/885455/",
            licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "snd_notification_med",
            name = "Recordatorio de medicamento y alarma",
            category = AttributionCategory.SYSTEM_SOUNDS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Canal principal de notificaciones de tomas programadas, stock y reproducción de alarma.",
            fileOrLocation = "res/raw/notification_med.wav (636 KB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente (audio freesound.org por verificar)",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "snd_taken",
            name = "Confirmación de dosis tomada",
            category = AttributionCategory.SYSTEM_SOUNDS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Canal med_familia_taken_channel y confirmación sonora al registrar una dosis tomada.",
            fileOrLocation = "res/raw/sound_tomado.wav (1.44 MB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "snd_not_taken",
            name = "Aviso de dosis no tomada u olvidada",
            category = AttributionCategory.SYSTEM_SOUNDS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Canal med_familia_not_taken_channel y alerta cuando se omite o pospone una toma.",
            fileOrLocation = "res/raw/sound_no_tomado.wav (125 KB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "snd_android_system_defaults",
            name = "Tonos y alertas predeterminados del sistema Android",
            category = AttributionCategory.SYSTEM_SOUNDS,
            origin = AttributionOrigin.ANDROID_SYSTEM,
            usage = "Respaldo de sonido/vibración del sistema operativo cuando un canal usa NotificationCompat.DEFAULT_ALL o permisos del dispositivo.",
            fileOrLocation = "Android SDK (NotificationCompat / AudioManager / NotificationManager)",
            author = "Android Open Source Project (Google / AOSP)",
            sourcePlatform = "Android SDK / Plataforma Android",
            licenseType = "Apache License 2.0 (proporcionado por Android, no por MedFamily)",
            sourceUrl = "https://source.android.com/",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            isPendingSpecification = false
        ),

        // ==================== EFECTOS DE SONIDO DE INTERFAZ ====================
        AttributionItem(
            id = "fx_stock_out",
            name = "Alerta de stock agotado o bajo",
            category = AttributionCategory.SOUND_EFFECTS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Aviso sonoro en alertas críticas de inventario sin existencias.",
            fileOrLocation = "res/raw/agotado_stock.wav (97 KB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "fx_stock_restock",
            name = "Confirmación de reposición de stock",
            category = AttributionCategory.SOUND_EFFECTS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Sonido de confirmación al reabastecer inventario o completar compra de medicamentos.",
            fileOrLocation = "res/raw/repuesto_stock.mp3 (20 KB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "fx_ui_click",
            name = "Clic de interacción de interfaz",
            category = AttributionCategory.SOUND_EFFECTS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Retroalimentación acústica sutil al pulsar botones y controles táctiles.",
            fileOrLocation = "res/raw/click_sound.mp3 (6.8 KB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "fx_ui_undo",
            name = "Reversión o deshacer registro",
            category = AttributionCategory.SOUND_EFFECTS,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "Sonido de confirmación al revertir una toma o deshacer una operación.",
            fileOrLocation = "res/raw/sound_undo.mp3 (21 KB)",
            author = PENDING_AUDIO_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),

        // ==================== ILUSTRACIONES DE MEDICAMENTOS ====================
        AttributionItem(
            id = "illus_fluent_emoji_3d",
            name = "Microsoft Fluent UI Emoji 3D — Ilustraciones de medicamentos",
            category = AttributionCategory.MEDICATION_ILLUSTRATIONS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Ilustraciones 3D a todo color para formas farmacéuticas (pastillas/tabletas, cápsulas, jarabes, gotas, sobres/polvos, inyecciones, cremas/pomadas, inhaladores/spray y otros/parches).",
            fileOrLocation = "MedicationIconCatalog.kt / MedicationTypeIcon.kt (9 recursos PNG 3D restaurados)",
            author = "Microsoft Corporation / Fluent UI Emoji Contributors",
            sourcePlatform = "GitHub / Microsoft Fluent UI Emoji",
            licenseType = "MIT License",
            sourceUrl = MedicationIconCatalog.FLUENT_EMOJI_REPO_URL,
            licenseUrl = MedicationIconCatalog.FLUENT_EMOJI_LICENSE_URL,
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "illus_health_icons_offline",
            name = "Health Icons — Paquete local de respaldo offline",
            category = AttributionCategory.MEDICATION_ILLUSTRATIONS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "9 ilustraciones empaquetadas localmente en res/drawable-nodpi como respaldo instantáneo sin conexión mientras carga o ante falta de red.",
            fileOrLocation = "res/drawable-nodpi/med_icon_*.png (9 archivos PNG)",
            author = "Resolve to Save Lives & colaboradores de Health Icons",
            sourcePlatform = "healthicons.org (CC0 Public Domain)",
            licenseType = "CC0 1.0 Universal (Dominio Público)",
            sourceUrl = "https://healthicons.org/",
            licenseUrl = MedicationIconCatalog.HEALTH_ICONS_LICENSE_URL,
            isPendingSpecification = false
        ),

        // ==================== RECURSOS GRÁFICOS, AVATARES Y MARCA ====================
        AttributionItem(
            id = "gfx_avatars_alohe",
            name = "Colección de 133 avatares PNG de perfil",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Avatares predeterminados e ilustrativos seleccionables en registro, perfil de usuario y miembros familiares.",
            fileOrLocation = "res/drawable-nodpi/avatar_*.png (133 archivos PNG)",
            author = "Alohe (alohe/avatars, Copyright 2022)",
            sourcePlatform = "GitHub",
            licenseType = "MIT License (verificado en archivo LICENCE del repositorio)",
            sourceUrl = "https://github.com/alohe/avatars",
            licenseUrl = "https://raw.githubusercontent.com/alohe/avatars/main/LICENCE",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_avatars_jpg_pending",
            name = "Avatares complementarios en formato JPG (4 archivos)",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_PENDING,
            usage = "4 ilustraciones adicionales incluidas en la colección de avatares de perfil.",
            fileOrLocation = "res/drawable-nodpi/avatar_3d_smooth_guy.jpg, avatar_brillant_1_guy.jpg, avatar_girl_brillant_1.jpg, avatar_man_avatar_white_52755981.jpg",
            author = PENDING_GRAPHIC_NOTICE,
            sourcePlatform = "Pendiente de especificación",
            licenseType = "Pendiente de especificación",
            isPendingSpecification = true
        ),
        AttributionItem(
            id = "gfx_avatars_dicebear",
            name = "API pública de avatares DiceBear v9",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Avatares PNG opcionales generados por semilla para personalizar la identidad visual de cada familia desde Editar familia.",
            fileOrLocation = "https://api.dicebear.com/9.x/{style}/png (estilos shapes, glass, rings, icons, thumbs, bottts-neutral, fun-emoji, identicon)",
            author = "DiceBear y autores de cada colección",
            sourcePlatform = "DiceBear HTTP API",
            licenseType = "CC0 1.0 / MIT / CC BY 4.0 según el estilo seleccionado (ver documentación oficial)",
            sourceUrl = "https://www.dicebear.com/licenses/",
            licenseUrl = "https://www.dicebear.com/licenses/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_brand_medfamily",
            name = "Identidad visual oficial de MedFamily e INNOVATECH",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.FIRST_PARTY,
            usage = "Logotipos oficiales v1.1 y v1.0, icono adaptativo de lanzamiento, splash screen y banner institucional.",
            fileOrLocation = "res/drawable-nodpi/ic_logo.png, ic_logo_v1_0.png, ic_app_icon_foreground.png, ic_innovatech_logo.png, img_banner_official.png",
            author = "INNOVATECH / MedFamily",
            sourcePlatform = "Recurso propio de la aplicación",
            licenseType = "Todos los derechos reservados — INNOVATECH",
            sourceUrl = "https://medfamily-app.netlify.app/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_material_icons",
            name = "Material Design Icons y Material Icons Extended",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Iconografía vectorial de navegación, acciones, calendario, reloj, chat y controles de interfaz.",
            fileOrLocation = "androidx.compose.material:material-icons-extended",
            author = "Google Design / AndroidX Jetpack",
            sourcePlatform = "Google Fonts / AndroidX",
            licenseType = "Apache License 2.0",
            sourceUrl = "https://fonts.google.com/icons",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_google_logo",
            name = "Icono de acceso con Google",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Botón de inicio de sesión mediante cuenta de Google.",
            fileOrLocation = "res/drawable/ic_google.xml",
            author = "Google LLC",
            sourcePlatform = "Google Identity Branding Guidelines",
            licenseType = "Marca comercial de Google LLC",
            sourceUrl = "https://developers.google.com/identity/branding-guidelines",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_wallpapers_local",
            name = "Colección local de fondos de chat vectoriales",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.FIRST_PARTY,
            usage = "Fondos vectoriales y degradados sin conexión organizados por categorías (Naturaleza, Paisajes, Abstractos, Minimalistas, Patrones, Tecnología).",
            fileOrLocation = "util/ChatWallpaperCatalog.kt & ui/components/chat/ChatAdvancedDialogs.kt",
            author = "INNOVATECH / MedFamily",
            sourcePlatform = "Recurso vectorial propio renderizado por GPU (sin mapas de bits)",
            licenseType = "Todos los derechos reservados — INNOVATECH",
            sourceUrl = "https://medfamily-app.netlify.app/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_openverse_api",
            name = "Openverse API (Galería de imágenes con licencias abiertas)",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Búsqueda paginada y obtención de fondos de chat en línea con atribución automática de autor y licencia Creative Commons / CC0.",
            fileOrLocation = "util/ChatWallpaperRemoteService.kt & util/ChatMediaService.kt",
            author = "WordPress Foundation / Openverse Contributors & creadores individuales",
            sourcePlatform = "Openverse API (api.openverse.org)",
            licenseType = "Licencias abiertas individuales (CC0, CC BY, CC BY-SA, Dominio público; ver atribución por imagen)",
            sourceUrl = "https://openverse.org/",
            licenseUrl = "https://creativecommons.org/licenses/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_wikimedia_commons_api",
            name = "Wikimedia Commons MediaWiki API",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Fuente pública de respaldo para imágenes en línea, GIFs, videos abiertos y miniaturas escaladas en el chat familiar.",
            fileOrLocation = "util/ChatWallpaperRemoteService.kt & util/ChatMediaService.kt",
            author = "Wikimedia Foundation & colaboradores individuales",
            sourcePlatform = "Wikimedia Commons (commons.wikimedia.org)",
            licenseType = "CC BY-SA / CC0 / Dominio público (ver atribución por imagen)",
            sourceUrl = "https://commons.wikimedia.org/",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_openmoji_stickers",
            name = "OpenMoji Sticker Catalog (PNG & Metadata JSON)",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Catálogo buscable en español e inglés de stickers transparentes de código abierto integrados en el selector multimedia del chat.",
            fileOrLocation = "util/ChatMediaService.kt (OpenMoji v15.1.0 vía jsDelivr CDN)",
            author = "HfG Schwäbisch Gmünd & OpenMoji Contributors",
            sourcePlatform = "OpenMoji (openmoji.org)",
            licenseType = "CC BY-SA 4.0",
            sourceUrl = "https://openmoji.org/",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "gfx_dailymotion_api",
            name = "Dailymotion Public Video Search & Player",
            category = AttributionCategory.GRAPHIC_RESOURCES,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Búsqueda paginada de videos públicos con filtro familiar y reproducción interna mediante reproductor embebido oficial.",
            fileOrLocation = "util/ChatMediaService.kt & ui/components/chat/ChatVideoPlayer.kt",
            author = "Dailymotion SA & creadores individuales",
            sourcePlatform = "Dailymotion Public Data API",
            licenseType = "Términos de servicio de API pública de Dailymotion",
            sourceUrl = "https://www.dailymotion.com/",
            isPendingSpecification = false
        ),

        // ==================== BIBLIOTECAS Y SOFTWARE DE TERCEROS ====================
        AttributionItem(
            id = "lib_jetpack_compose",
            name = "Jetpack Compose, Material 3, Navigation & Lifecycle",
            category = AttributionCategory.LIBRARIES_AND_TOOLS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Interfaz declarativa, diseño Material 3 adaptativo, navegación entre pantallas y ViewModels.",
            fileOrLocation = "androidx.compose.* / androidx.navigation / androidx.lifecycle / androidx.work",
            author = "Google / Android Open Source Project",
            sourcePlatform = "AndroidX Jetpack",
            licenseType = "Apache License 2.0",
            sourceUrl = "https://developer.android.com/jetpack",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "lib_media3_exoplayer",
            name = "AndroidX Media3 ExoPlayer (exoplayer, hls, dash, ui 1.6.1)",
            category = AttributionCategory.LIBRARIES_AND_TOOLS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Reproductor multimedia interno para videos directos (MP4, WebM, MOV, M4V, MKV, 3GP, OGV) y flujos adaptativos HLS/DASH en el chat familiar.",
            fileOrLocation = "androidx.media3:media3-exoplayer / media3-exoplayer-hls / media3-exoplayer-dash / media3-ui",
            author = "Google / AndroidX Media3 Contributors",
            sourcePlatform = "AndroidX Jetpack Media3",
            licenseType = "Apache License 2.0",
            sourceUrl = "https://developer.android.com/media/media3",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "lib_coil",
            name = "Coil (coil-compose & coil-gif 2.7.0)",
            category = AttributionCategory.LIBRARIES_AND_TOOLS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Carga asíncrona y caché persistente de ilustraciones médicas, fotografías y GIF/stickers en chat familiar.",
            fileOrLocation = "io.coil-kt:coil-compose:2.7.0 / io.coil-kt:coil-gif:2.7.0",
            author = "Coil Contributors",
            sourcePlatform = "GitHub / Maven Central",
            licenseType = "Apache License 2.0",
            sourceUrl = "https://github.com/coil-kt/coil",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "lib_firebase",
            name = "Firebase Android SDK & Google Play Services Auth",
            category = AttributionCategory.LIBRARIES_AND_TOOLS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Autenticación de usuarios, Cloud Firestore, notificaciones FCM, Crashlytics y Google Sign-In.",
            fileOrLocation = "com.google.firebase:firebase-bom & com.google.android.gms:play-services-auth",
            author = "Google LLC / Firebase",
            sourcePlatform = "Firebase Android SDK",
            licenseType = "Apache License 2.0",
            sourceUrl = "https://firebase.google.com/",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "lib_zxcvbn",
            name = "zxcvbn4j (com.nulab-inc:zxcvbn 1.9.0)",
            category = AttributionCategory.LIBRARIES_AND_TOOLS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Estimación local de entropía y resistencia real de contraseñas (detección de secuencias, repeticiones, patrones de teclado y diccionarios sin conexión).",
            fileOrLocation = "com.nulab-inc:zxcvbn:1.9.0",
            author = "Nulab Inc. / Dropbox zxcvbn Contributors",
            sourcePlatform = "GitHub / Maven Central",
            licenseType = "MIT License",
            sourceUrl = "https://github.com/nulab/zxcvbn4j",
            licenseUrl = "https://raw.githubusercontent.com/nulab/zxcvbn4j/main/LICENSE",
            isPendingSpecification = false
        ),
        AttributionItem(
            id = "lib_coroutines_junit",
            name = "Kotlinx Coroutines & JUnit 4",
            category = AttributionCategory.LIBRARIES_AND_TOOLS,
            origin = AttributionOrigin.THIRD_PARTY_VERIFIED,
            usage = "Concurrencia asíncrona estructurada y suite de pruebas unitarias JVM.",
            fileOrLocation = "org.jetbrains.kotlinx:kotlinx-coroutines-android & junit:junit:4.13.2",
            author = "JetBrains s.r.o. / JUnit Team",
            sourcePlatform = "GitHub / Maven Central",
            licenseType = "Apache License 2.0 / Eclipse Public License 1.0",
            sourceUrl = "https://github.com/Kotlin/kotlinx.coroutines",
            licenseUrl = "https://www.eclipse.org/legal/epl-v10.html",
            isPendingSpecification = false
        )
    )

    fun byCategory(category: AttributionCategory): List<AttributionItem> =
        items.filter { it.category == category }

    fun bundledRawAudioItems(): List<AttributionItem> =
        items.filter { it.fileOrLocation.startsWith("res/raw/") }

    fun verifiedCount(): Int =
        items.count { !it.isPendingSpecification }

    fun pendingCount(): Int =
        items.count { it.isPendingSpecification }
}
