package com.feliz.medfamilia.ui.components.help

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.util.AppLocaleManager

/**
 * Proveedor centralizado de textos e instrucciones de ayuda contextual para MedFamily.
 * Toda explicación corresponde estrictamente al comportamiento real implementado en la versión actual.
 */
object HelpContentProvider {

    private val entries: Map<HelpTopic, ContextualHelpContent> = mapOf(
        HelpTopic.HOME_DASHBOARD to ContextualHelpContent(
            topic = HelpTopic.HOME_DASHBOARD,
            moduleBadge = "Inicio y navegación",
            title = "Pantalla principal (Inicio)",
            purpose = "Resume tus pacientes, medicamentos independientes, tratamientos activos y el avance real del día.",
            howToUse = "Desliza la pantalla para consultar los indicadores del día, las tomas pendientes o completadas de tus medicamentos y los accesos directos a tratamientos activos y notificaciones sin leer.",
            steps = listOf(
                "Revisa el contador de notificaciones en la parte superior para abrir avisos recientes.",
                "Consulta en el resumen el progreso real de cumplimiento y las dosis de hoy.",
                "Toca un medicamento o tratamiento de la tarjeta para abrir su gestión detallada."
            ),
            permissionsAndLimits = "Solo ves los pacientes, medicamentos, tratamientos y avisos pertenecientes a tu cuenta o a grupos familiares donde tienes permiso de visualización.",
            warning = "Si no tienes conexión a Internet, la información mostrada corresponde al último estado disponible localmente y podrás reintentar la sincronización.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Seguimiento rápido de la mañana",
                    detail = "Si ves dosis pendientes en tus tarjetas del día, entra al tratamiento correspondiente para marcar «Tomado» o «No tomado» con tu usuario autenticado."
                )
            ),
            icon = MedIcons.Home
        ),

        HelpTopic.NAVIGATION_DRAWER to ContextualHelpContent(
            topic = HelpTopic.NAVIGATION_DRAWER,
            moduleBadge = "Inicio y navegación",
            title = "Menú lateral y barra inferior",
            purpose = "Organiza el acceso a todos los módulos clínicos, familiares y de configuración sin saturar la pantalla.",
            howToUse = "Usa la barra inferior para cambiar al instante entre las 5 áreas frecuentes (Inicio, Tratamientos, Terapias, Chat y Compras). Abre el menú lateral (icono ☰) para ir a pacientes, citas, directorio, stock, familia, notificaciones, reportes, notas, papelera y ajustes.",
            steps = listOf(
                "Toca cualquiera de los 5 accesos de la barra inferior para navegación principal rápida.",
                "Pulsa ☰ arriba a la izquierda para abrir las secciones completas organizadas en Gestión clínica, Familia y Sistema.",
                "Desde el final del menú lateral también puedes cerrar sesión de forma segura."
            ),
            permissionsAndLimits = "Las pantallas a las que accedas aplican automáticamente los permisos configurados en cada familia a la que perteneces.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Contadores circulares",
                    detail = "El círculo en Chat muestra los mensajes sin leer y el círculo en Notificaciones indica los avisos pendientes."
                )
            ),
            icon = MedIcons.Menu
        ),

        HelpTopic.LOGIN to ContextualHelpContent(
            topic = HelpTopic.LOGIN,
            moduleBadge = "Autenticación y cuenta",
            title = "Inicio de sesión",
            purpose = "Permite entrar de forma segura a tu cuenta con correo y contraseña o con tu cuenta de Google.",
            howToUse = "Introduce el correo electrónico y la contraseña de tu cuenta y pulsa el botón de ingreso, o elige continuar con Google. Si olvidaste tu clave, utiliza el enlace de recuperación para recibir un correo de restablecimiento.",
            steps = listOf(
                "Escribe tu correo electrónico sin espacios adicionales.",
                "Ingresa tu contraseña (puedes usar el icono del ojo para verificarla antes de entrar).",
                "Si usas Google, selecciona tu cuenta autorizada en el selector del sistema."
            ),
            permissionsAndLimits = "Por seguridad, si acumulas 5 intentos consecutivos con contraseña incorrecta, el acceso con ese correo queda bloqueado temporalmente durante 3 minutos con contador regresivo visible.",
            warning = "Si acabas de crear una cuenta con correo y contraseña, primero deberás confirmar el enlace de verificación enviado a tu bandeja antes de acceder a la aplicación.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Bloqueo de protección",
                    detail = "Al completar los 3 minutos de espera tras 5 fallos, el formulario se desbloquea automáticamente para volver a intentar."
                )
            ),
            icon = MedIcons.Login
        ),

        HelpTopic.REGISTER to ContextualHelpContent(
            topic = HelpTopic.REGISTER,
            moduleBadge = "Autenticación y cuenta",
            title = "Registro de nueva cuenta",
            purpose = "Crea tu perfil personal en MedFamily con nombre de usuario único, correo verificado y control de edad.",
            howToUse = "Completa tu @usuario, nombre completo, fecha de nacimiento, correo electrónico y una contraseña segura evaluada en tiempo real por el indicador de fortaleza.",
            steps = listOf(
                "Elige un nombre de usuario único sin duplicados ni caracteres no permitidos.",
                "Selecciona tu fecha de nacimiento real desde el selector de calendario.",
                "Define una contraseña sólida (evita secuencias simples o palabras predecibles).",
                "Confirma el registro y verifica tu correo desde el enlace enviado."
            ),
            permissionsAndLimits = "La contraseña larga pero repetitiva o predecible (como «1234567890123456» o «aaaaaaaa») se clasifica como débil aunque cumpla el mínimo de longitud.",
            warning = "El método con el que te registres (correo o Google) determina cómo se administrará después el cambio de correo y contraseña desde tu perfil.",
            icon = MedIcons.PersonAdd
        ),

        HelpTopic.EMAIL_VERIFICATION to ContextualHelpContent(
            topic = HelpTopic.EMAIL_VERIFICATION,
            moduleBadge = "Autenticación y cuenta",
            title = "Verificación de correo electrónico",
            purpose = "Confirma que eres el titular del correo registrado antes de habilitar el acceso a datos médicos y familiares.",
            howToUse = "Abre tu bandeja de entrada o carpeta de correo no deseado, pulsa el enlace de verificación de Firebase y luego vuelve a MedFamily para presionar el botón de comprobación.",
            steps = listOf(
                "Revisa el correo mostrado en pantalla.",
                "Si no lo recibiste tras unos minutos, usa «Reenviar correo».",
                "Después de abrir el enlace de confirmación en tu correo, toca «Ya verifiqué mi correo»."
            ),
            permissionsAndLimits = "Mientras el correo siga sin verificar, las pantallas privadas de tratamientos, familias y chat permanecen restringidas.",
            warning = "Si no encuentras el mensaje, revisa la carpeta de Spam o Promociones antes de reenviar otro.",
            icon = MedIcons.Email
        ),

        HelpTopic.ACCOUNT_SECURITY to ContextualHelpContent(
            topic = HelpTopic.ACCOUNT_SECURITY,
            moduleBadge = "Autenticación y cuenta",
            title = "Seguridad y gestión de cuenta",
            purpose = "Permite cambiar tu contraseña, nombre de usuario, correo electrónico o solicitar recuperación de clave.",
            howToUse = "Introduce los datos solicitados en cada formulario. En cambios sensibles (correo o contraseña), Firebase puede requerir que confirmes primero tu contraseña actual por seguridad.",
            steps = listOf(
                "Para cambiar usuario: escribe un @usuario disponible que supere las validaciones de longitud y formato.",
                "Para cambiar contraseña: ingresa tu clave actual, define una nueva fuerte y confírmala.",
                "Para cambiar correo: introduce el nuevo correo y confirma el enlace de verificación enviado."
            ),
            permissionsAndLimits = "Las cuentas registradas exclusivamente con Google administran su contraseña y correo principal directamente desde Google; MedFamily bloquea esos formularios para evitar inconsistencias.",
            warning = "Al cambiar tu correo electrónico, el cambio definitivo solo se completa después de abrir el enlace de verificación en la nueva dirección.",
            icon = MedIcons.Security
        ),

        HelpTopic.TREATMENTS_LIST to ContextualHelpContent(
            topic = HelpTopic.TREATMENTS_LIST,
            moduleBadge = "Tratamientos",
            title = "Listado y organización de tratamientos",
            purpose = "Centraliza los tratamientos médicos propios y familiares, con filtros avanzados, vistas y acceso a archivados.",
            howToUse = "Usa el buscador superior, alterna entre vista de lista o cuadrícula, ordena o filtra por estado y toca cualquier tarjeta para abrir su detalle. Desde la barra superior puedes revisar solicitudes compartidas o cambiar a tratamientos archivados.",
            steps = listOf(
                "Toca «+» para crear un nuevo tratamiento.",
                "Usa la barra de herramientas para buscar, cambiar vista Lista/Cuadrícula, ordenar o filtrar por fechas.",
                "Pulsa el botón de «Archivados» para consultar tratamientos finalizados o archivados previamente."
            ),
            permissionsAndLimits = "Los tratamientos compartidos con una familia respetan tus permisos familiares: algunos roles solo pueden consultar o administrar dosis, mientras que crear, editar o aprobar solicitudes depende de la configuración familiar.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Solicitudes pendientes",
                    detail = "Si alguien intenta vincular un tratamiento a tu familia y requiere aprobación, verás la notificación en la bandeja de solicitudes."
                )
            ),
            icon = MedIcons.Treatment
        ),

        HelpTopic.TREATMENT_DETAIL to ContextualHelpContent(
            topic = HelpTopic.TREATMENT_DETAIL,
            moduleBadge = "Tratamientos",
            title = "Seguimiento y detalles del tratamiento",
            purpose = "Permite registrar dosis diarias («Tomado» / «No tomado»), consultar avances reales, administrar notas, compartir en familia y exportar reportes.",
            howToUse = "Consulta en la parte superior el tiempo efectivo, la barra de progreso total del tratamiento y la barra de progreso del día de hoy. Agrega medicamentos seleccionándolos desde tu inventario centralizado para evitar duplicados; al guardar recibirás confirmación visible y la lista se actualizará con sus horarios.",
            steps = listOf(
                "Para registrar una toma, pulsa «Tomado» o «No tomado»; fuera de horario se solicitará la hora real y el motivo correspondiente.",
                "Si un tratamiento familiar utiliza un medicamento cuyo inventario sigue siendo personal/privado, otro integrante solo podrá registrar la toma tras confirmar que no se descontarán existencias.",
                "Desde el icono de notas administra anotaciones del tratamiento, y desde el icono de descarga exporta en PDF, TXT, JSON o PNG."
            ),
            permissionsAndLimits = "La visibilidad de los medicamentos vinculados dentro del tratamiento se hereda automáticamente del ámbito del tratamiento (personal o familiar), manteniendo independiente el ámbito de su ficha en el inventario centralizado. La conversión entre Personal y Familiar conserva medicamentos, horarios e historial. Pasadas 24 h desde la hora programada, las dosis quedan cerradas en solo lectura.",
            warning = "Si desvinculas un medicamento de un tratamiento, solo se elimina su relación con ese tratamiento; su ficha y existencias en Inventario/Stock permanecen intactas.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Dos barras de progreso",
                    detail = "La primera barra mide el avance global acumulado desde el inicio del tratamiento; la segunda refleja únicamente el cumplimiento de las actividades programadas para hoy."
                )
            ),
            icon = MedIcons.MedicalServices
        ),

        HelpTopic.TREATMENT_FORM to ContextualHelpContent(
            topic = HelpTopic.TREATMENT_FORM,
            moduleBadge = "Tratamientos",
            title = "Creación y edición de tratamientos",
            purpose = "Configura nombre, paciente asociado, fechas, profesional responsable, medicamentos, dosificación y vinculación familiar.",
            howToUse = "Selecciona el paciente, define la fecha de inicio (y fin si aplica) y guarda el tratamiento para agregar sus medicamentos y planes horarios o por etapas.",
            steps = listOf(
                "Asigna un nombre claro y selecciona al paciente destinatario.",
                "Configura la fecha de inicio y, opcionalmente, fecha prevista de finalización o profesional.",
                "Si deseas compartirlo con una familia, verifica si el envío es directo o queda pendiente de aprobación por un administrador."
            ),
            permissionsAndLimits = "Solo puedes editar tratamientos activos cuando eres su propietario o tienes permiso de edición familiar.",
            warning = "No es posible modificar la configuración de un tratamiento ya finalizado o archivado a menos que un usuario autorizado lo reabra cuando corresponda.",
            icon = MedIcons.Add
        ),

        HelpTopic.TREATMENT_ARCHIVE_ACTION to ContextualHelpContent(
            topic = HelpTopic.TREATMENT_ARCHIVE_ACTION,
            moduleBadge = "Acciones importantes",
            title = "¿Qué ocurre al archivar o finalizar un tratamiento?",
            purpose = "Explica las consecuencias de cambiar un tratamiento a estado Finalizado, Suspendido o Archivado.",
            howToUse = "Usa estas opciones según la etapa clínica del paciente: «Suspender» pausa el tratamiento temporalmente (puede indicar fecha de reanudación); «Finalizar» o «Archivar» cierra el ciclo activo y lo mueve al listado de archivados / historial protegido.",
            steps = listOf(
                "Suspender: detiene alertas activas sin perder días efectivos acumulados; luego podrás reactivarlo.",
                "Finalizar / Archivar: marca el cierre clínico y deja las notas vinculadas en modo de solo lectura.",
                "Reabrir / Restaurar: si eres propietario o tienes permiso, puedes devolver un tratamiento archivado o finalizado al estado activo."
            ),
            permissionsAndLimits = "La autoridad principal sobre finalizar, suspender, reabrir o desvincular de una familia pertenece al creador o propietario del tratamiento.",
            warning = "Archivar un tratamiento NO borra el historial ni reduce tu Stock. Los registros históricos se conservan protegidos y siguen disponibles en reportes y exportaciones.",
            icon = MedIcons.Archive
        ),

        HelpTopic.REVERT_DOSE_ACTION to ContextualHelpContent(
            topic = HelpTopic.REVERT_DOSE_ACTION,
            moduleBadge = "Acciones importantes",
            title = "Reversión de toma o sesión registrada",
            purpose = "Aclara qué ocurre cuando deshaces una administración marcada como Tomado/No tomado o una sesión realizada/no realizada.",
            howToUse = "Si registraste por error una toma o asistencia, pulsa la opción de revertir, indica el motivo obligatorio y confirma en el diálogo de seguridad revisando paciente, medicamento/sesión, hora y responsable original.",
            permissionsAndLimits = "Solo los usuarios con permiso de registro o gestión en ese tratamiento/terapia pueden revertir marcas. En dosis de medicamentos, no es posible marcar, editar ni revertir pasadas 24 h desde su hora programada.",
            warning = "La reversión devuelve el registro a «Pendiente», restaura exactamente la cantidad de inventario que realmente se descontó (sin inventar stock si la toma no descontó existencias), recalcula el progreso y guarda el motivo, usuario y fecha en auditoría.",
            icon = MedIcons.RestoreAction
        ),

        HelpTopic.THERAPIES_LIST to ContextualHelpContent(
            topic = HelpTopic.THERAPIES_LIST,
            moduleBadge = "Terapias",
            title = "Módulo integral de Terapias",
            purpose = "Permite llevar múltiples terapias simultáneas e independientes por paciente (física, lenguaje, ocupacional, conductual o personalizadas).",
            howToUse = "Alterna entre vista de lista o cuadrícula, ordena alfabéticamente o por fecha/estado y filtra por paciente, especialidad o terapeuta. Toca cualquier tarjeta para gestionar sesiones, pagos y notas.",
            steps = listOf(
                "Un mismo paciente puede tener tantas terapias activas como necesite al mismo tiempo.",
                "Toca el icono de calendario en la barra superior para abrir la Agenda General consolidada de todas las terapias.",
                "Pulsa «+» para dar de alta una nueva terapia."
            ),
            permissionsAndLimits = "Las acciones de crear, editar, marcar asistencia, registrar pagos o archivar dependen de tus permisos en la familia o de si la terapia es personal.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Terapias independientes",
                    detail = "Pausar o finalizar una terapia física no altera horarios, sesiones ni pagos de la terapia del habla del mismo paciente."
                )
            ),
            icon = MedIcons.Therapy
        ),

        HelpTopic.THERAPY_DETAIL to ContextualHelpContent(
            topic = HelpTopic.THERAPY_DETAIL,
            moduleBadge = "Terapias",
            title = "Detalle de terapia, sesiones y pagos",
            purpose = "Controla la asistencia sesión por sesión, notas del terapeuta, registro de costos y abonos, estado y exportación PDF/Excel.",
            howToUse = "En la pantalla de detalle puedes registrar sesiones como realizadas o no realizadas (con opción de reversión confirmada), escribir notas clínicas, anotar pagos realizados y generar o compartir reportes del paciente.",
            steps = listOf(
                "Usa el menú superior (⋮) para cambiar estado (Activa, Pausada, Finalizada, Cancelada), editar, compartir o archivar.",
                "Marca la asistencia en cada sesión y agrega observaciones clínicas si lo necesitas.",
                "Registra pagos o abonos en la sección financiera para controlar saldo pendiente."
            ),
            permissionsAndLimits = "Las exportaciones en PDF y Excel y la compartición por WhatsApp/Telegram o Sistema respetan los permisos de acceso y privacidad familiar configurados.",
            icon = MedIcons.CalendarToday
        ),

        HelpTopic.THERAPY_FORM to ContextualHelpContent(
            topic = HelpTopic.THERAPY_FORM,
            moduleBadge = "Terapias",
            title = "Creación y configuración de terapia",
            purpose = "Define tipo de terapia, objetivos, datos del terapeuta o centro, días y horarios semanales, cantidad de sesiones y costos.",
            howToUse = "Completa la información general, añade datos del profesional o institución si aplican, agrega franjas semanales de horario y configura tarifa por sesión o global antes de guardar.",
            permissionsAndLimits = "Puedes crear especialidades personalizadas cuando la terapia no coincida con las predefinidas.",
            icon = MedIcons.Add
        ),

        HelpTopic.THERAPY_ARCHIVE_ACTION to ContextualHelpContent(
            topic = HelpTopic.THERAPY_ARCHIVE_ACTION,
            moduleBadge = "Acciones importantes",
            title = "¿Qué pasa al pausar, cancelar o archivar una terapia?",
            purpose = "Explica la diferencia entre cambiar el estado operativo de una terapia y archivarla.",
            howToUse = "Pausar detiene temporalmente la terapia conservando su progreso; Finalizar o Cancelar registra el cierre definitivo de la etapa; Archivar la retira de la vista activa.",
            permissionsAndLimits = "Solo usuarios autorizados para editar o eliminar terapias en esa familia (o su propietario personal) pueden archivarla.",
            warning = "El historial clínico de sesiones realizadas, notas y pagos registrados permanece protegido en reportes e historial; las terapias archivadas admiten restauración segura.",
            icon = MedIcons.Archive
        ),

        HelpTopic.CHAT_DIRECTORY to ContextualHelpContent(
            topic = HelpTopic.CHAT_DIRECTORY,
            moduleBadge = "Chats familiares",
            title = "Directorio de chats familiares",
            purpose = "Muestra todas las conversaciones independientes de las familias a las que perteneces.",
            howToUse = "Si perteneces a varias familias, elige aquí a qué chat grupal entrar. Usa el buscador o alterna vista lista/cuadrícula; cada tarjeta muestra integrantes conectados, contadores de no leídos, menciones @ pendientes y badges de estado.",
            steps = listOf(
                "Pulsa una familia para abrir su conversación independiente.",
                "Desde el menú de opciones de cada tarjeta (⋮) puedes archivar o desarchivar ese chat solo para tu usuario."
            ),
            permissionsAndLimits = "Por privacidad y diseño de MedFamily, NO existen conversaciones privadas 1 a 1 entre dos integrantes: toda comunicación se realiza dentro de los espacios autorizados de cada familia.",
            warning = "Archivar un chat aquí afecta únicamente tu vista personal y no elimina mensajes ni oculta el grupo a los demás familiares.",
            icon = MedIcons.Chat
        ),

        HelpTopic.CHAT_CONVERSATION to ContextualHelpContent(
            topic = HelpTopic.CHAT_CONVERSATION,
            moduleBadge = "Chats familiares",
            title = "Chat familiar en tiempo real",
            purpose = "Espacio privado del grupo familiar para mensajes de texto, encuestas, respuestas, reacciones, notas y enlaces multimedia.",
            howToUse = "Pulsa el indicador de «integrantes en línea» arriba para ver quién está conectado o ausente. Toca o mantén pulsado un mensaje para responder, reaccionar, reenviar, fijar, destacar, ver quién lo leyó o eliminar.",
            steps = listOf(
                "Usa el menú superior (⋮) para buscar mensajes, ver fijados, destacados, menciones @, galería multimedia, notas del chat, exportar o configurar horario.",
                "Usa «+» / adjuntar en la barra inferior para enviar enlaces HTTPS con vista previa, GIFs, stickers o videos, o el icono de encuesta para crear votaciones.",
                "Cuando te desplaces hacia arriba, aparecerá el botón flotante para regresar al último mensaje."
            ),
            permissionsAndLimits = "Si el administrador activó «Solo administradores», solo admins pueden enviar mensajes. Si el horario automático cerró el chat, los miembros solo pueden leer el historial (salvo envío diferido si está permitido).",
            icon = MedIcons.Chat
        ),

        HelpTopic.CHAT_DELETE_ACTION to ContextualHelpContent(
            topic = HelpTopic.CHAT_DELETE_ACTION,
            moduleBadge = "Acciones importantes",
            title = "«Eliminar para mí» vs «Eliminar para todos»",
            purpose = "Aclara la diferencia exacta entre ocultar un mensaje localmente y eliminarlo para todo el grupo familiar.",
            howToUse = "Mantén presionado el mensaje y elige «Eliminar para mí» si solo deseas limpiarlo de tu vista personal, o «Eliminar para todos» cuando corresponda retirarlo de la conversación grupal.",
            permissionsAndLimits = "«Eliminar para mí» está disponible para cualquier integrante de ese chat. «Eliminar para todos» está reservado al autor (cuando procede) o a administradores autorizados según la configuración del grupo.",
            warning = "«Eliminar para todos» sustituye el contenido del mensaje para todos los participantes del chat y registra la eliminación en el flujo grupal; no puede deshacerse una vez confirmado.",
            examples = listOf(
                ContextualHelpExample(
                    title = "¿Qué pasa si elijo «Eliminar para mí»?",
                    detail = "Los demás familiares seguirán viendo ese mensaje en el chat con normalidad; únicamente desaparece en tu cuenta."
                )
            ),
            icon = MedIcons.Delete
        ),

        HelpTopic.CHAT_PIN_STAR_ACTION to ContextualHelpContent(
            topic = HelpTopic.CHAT_PIN_STAR_ACTION,
            moduleBadge = "Acciones importantes",
            title = "Mensajes fijados vs mensajes destacados",
            purpose = "Explica cómo anclar mensajes importantes en el encabezado y cómo usar la colección de destacados.",
            howToUse = "Fijar coloca el mensaje en el banner superior del chat (puede ser «Fijo» hasta quitarlo manualmente o «Temporal» durante 1h, 12h, 24h, 3 días, 7 días o 30 días). Destacar guarda mensajes clave en la lista compartida de destacados para localizarlos rápido.",
            steps = listOf(
                "Al tocar un mensaje fijado en el banner o en la lista de fijados, el chat salta automáticamente hasta ese mensaje en la conversación.",
                "Cada fijado muestra quién lo fijó, cuándo lo hizo y cuánto tiempo le resta si es temporal."
            ),
            permissionsAndLimits = "Por defecto fijar/desfijar corresponde a administradores (o miembros si los admins habilitan «Fijar mensajes» o «Administrar destacados» en Ajustes del chat).",
            icon = MedIcons.Pin
        ),

        HelpTopic.CHAT_TEMP_AND_SCHEDULE to ContextualHelpContent(
            topic = HelpTopic.CHAT_TEMP_AND_SCHEDULE,
            moduleBadge = "Acciones importantes",
            title = "Chat temporal, apertura/cierre y programados",
            purpose = "Detalla cómo funcionan la expiración automática de mensajes, la franja horaria del chat y los envíos programados.",
            howToUse = "En chat temporal, los mensajes nuevos vencen automáticamente tras el plazo configurado (24 horas, 7 días o 30 días). En programación horaria, los admins definen hora de apertura, hora de cierre y días en que el chat abre o cierra automáticamente.",
            permissionsAndLimits = "Solo los administradores configuran el chat temporal, los horarios automáticos y los controles extraordinarios de apertura/cierre manual.",
            warning = "Cuando el chat está cerrado por horario automático, los mensajes nuevos de miembros quedan bloqueados (o diferidos hasta la apertura si esa política fue elegida). Los mensajes temporales no impiden capturas de pantalla ni copias externas antes de expirar.",
            icon = MedIcons.Timer
        ),

        HelpTopic.CHAT_MEDIA_LINKS to ContextualHelpContent(
            topic = HelpTopic.CHAT_MEDIA_LINKS,
            moduleBadge = "Chats familiares",
            title = "Multimedia y enlaces HTTPS en el chat",
            purpose = "Explica cómo se comparten imágenes, GIFs, stickers, videos y documentos sin consumir espacio de almacenamiento local del servidor.",
            howToUse = "Desde las pestañas GIFs, Stickers, Imágenes, Videos y HTTP (cada una con apartados Todos, Recientes y Favoritos) selecciona contenido en línea o pega un enlace HTTPS válido para generar vista previa automática antes de enviar.",
            permissionsAndLimits = "Por política de MedFamily, los adjuntos multimedia y documentos se comparten mediante enlaces HTTPS validados (no subida directa de archivos locales a Firebase Storage). Videos compatibles se reproducen internamente en el visor de la app.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Documentos en la nube",
                    detail = "Pega un enlace HTTPS de Google Drive, OneDrive, Dropbox o un PDF directo en la pestaña HTTP → Todos para validarlo con tarjeta de vista previa."
                )
            ),
            icon = MedIcons.Link
        ),

        HelpTopic.NOTES_BOARD to ContextualHelpContent(
            topic = HelpTopic.NOTES_BOARD,
            moduleBadge = "Sistema de notas y papelera",
            title = "Sistema unificado de notas",
            purpose = "Administra notas organizadas por grupos y colores en tres ámbitos: Tratamientos, Chats familiares y Notas generales privadas.",
            howToUse = "Crea notas con título, contenido, etiqueta de color, carpeta/grupo, recordatorio opcional y hasta 10 enlaces HTTPS adjuntos. Filtra, ordena o busca al instante desde la barra superior.",
            permissionsAndLimits = "Las «Notas generales» (personales) son SIEMPRE privadas de tu cuenta. Las notas de Tratamientos finalizados o Chats cerrados pasan automáticamente a solo lectura.",
            examples = listOf(
                ContextualHelpExample(
                    title = "Organización por grupos y colores",
                    detail = "Agrupa notas clínicas (por ejemplo «Consultas» o «Indicaciones») y usa colores distintos para priorizarlas."
                )
            ),
            icon = MedIcons.Notes
        ),

        HelpTopic.NOTE_PRIVACY_AND_REVISIONS to ContextualHelpContent(
            topic = HelpTopic.NOTE_PRIVACY_AND_REVISIONS,
            moduleBadge = "Acciones importantes",
            title = "Privacidad de notas e historial de versiones",
            purpose = "Explica exactamente quién puede ver cada nota y qué sucede al restaurar una revisión anterior.",
            howToUse = "Al crear o editar una nota dentro de un tratamiento o chat compartido, elige su visibilidad: «Solo yo (privada)», «Pública» o «Personalizada». Abre el detalle de cualquier nota modificada para consultar diferencias entre revisiones y restaurar una versión previa.",
            steps = listOf(
                "Solo yo: únicamente el creador puede leerla y editarla.",
                "Pública: visible para todos los participantes autorizados de ese tratamiento o chat familiar.",
                "Personalizada: visible exclusivamente para las personas que selecciones expresamente (además de ti)."
            ),
            permissionsAndLimits = "Si la nota pertenece a Notas generales o a un tratamiento individual no compartido, solo admite privacidad privada («Solo yo»).",
            warning = "«Restaurar revisión» recupera el título, texto y color de la versión elegida SIN borrar el historial: genera automáticamente una nueva revisión registrando quién restauró y desde qué versión.",
            icon = MedIcons.Lock
        ),

        HelpTopic.NOTE_EXPORT to ContextualHelpContent(
            topic = HelpTopic.NOTE_EXPORT,
            moduleBadge = "Sistema de notas y papelera",
            title = "Exportación de notas (PDF, TXT, JSON y ZIP)",
            purpose = "Permite respaldar o compartir una nota individual o grupos completos de notas.",
            howToUse = "Desde el menú de una nota exporta de forma individual en PDF, TXT o JSON. Desde la barra de acciones exporta uno o varios grupos completos empaquetados en un archivo ZIP respetando tus permisos.",
            permissionsAndLimits = "Al exportar un grupo en ZIP, las notas privadas o restringidas de otros usuarios a las que no tengas acceso autorizado se omiten automáticamente.",
            icon = MedIcons.FileDownload
        ),

        HelpTopic.TRASH_BIN to ContextualHelpContent(
            topic = HelpTopic.TRASH_BIN,
            moduleBadge = "Sistema de notas y papelera",
            title = "Papelera y recuperación",
            purpose = "Permite recuperar notas, grupos y tratamientos/terapias archivados eliminados temporalmente.",
            howToUse = "Filtra por tipo o busca por nombre. Pulsa «Restaurar» en cualquier elemento para devolverlo a su ubicación original conservando su contenido.",
            permissionsAndLimits = "Las notas y grupos eliminados permanecen en la papelera durante 30 días antes de su purga automática. Los tratamientos y terapias archivados permiten restauración segura protegiendo su historial clínico.",
            warning = "Una nota eliminada de un grupo que aún exista vuelve a su grupo; cuando se cumple el plazo de retención de 30 días, la purga automática retira notas y grupos vencidos.",
            icon = MedIcons.Delete
        ),

        HelpTopic.TRASH_PERMANENT_DELETE to ContextualHelpContent(
            topic = HelpTopic.TRASH_PERMANENT_DELETE,
            moduleBadge = "Acciones importantes",
            title = "¿Qué ocurre al eliminar definitivamente de la papelera?",
            purpose = "Advierte sobre las consecuencias irreversibles de eliminar elementos o vaciar la papelera manualmente.",
            howToUse = "Usa «Eliminar» en una tarjeta o «Vaciar papelera» en la barra superior únicamente cuando estés seguro de que no volverás a necesitar esas notas o grupos.",
            permissionsAndLimits = "Solo puedes eliminar definitivamente notas y grupos donde tengas permisos de purga. Los tratamientos y terapias archivados muestran «Historial clínico protegido» y no permiten borrado destructivo definitivo desde la papelera.",
            warning = "ACCIÓN IRREVERSIBLE: Las notas y grupos purgados manualmente de forma definitiva se eliminan permanentemente y no pueden recuperarse después.",
            icon = MedIcons.DeleteForever
        ),

        HelpTopic.FAMILY_GOVERNANCE to ContextualHelpContent(
            topic = HelpTopic.FAMILY_GOVERNANCE,
            moduleBadge = "Familia e invitaciones",
            title = "Grupos familiares, códigos e invitaciones",
            purpose = "Administra múltiples grupos familiares independientes con límite de integrantes, códigos únicos y enlaces de invitación.",
            howToUse = "Crea una familia o cambia entre las tuyas usando el selector superior. Comparte el código de 10 caracteres o el enlace generado para invitar familiares, aprueba solicitudes de ingreso o ajusta configuraciones y capacidad máxima.",
            steps = listOf(
                "Pulsa el botón superior de crear grupo o usa «Invitaciones y acceso» para generar o revocar códigos.",
                "Activa «Requerir aprobación» si quieres revisar manualmente cada ingreso antes de aceptarlo.",
                "Toca el acceso de administración avanzada para configurar permisos individuales."
            ),
            permissionsAndLimits = "El identificador público y el código de invitación nunca exponen el ID interno técnico. Solo administradores autorizados pueden crear o revocar invitaciones y aprobar solicitudes.",
            icon = MedIcons.Groups
        ),

        HelpTopic.FAMILY_PERMISSIONS_ADMIN to ContextualHelpContent(
            topic = HelpTopic.FAMILY_PERMISSIONS_ADMIN,
            moduleBadge = "Familia e invitaciones",
            title = "Administración avanzada y permisos por familia",
            purpose = "Permite asignar roles granulares e independientes por cada integrante en una familia específica.",
            howToUse = "Selecciona a un integrante de la lista para ver su rol actual (Administrador principal, Administrador designado, Operativo/Cuidador, Solo lectura o Personalizado), activar o desactivar permisos por módulo, suspender temporalmente su acceso o consultar su historial de acciones.",
            steps = listOf(
                "Toca un integrante para editar sus permisos granulares por módulo (Tratamientos, Terapias, Stock, Compras, Chat, Reportes, Familia).",
                "Usa «Designar como administrador» cuando necesites delegar gestión controlada.",
                "Utiliza «Suspender permisos» para pausar temporalmente las modificaciones de un miembro sin borrar su matriz guardada."
            ),
            permissionsAndLimits = "Los permisos son totalmente independientes por familia: puedes ser administrador en una familia y solo lectura en otra. Ningún usuario puede modificar sus propios privilegios ni alterar los del Creador/Administrador principal.",
            warning = "Al designar o modificar permisos, los cambios se guardan con registro en el historial de auditoría y obligan a confirmar antes de aplicar.",
            icon = MedIcons.Admin
        ),

        HelpTopic.FAMILY_LEAVE_ACTION to ContextualHelpContent(
            topic = HelpTopic.FAMILY_LEAVE_ACTION,
            moduleBadge = "Acciones importantes",
            title = "¿Qué pasa al abandonar una familia o transferir propiedad?",
            purpose = "Explica las consecuencias de salir de un grupo familiar y las reglas de protección para el propietario.",
            howToUse = "Cualquier integrante o administrador no propietario puede abandonar la familia desde su tarjeta. Si eres el propietario principal único y deseas salir, primero debes transferir la administración a otro miembro o eliminar la familia.",
            permissionsAndLimits = "El creador o propietario principal no puede perder accidentalmente el control ni dejar un grupo activo sin administrador responsable.",
            warning = "Al abandonar la familia perderás acceso inmediato a su chat familiar, inventarios compartidos, listas de compra y tratamientos vinculados a ese grupo. Eliminar la familia afecta a todo el grupo de forma permanente.",
            icon = MedIcons.Logout
        ),

        HelpTopic.JOIN_FAMILY to ContextualHelpContent(
            topic = HelpTopic.JOIN_FAMILY,
            moduleBadge = "Familia e invitaciones",
            title = "Unirse a una familia",
            purpose = "Incorpora tu cuenta a un grupo familiar mediante código de invitación o enlace recibido.",
            howToUse = "Pega el enlace completo o escribe el código de 10 caracteres para verificar al grupo antes de confirmar tu incorporación.",
            steps = listOf(
                "Pega el código o el mensaje completo recibido.",
                "Revisa la tarjeta de vista previa con el nombre de la familia, plazas disponibles y estado de la invitación.",
                "Pulsa «Unirse a la familia» o «Solicitar incorporación» si la familia requiere aprobación administrativa."
            ),
            permissionsAndLimits = "Si la invitación fue revocada, caducó o la familia alcanzó su límite máximo de integrantes, el ingreso no podrá completarse.",
            icon = MedIcons.QrCode
        ),

        HelpTopic.PATIENTS to ContextualHelpContent(
            topic = HelpTopic.PATIENTS,
            moduleBadge = "Pacientes y citas",
            title = "Gestión de pacientes",
            purpose = "Registra a los integrantes cuyo seguimiento médico, tratamientos, terapias y citas quieres organizar.",
            howToUse = "Pulsa «+» para agregar un paciente o toca uno existente para editar o revisar su información básica.",
            permissionsAndLimits = "La visibilidad, edición o eliminación de pacientes familiares está sujeta a tus permisos dentro del grupo.",
            warning = "Evita duplicar perfiles de un mismo paciente para mantener consolidados sus tratamientos, historial médico y terapias.",
            icon = MedIcons.Patients
        ),

        HelpTopic.APPOINTMENTS to ContextualHelpContent(
            topic = HelpTopic.APPOINTMENTS,
            moduleBadge = "Pacientes y citas",
            title = "Citas médicas y recordatorios",
            purpose = "Organiza consultas, estudios y revisiones con especialidad, doctor, clínica/ubicación, cuenta regresiva y estado.",
            howToUse = "Usa el buscador y los filtros (Próximas, Hoy, Pendientes, Completadas, Canceladas) para localizar citas. Toca el botón de exportar en PDF dentro de cada tarjeta cuando necesites un comprobante rápido.",
            steps = listOf(
                "Pulsa «+» para programar una cita indicando nombre, paciente, fecha y hora.",
                "Marca la cita como completada o cancélala cuando corresponda.",
                "Toca el icono de calendario en la parte superior para ver todas las citas junto a la agenda de terapias."
            ),
            permissionsAndLimits = "Solo usuarios autorizados para gestionar citas pueden modificar su estado o crear nuevas consultas familiares.",
            icon = MedIcons.Appointment
        ),

        HelpTopic.CALENDAR_CONSOLIDATED to ContextualHelpContent(
            topic = HelpTopic.CALENDAR_CONSOLIDATED,
            moduleBadge = "Pacientes y citas",
            title = "Agenda consolidada de terapias y citas",
            purpose = "Reúne en una sola vista diaria o semanal todas las sesiones programadas de las distintas terapias y citas médicas del paciente.",
            howToUse = "Navega entre fechas, filtra por paciente o terapia y consulta los horarios para detectar empalmes o abrir directamente la gestión de citas.",
            permissionsAndLimits = "Muestra exclusivamente las sesiones y citas autorizadas para tu usuario o grupos familiares.",
            icon = MedIcons.CalendarMonth
        ),

        HelpTopic.MEDICAL_DIRECTORY to ContextualHelpContent(
            topic = HelpTopic.MEDICAL_DIRECTORY,
            moduleBadge = "Directorio médico",
            title = "Directorio de médicos, farmacias y clínicas",
            purpose = "Guarda y comparte contactos verificados de doctores, farmacias y establecimientos de salud con acciones directas y exportación.",
            howToUse = "Alterna entre las pestañas Médicos, Farmacias y Clínicas/Hospitales. Toca los iconos de llamada, WhatsApp, Telegram, correo o ubicación en mapa directamente desde la tarjeta, o usa el modo selección para exportar.",
            steps = listOf(
                "Filtra por favoritos, especialidad o localidad.",
                "Usa la estrella para marcar contactos frecuentes.",
                "Pulsa el icono de descarga arriba para exportar el directorio en los formatos habilitados."
            ),
            permissionsAndLimits = "El acceso para crear, editar o exportar contactos compartidos respeta los permisos familiares y registra auditoría al exportar.",
            icon = MedIcons.Hospital
        ),

        HelpTopic.STOCK_INVENTORY to ContextualHelpContent(
            topic = HelpTopic.STOCK_INVENTORY,
            moduleBadge = "Inventario y compras",
            title = "Inventario (Stock) e historial de movimientos",
            purpose = "Centraliza el registro y control de existencias de medicamentos e insumos, su uso en múltiples tratamientos, alertas de agotamiento, filtros y auditoría automática.",
            howToUse = "Crea medicamentos directamente desde Stock eligiendo si serán personales o de una familia autorizada, y reutilízalos en uno o varios tratamientos sin duplicar existencias. Usa el buscador y el botón «Filtros» en la barra superior para combinar categoría, tratamiento asociado, disponibilidad y visibilidad.",
            steps = listOf(
                "Abre un medicamento para editar sus datos o consultar en solo lectura sus «Tratamientos asociados».",
                "Pulsa «Repuesto» para confirmar la reposición: el campo sugiere la cantidad real de reposición (unidades por presentación, última entrada o stock inicial legado; nunca el stock mínimo), permite editarla y solo suma existencias al confirmar.",
                "Envía medicamentos con stock bajo a Lista de compra con el icono del carrito o revisa cada Entrada, Salida y Eliminación en «Historial de movimientos»."
            ),
            permissionsAndLimits = "Las operaciones sobre inventarios familiares se validan según tus permisos. Por privacidad y seguridad, el ámbito (personal/familiar) solo puede modificarse cuando el medicamento permite cambios y no está bloqueado ni vinculado a tratamientos; todo cambio requiere confirmación.",
            warning = "El historial de movimientos se registra automáticamente ante cada operación real. Desvincular un medicamento de un tratamiento NO altera sus existencias en el inventario centralizado.",
            icon = MedIcons.Stock
        ),

        HelpTopic.SHOPPING_LIST to ContextualHelpContent(
            topic = HelpTopic.SHOPPING_LIST,
            moduleBadge = "Inventario y compras",
            title = "Lista de compra y reposición de medicamentos",
            purpose = "Organiza qué medicamentos o insumos faltan comprar, calcula reposición sugerida desde el inventario y confirma el ingreso al stock.",
            howToUse = "Agrega productos nuevos o vincúlalos con existencias reales de tu Stock para autocompletar datos y ver alertas de stock bajo. Cada artículo vinculado respeta siempre el ámbito real de su inventario propietario (personal o familiar).",
            steps = listOf(
                "Usa «Marcar comprado» / «Marcar pendiente» para llevar el control visual durante la compra.",
                "Cuando el medicamento esté físicamente disponible y vinculado a stock, pulsa «Recibir en stock» para sumar las unidades al inventario del mismo ámbito."
            ),
            permissionsAndLimits = "Las compras personales y familiares se mantienen separadas. Crear, editar, marcar comprados o recibir en inventario requiere permisos en la familia correspondiente; una compra familiar no puede modificar un inventario personal privado.",
            warning = "«Marcar comprado» NO suma existencias automáticamente al Stock; solo «Recibir en stock» actualiza la cantidad real del inventario y registra el movimiento de entrada (validando ámbito y evitando recepciones duplicadas).",
            icon = MedIcons.ShoppingCart
        ),

        HelpTopic.NOTIFICATIONS to ContextualHelpContent(
            topic = HelpTopic.NOTIFICATIONS,
            moduleBadge = "Notificaciones y reportes",
            title = "Centro de notificaciones",
            purpose = "Agrupa avisos de tomas pendientes, stock agotado/repuesto, citas médicas, terapias y actividad de grupos familiares.",
            howToUse = "Desliza o toca una notificación para ver su detalle completo, marcarla como leída o abrir directamente el tratamiento/módulo relacionado.",
            permissionsAndLimits = "Puedes personalizar desde Ajustes qué categorías de avisos (medicamentos, stock, citas, familia), sonido, vibración u horario silencioso deseas recibir.",
            icon = MedIcons.Notifications
        ),

        HelpTopic.REPORTS to ContextualHelpContent(
            topic = HelpTopic.REPORTS,
            moduleBadge = "Notificaciones y reportes",
            title = "Centro de reportes y exportación profesional",
            purpose = "Genera informes reales de cumplimiento y seguimiento en 7 modalidades de fecha, con exportación multiformato y programaciones automáticas.",
            howToUse = "En la pestaña «Generar» elige módulo, alcance (individual, paciente, familia o cuenta), modalidad temporal (Ahora, Diario, Semanal, Mensual, Anual, Personalizado o Histórico completo) y genera la vista previa antes de exportar o compartir.",
            steps = listOf(
                "Selecciona el período exacto en la pestaña Generar y pulsa «Generar reporte».",
                "Exporta el archivo en PDF, Excel, CSV, JSON, TXT o PNG, o envíalo por WhatsApp, Telegram o Compartir.",
                "En «Programación» automatiza entregas periódicas y en «Historial» revisa todos los reportes generados."
            ),
            permissionsAndLimits = "Cada reporte incluye paciente, tratamiento, fechas reales de inicio/fin y estado real. Si tu rol familiar solo permite visualización, los botones de exportación y programación estarán restringidos.",
            warning = "Al compartir un archivo exportado fuera de MedFamily por apps externas de mensajería o correo, la información clínica queda sujeta al destinatario elegido.",
            icon = MedIcons.Reports
        ),

        HelpTopic.MEDICAL_HISTORY to ContextualHelpContent(
            topic = HelpTopic.MEDICAL_HISTORY,
            moduleBadge = "Tratamientos",
            title = "Historial médico y exportaciones",
            purpose = "Consulta el registro histórico cronológico de administraciones, cumplimientos y evoluciones registradas.",
            howToUse = "Revisa las administraciones registradas con usuario responsable («ADMINISTRADO POR:»), fecha, hora real y observaciones; usa la barra superior para exportar el historial cuando esté habilitado.",
            permissionsAndLimits = "Conserva de forma íntegra los registros históricos sin permitir alteraciones retroactivas sin auditoría.",
            icon = MedIcons.History
        ),

        HelpTopic.SETTINGS_PRIVACY to ContextualHelpContent(
            topic = HelpTopic.SETTINGS_PRIVACY,
            moduleBadge = "Configuración y privacidad",
            title = "Ajustes generales, tema y privacidad",
            purpose = "Configura apariencia (tema Claro, Oscuro o Sistema), formato de hora (12h / 24h), notificaciones, presencia en línea y documentos legales.",
            howToUse = "Navega por las secciones agrupadas para personalizar alertas por categoría, ajustar tu visibilidad en chats («Mostrar mi estado en línea»), revisar el registro de auditoría o abrir la Guía de uso, Preguntas frecuentes y Créditos.",
            steps = listOf(
                "En Apariencia cambia entre Claro, Oscuro o Automático del sistema sin reiniciar la app.",
                "En Privacidad define quién puede ver tu estado En línea / Ausente y consulta el historial de auditoría.",
                "En Información y Ayuda accede en cualquier momento al Centro legal y atribuciones."
            ),
            permissionsAndLimits = "Las preferencias de tema, horario y sonidos se aplican en este dispositivo, mientras que la seguridad de cuenta y privacidad de perfil se sincronizan con tu cuenta.",
            icon = MedIcons.Settings
        ),

        HelpTopic.USER_PROFILE to ContextualHelpContent(
            topic = HelpTopic.USER_PROFILE,
            moduleBadge = "Configuración y privacidad",
            title = "Mi perfil, avatar y visibilidad familiar",
            purpose = "Administra tu nombre visible, fecha de nacimiento, fotografía o avatar ilustrativo y privacidad hacia integrantes de tus familias.",
            howToUse = "Toca «Cambiar avatar» para elegir iniciales automáticas, avatar de MedFamily o tu foto de Google. En «Privacidad del perfil» alterna entre «PERFIL PÚBLICO» y «PERFIL PRIVADO» y guarda tus cambios.",
            steps = listOf(
                "PERFIL PÚBLICO: tus familiares autorizados ven tu fotografía/avatar, @usuario, descripción personal y fecha de incorporación.",
                "PERFIL PRIVADO: oculta tu fotografía y detalles personales mostrando solo tu identificación mínima en grupos."
            ),
            permissionsAndLimits = "Tus medicamentos y tratamientos privados nunca se vuelven públicos al cambiar la privacidad del perfil.",
            icon = MedIcons.Profile
        )
    )

    fun resolve(context: Context, topic: HelpTopic): ContextualHelpContent {
        val ctx = AppLocaleManager.localizedContext(context)
        fun s(id: Int) = ctx.getString(id)
        return when (topic) {
            HelpTopic.HOME_DASHBOARD -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_home),
                title = s(R.string.help_home_dashboard_title),
                purpose = s(R.string.help_home_dashboard_purpose),
                howToUse = s(R.string.help_home_dashboard_how),
                steps = listOf(s(R.string.help_home_dashboard_step1), s(R.string.help_home_dashboard_step2), s(R.string.help_home_dashboard_step3)),
                permissionsAndLimits = s(R.string.help_home_dashboard_perm),
                warning = s(R.string.help_home_dashboard_warn),
                examples = listOf(ContextualHelpExample(s(R.string.help_home_dashboard_ex1_t), s(R.string.help_home_dashboard_ex1_d))),
                icon = MedIcons.Home
            )
            HelpTopic.NAVIGATION_DRAWER -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_home),
                title = s(R.string.help_navigation_drawer_title),
                purpose = s(R.string.help_navigation_drawer_purpose),
                howToUse = s(R.string.help_navigation_drawer_how),
                steps = listOf(s(R.string.help_navigation_drawer_step1), s(R.string.help_navigation_drawer_step2), s(R.string.help_navigation_drawer_step3)),
                permissionsAndLimits = s(R.string.help_navigation_drawer_perm),
                examples = listOf(ContextualHelpExample(s(R.string.help_navigation_drawer_ex1_t), s(R.string.help_navigation_drawer_ex1_d))),
                icon = MedIcons.Menu
            )
            HelpTopic.LOGIN -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_auth),
                title = s(R.string.help_login_title),
                purpose = s(R.string.help_login_purpose),
                howToUse = s(R.string.help_login_how),
                steps = listOf(s(R.string.help_login_step1), s(R.string.help_login_step2), s(R.string.help_login_step3)),
                permissionsAndLimits = s(R.string.help_login_perm),
                warning = s(R.string.help_login_warn),
                examples = listOf(ContextualHelpExample(s(R.string.help_login_ex1_t), s(R.string.help_login_ex1_d))),
                icon = MedIcons.Login
            )
            HelpTopic.REGISTER -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_auth),
                title = s(R.string.help_register_title),
                purpose = s(R.string.help_register_purpose),
                howToUse = s(R.string.help_register_how),
                steps = listOf(s(R.string.help_register_step1), s(R.string.help_register_step2), s(R.string.help_register_step3), s(R.string.help_register_step4)),
                permissionsAndLimits = s(R.string.help_register_perm),
                warning = s(R.string.help_register_warn),
                icon = MedIcons.PersonAdd
            )
            HelpTopic.EMAIL_VERIFICATION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_auth),
                title = s(R.string.help_email_verification_title),
                purpose = s(R.string.help_email_verification_purpose),
                howToUse = s(R.string.help_email_verification_how),
                steps = listOf(s(R.string.help_email_verification_step1), s(R.string.help_email_verification_step2), s(R.string.help_email_verification_step3)),
                permissionsAndLimits = s(R.string.help_email_verification_perm),
                warning = s(R.string.help_email_verification_warn),
                icon = MedIcons.Email
            )
            HelpTopic.ACCOUNT_SECURITY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_auth),
                title = s(R.string.help_account_security_title),
                purpose = s(R.string.help_account_security_purpose),
                howToUse = s(R.string.help_account_security_how),
                steps = listOf(s(R.string.help_account_security_step1), s(R.string.help_account_security_step2), s(R.string.help_account_security_step3)),
                permissionsAndLimits = s(R.string.help_account_security_perm),
                warning = s(R.string.help_account_security_warn),
                icon = MedIcons.Security
            )
            HelpTopic.TREATMENTS_LIST -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_treatments),
                title = s(R.string.help_treatments_list_title),
                purpose = s(R.string.help_treatments_list_purpose),
                howToUse = s(R.string.help_treatments_list_how),
                steps = listOf(s(R.string.help_treatments_list_step1), s(R.string.help_treatments_list_step2), s(R.string.help_treatments_list_step3)),
                permissionsAndLimits = s(R.string.help_treatments_list_perm),
                examples = listOf(ContextualHelpExample(s(R.string.help_treatments_list_ex1_t), s(R.string.help_treatments_list_ex1_d))),
                icon = MedIcons.Treatment
            )
            HelpTopic.TREATMENT_DETAIL -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_treatments),
                title = s(R.string.help_treatment_detail_title),
                purpose = s(R.string.help_treatment_detail_purpose),
                howToUse = s(R.string.help_treatment_detail_how),
                steps = listOf(s(R.string.help_treatment_detail_step1), s(R.string.help_treatment_detail_step2), s(R.string.help_treatment_detail_step3)),
                permissionsAndLimits = s(R.string.help_treatment_detail_perm),
                warning = s(R.string.help_treatment_detail_warn),
                examples = listOf(ContextualHelpExample(s(R.string.help_treatment_detail_ex1_t), s(R.string.help_treatment_detail_ex1_d))),
                icon = MedIcons.MedicalServices
            )
            HelpTopic.TREATMENT_FORM -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_treatments),
                title = s(R.string.help_treatment_form_title),
                purpose = s(R.string.help_treatment_form_purpose),
                howToUse = s(R.string.help_treatment_form_how),
                steps = listOf(s(R.string.help_treatment_form_step1), s(R.string.help_treatment_form_step2), s(R.string.help_treatment_form_step3)),
                permissionsAndLimits = s(R.string.help_treatment_form_perm),
                warning = s(R.string.help_treatment_form_warn),
                icon = MedIcons.Add
            )
            HelpTopic.TREATMENT_ARCHIVE_ACTION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_treatment_archive_action_title),
                purpose = s(R.string.help_treatment_archive_action_purpose),
                howToUse = s(R.string.help_treatment_archive_action_how),
                steps = listOf(s(R.string.help_treatment_archive_action_step1), s(R.string.help_treatment_archive_action_step2), s(R.string.help_treatment_archive_action_step3)),
                permissionsAndLimits = s(R.string.help_treatment_archive_action_perm),
                warning = s(R.string.help_treatment_archive_action_warn),
                icon = MedIcons.Archive
            )
            HelpTopic.REVERT_DOSE_ACTION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_revert_dose_action_title),
                purpose = s(R.string.help_revert_dose_action_purpose),
                howToUse = s(R.string.help_revert_dose_action_how),
                permissionsAndLimits = s(R.string.help_revert_dose_action_perm),
                warning = s(R.string.help_revert_dose_action_warn),
                icon = MedIcons.RestoreAction
            )
            HelpTopic.THERAPIES_LIST -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_therapies),
                title = s(R.string.help_therapies_list_title),
                purpose = s(R.string.help_therapies_list_purpose),
                howToUse = s(R.string.help_therapies_list_how),
                steps = listOf(s(R.string.help_therapies_list_step1), s(R.string.help_therapies_list_step2), s(R.string.help_therapies_list_step3)),
                permissionsAndLimits = s(R.string.help_therapies_list_perm),
                examples = listOf(ContextualHelpExample(s(R.string.help_therapies_list_ex1_t), s(R.string.help_therapies_list_ex1_d))),
                icon = MedIcons.Therapy
            )
            HelpTopic.THERAPY_DETAIL -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_therapies),
                title = s(R.string.help_therapy_detail_title),
                purpose = s(R.string.help_therapy_detail_purpose),
                howToUse = s(R.string.help_therapy_detail_how),
                steps = listOf(s(R.string.help_therapy_detail_step1), s(R.string.help_therapy_detail_step2), s(R.string.help_therapy_detail_step3)),
                permissionsAndLimits = s(R.string.help_therapy_detail_perm),
                icon = MedIcons.CalendarToday
            )
            HelpTopic.THERAPY_FORM -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_therapies),
                title = s(R.string.help_therapy_form_title),
                purpose = s(R.string.help_therapy_form_purpose),
                howToUse = s(R.string.help_therapy_form_how),
                permissionsAndLimits = s(R.string.help_therapy_form_perm),
                icon = MedIcons.Add
            )
            HelpTopic.THERAPY_ARCHIVE_ACTION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_therapy_archive_action_title),
                purpose = s(R.string.help_therapy_archive_action_purpose),
                howToUse = s(R.string.help_therapy_archive_action_how),
                permissionsAndLimits = s(R.string.help_therapy_archive_action_perm),
                warning = s(R.string.help_therapy_archive_action_warn),
                icon = MedIcons.Archive
            )
            HelpTopic.CHAT_DIRECTORY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_chat),
                title = s(R.string.help_chat_directory_title),
                purpose = s(R.string.help_chat_directory_purpose),
                howToUse = s(R.string.help_chat_directory_how),
                steps = listOf(s(R.string.help_chat_directory_step1), s(R.string.help_chat_directory_step2)),
                permissionsAndLimits = s(R.string.help_chat_directory_perm),
                warning = s(R.string.help_chat_directory_warn),
                icon = MedIcons.Chat
            )
            HelpTopic.CHAT_CONVERSATION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_chat),
                title = s(R.string.help_chat_conversation_title),
                purpose = s(R.string.help_chat_conversation_purpose),
                howToUse = s(R.string.help_chat_conversation_how),
                steps = listOf(s(R.string.help_chat_conversation_step1), s(R.string.help_chat_conversation_step2), s(R.string.help_chat_conversation_step3)),
                permissionsAndLimits = s(R.string.help_chat_conversation_perm),
                icon = MedIcons.Chat
            )
            HelpTopic.CHAT_DELETE_ACTION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_chat_delete_action_title),
                purpose = s(R.string.help_chat_delete_action_purpose),
                howToUse = s(R.string.help_chat_delete_action_how),
                permissionsAndLimits = s(R.string.help_chat_delete_action_perm),
                warning = s(R.string.help_chat_delete_action_warn),
                examples = listOf(ContextualHelpExample(s(R.string.help_chat_delete_action_ex1_t), s(R.string.help_chat_delete_action_ex1_d))),
                icon = MedIcons.Delete
            )
            HelpTopic.CHAT_PIN_STAR_ACTION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_chat_pin_star_action_title),
                purpose = s(R.string.help_chat_pin_star_action_purpose),
                howToUse = s(R.string.help_chat_pin_star_action_how),
                steps = listOf(s(R.string.help_chat_pin_star_action_step1), s(R.string.help_chat_pin_star_action_step2)),
                permissionsAndLimits = s(R.string.help_chat_pin_star_action_perm),
                icon = MedIcons.Pin
            )
            HelpTopic.CHAT_TEMP_AND_SCHEDULE -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_chat_temp_and_schedule_title),
                purpose = s(R.string.help_chat_temp_and_schedule_purpose),
                howToUse = s(R.string.help_chat_temp_and_schedule_how),
                permissionsAndLimits = s(R.string.help_chat_temp_and_schedule_perm),
                warning = s(R.string.help_chat_temp_and_schedule_warn),
                icon = MedIcons.Timer
            )
            HelpTopic.CHAT_MEDIA_LINKS -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_chat),
                title = s(R.string.help_chat_media_links_title),
                purpose = s(R.string.help_chat_media_links_purpose),
                howToUse = s(R.string.help_chat_media_links_how),
                permissionsAndLimits = s(R.string.help_chat_media_links_perm),
                examples = listOf(ContextualHelpExample(s(R.string.help_chat_media_links_ex1_t), s(R.string.help_chat_media_links_ex1_d))),
                icon = MedIcons.Link
            )
            HelpTopic.NOTES_BOARD -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_notes),
                title = s(R.string.help_notes_board_title),
                purpose = s(R.string.help_notes_board_purpose),
                howToUse = s(R.string.help_notes_board_how),
                permissionsAndLimits = s(R.string.help_notes_board_perm),
                examples = listOf(ContextualHelpExample(s(R.string.help_notes_board_ex1_t), s(R.string.help_notes_board_ex1_d))),
                icon = MedIcons.Notes
            )
            HelpTopic.NOTE_PRIVACY_AND_REVISIONS -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_note_privacy_and_revisions_title),
                purpose = s(R.string.help_note_privacy_and_revisions_purpose),
                howToUse = s(R.string.help_note_privacy_and_revisions_how),
                steps = listOf(s(R.string.help_note_privacy_and_revisions_step1), s(R.string.help_note_privacy_and_revisions_step2), s(R.string.help_note_privacy_and_revisions_step3)),
                permissionsAndLimits = s(R.string.help_note_privacy_and_revisions_perm),
                warning = s(R.string.help_note_privacy_and_revisions_warn),
                icon = MedIcons.Lock
            )
            HelpTopic.NOTE_EXPORT -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_notes),
                title = s(R.string.help_note_export_title),
                purpose = s(R.string.help_note_export_purpose),
                howToUse = s(R.string.help_note_export_how),
                permissionsAndLimits = s(R.string.help_note_export_perm),
                icon = MedIcons.FileDownload
            )
            HelpTopic.TRASH_BIN -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_notes),
                title = s(R.string.help_trash_bin_title),
                purpose = s(R.string.help_trash_bin_purpose),
                howToUse = s(R.string.help_trash_bin_how),
                permissionsAndLimits = s(R.string.help_trash_bin_perm),
                warning = s(R.string.help_trash_bin_warn),
                icon = MedIcons.Delete
            )
            HelpTopic.TRASH_PERMANENT_DELETE -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_trash_permanent_delete_title),
                purpose = s(R.string.help_trash_permanent_delete_purpose),
                howToUse = s(R.string.help_trash_permanent_delete_how),
                permissionsAndLimits = s(R.string.help_trash_permanent_delete_perm),
                warning = s(R.string.help_trash_permanent_delete_warn),
                icon = MedIcons.DeleteForever
            )
            HelpTopic.FAMILY_GOVERNANCE -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_family),
                title = s(R.string.help_family_governance_title),
                purpose = s(R.string.help_family_governance_purpose),
                howToUse = s(R.string.help_family_governance_how),
                steps = listOf(s(R.string.help_family_governance_step1), s(R.string.help_family_governance_step2), s(R.string.help_family_governance_step3)),
                permissionsAndLimits = s(R.string.help_family_governance_perm),
                icon = MedIcons.Groups
            )
            HelpTopic.FAMILY_PERMISSIONS_ADMIN -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_family),
                title = s(R.string.help_family_permissions_admin_title),
                purpose = s(R.string.help_family_permissions_admin_purpose),
                howToUse = s(R.string.help_family_permissions_admin_how),
                steps = listOf(s(R.string.help_family_permissions_admin_step1), s(R.string.help_family_permissions_admin_step2), s(R.string.help_family_permissions_admin_step3)),
                permissionsAndLimits = s(R.string.help_family_permissions_admin_perm),
                warning = s(R.string.help_family_permissions_admin_warn),
                icon = MedIcons.Admin
            )
            HelpTopic.FAMILY_LEAVE_ACTION -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_important),
                title = s(R.string.help_family_leave_action_title),
                purpose = s(R.string.help_family_leave_action_purpose),
                howToUse = s(R.string.help_family_leave_action_how),
                permissionsAndLimits = s(R.string.help_family_leave_action_perm),
                warning = s(R.string.help_family_leave_action_warn),
                icon = MedIcons.Logout
            )
            HelpTopic.JOIN_FAMILY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_family),
                title = s(R.string.help_join_family_title),
                purpose = s(R.string.help_join_family_purpose),
                howToUse = s(R.string.help_join_family_how),
                steps = listOf(s(R.string.help_join_family_step1), s(R.string.help_join_family_step2), s(R.string.help_join_family_step3)),
                permissionsAndLimits = s(R.string.help_join_family_perm),
                icon = MedIcons.QrCode
            )
            HelpTopic.PATIENTS -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_patients),
                title = s(R.string.help_patients_title),
                purpose = s(R.string.help_patients_purpose),
                howToUse = s(R.string.help_patients_how),
                permissionsAndLimits = s(R.string.help_patients_perm),
                warning = s(R.string.help_patients_warn),
                icon = MedIcons.Patients
            )
            HelpTopic.APPOINTMENTS -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_patients),
                title = s(R.string.help_appointments_title),
                purpose = s(R.string.help_appointments_purpose),
                howToUse = s(R.string.help_appointments_how),
                steps = listOf(s(R.string.help_appointments_step1), s(R.string.help_appointments_step2), s(R.string.help_appointments_step3)),
                permissionsAndLimits = s(R.string.help_appointments_perm),
                icon = MedIcons.Appointment
            )
            HelpTopic.CALENDAR_CONSOLIDATED -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_patients),
                title = s(R.string.help_calendar_consolidated_title),
                purpose = s(R.string.help_calendar_consolidated_purpose),
                howToUse = s(R.string.help_calendar_consolidated_how),
                permissionsAndLimits = s(R.string.help_calendar_consolidated_perm),
                icon = MedIcons.CalendarMonth
            )
            HelpTopic.MEDICAL_DIRECTORY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_directory),
                title = s(R.string.help_medical_directory_title),
                purpose = s(R.string.help_medical_directory_purpose),
                howToUse = s(R.string.help_medical_directory_how),
                steps = listOf(s(R.string.help_medical_directory_step1), s(R.string.help_medical_directory_step2), s(R.string.help_medical_directory_step3)),
                permissionsAndLimits = s(R.string.help_medical_directory_perm),
                icon = MedIcons.Hospital
            )
            HelpTopic.STOCK_INVENTORY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_inventory),
                title = s(R.string.help_stock_inventory_title),
                purpose = s(R.string.help_stock_inventory_purpose),
                howToUse = s(R.string.help_stock_inventory_how),
                steps = listOf(s(R.string.help_stock_inventory_step1), s(R.string.help_stock_inventory_step2), s(R.string.help_stock_inventory_step3)),
                permissionsAndLimits = s(R.string.help_stock_inventory_perm),
                warning = s(R.string.help_stock_inventory_warn),
                icon = MedIcons.Stock
            )
            HelpTopic.SHOPPING_LIST -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_inventory),
                title = s(R.string.help_shopping_list_title),
                purpose = s(R.string.help_shopping_list_purpose),
                howToUse = s(R.string.help_shopping_list_how),
                steps = listOf(s(R.string.help_shopping_list_step1), s(R.string.help_shopping_list_step2)),
                permissionsAndLimits = s(R.string.help_shopping_list_perm),
                warning = s(R.string.help_shopping_list_warn),
                icon = MedIcons.ShoppingCart
            )
            HelpTopic.NOTIFICATIONS -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_reports),
                title = s(R.string.help_notifications_title),
                purpose = s(R.string.help_notifications_purpose),
                howToUse = s(R.string.help_notifications_how),
                permissionsAndLimits = s(R.string.help_notifications_perm),
                icon = MedIcons.Notifications
            )
            HelpTopic.REPORTS -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_reports),
                title = s(R.string.help_reports_title),
                purpose = s(R.string.help_reports_purpose),
                howToUse = s(R.string.help_reports_how),
                steps = listOf(s(R.string.help_reports_step1), s(R.string.help_reports_step2), s(R.string.help_reports_step3)),
                permissionsAndLimits = s(R.string.help_reports_perm),
                warning = s(R.string.help_reports_warn),
                icon = MedIcons.Reports
            )
            HelpTopic.MEDICAL_HISTORY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_treatments),
                title = s(R.string.help_medical_history_title),
                purpose = s(R.string.help_medical_history_purpose),
                howToUse = s(R.string.help_medical_history_how),
                permissionsAndLimits = s(R.string.help_medical_history_perm),
                icon = MedIcons.History
            )
            HelpTopic.SETTINGS_PRIVACY -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_settings),
                title = s(R.string.help_settings_privacy_title),
                purpose = s(R.string.help_settings_privacy_purpose),
                howToUse = s(R.string.help_settings_privacy_how),
                steps = listOf(s(R.string.help_settings_privacy_step1), s(R.string.help_settings_privacy_step2), s(R.string.help_settings_privacy_step3)),
                permissionsAndLimits = s(R.string.help_settings_privacy_perm),
                icon = MedIcons.Settings
            )
            HelpTopic.USER_PROFILE -> ContextualHelpContent(
                topic = topic,
                moduleBadge = s(R.string.help_badge_settings),
                title = s(R.string.help_user_profile_title),
                purpose = s(R.string.help_user_profile_purpose),
                howToUse = s(R.string.help_user_profile_how),
                steps = listOf(s(R.string.help_user_profile_step1), s(R.string.help_user_profile_step2)),
                permissionsAndLimits = s(R.string.help_user_profile_perm),
                icon = MedIcons.Profile
            )
        }
    }

    fun resolve(topic: HelpTopic): ContextualHelpContent =
        entries[topic] ?: ContextualHelpContent(
            topic = topic,
            moduleBadge = "Ayuda MedFamily",
            title = "Ayuda contextual",
            purpose = "Orientación rápida sobre esta pantalla.",
            howToUse = "Consulta los controles disponibles en pantalla y toca «Entendido» para volver.",
            permissionsAndLimits = "Las acciones disponibles dependen de tu rol y permisos en cada grupo familiar.",
            icon = MedIcons.Help
        )

    fun allEntries(): Map<HelpTopic, ContextualHelpContent> = entries
}
