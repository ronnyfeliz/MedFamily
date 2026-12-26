package com.feliz.medfamilia.util

import android.content.Context

data class EmojiEntry(
    val unicode: String,
    val name: String,
    val keywords: String,
    val category: String
)

object ChatEmojiCatalog {

    val quickReactions = listOf("❤️", "👍", "😂", "🙏", "🎉", "🤗")

    val categories = listOf(
        "Recientes",
        "Favoritos",
        "Caras y emociones",
        "Personas y gestos",
        "Animales y naturaleza",
        "Comidas y bebidas",
        "Actividades y deportes",
        "Viajes y lugares",
        "Objetos",
        "Símbolos",
        "Banderas"
    )

    /**
     * Índice amplio en español para búsqueda por nombre o palabra clave,
     * además de soporte de recientes y favoritos. La exploración completa del
     * estándar Unicode Emoji (incluyendo tonos de piel y secuencias compuestas
     * ZWJ) se sirve mediante AndroidX `EmojiPickerView`.
     */
    val allEmojis = listOf(
        // Caras y emociones
        EmojiEntry("😀", "Sonrisa grande", "feliz alegria sonrisa contento", "Caras y emociones"),
        EmojiEntry("😃", "Sonrisa abierta", "feliz alegre emocion", "Caras y emociones"),
        EmojiEntry("😄", "Muy feliz", "risa contento alegre", "Caras y emociones"),
        EmojiEntry("😁", "Dientes sonrisa", "orgulloso feliz radiante", "Caras y emociones"),
        EmojiEntry("😆", "Carcajada", "risa divertido gracioso", "Caras y emociones"),
        EmojiEntry("😅", "Alivio risa", "sudor nervioso uf", "Caras y emociones"),
        EmojiEntry("🤣", "Risa suelo", "carcajada gracioso jajaja", "Caras y emociones"),
        EmojiEntry("😂", "Lágrimas de risa", "risa gracioso ja", "Caras y emociones"),
        EmojiEntry("🙂", "Sonrisa ligera", "bien tranquilo amable", "Caras y emociones"),
        EmojiEntry("😉", "Guiño", "broma complicidad ojo", "Caras y emociones"),
        EmojiEntry("😊", "Sonrisa amable", "feliz contento rubor", "Caras y emociones"),
        EmojiEntry("😇", "Angelito", "bueno inocente bendicion", "Caras y emociones"),
        EmojiEntry("🥰", "Con amor", "corazon amor carino familia", "Caras y emociones"),
        EmojiEntry("😍", "Encantado", "amor ojos corazon enamorado", "Caras y emociones"),
        EmojiEntry("🤩", "Asombrado", "estrellas emocion genial", "Caras y emociones"),
        EmojiEntry("😘", "Beso corazón", "amor carino beso", "Caras y emociones"),
        EmojiEntry("😚", "Beso tierno", "beso carino afecto", "Caras y emociones"),
        EmojiEntry("😋", "Sabroso", "delicioso comida rico", "Caras y emociones"),
        EmojiEntry("😛", "Lengua", "broma juego divertido", "Caras y emociones"),
        EmojiEntry("😜", "Guiño lengua", "broma loco divertido", "Caras y emociones"),
        EmojiEntry("🤪", "Divertido", "chistoso broma loco", "Caras y emociones"),
        EmojiEntry("🤗", "Abrazo", "abrazo apoyo carino saludo", "Caras y emociones"),
        EmojiEntry("🫣", "Asomándose", "timido pena susto", "Caras y emociones"),
        EmojiEntry("🤫", "Silencio", "callado secreto shh", "Caras y emociones"),
        EmojiEntry("🤔", "Pensando", "duda reflexion idea", "Caras y emociones"),
        EmojiEntry("🫡", "Saludo firme", "entendido respeto listo", "Caras y emociones"),
        EmojiEntry("😐", "Neutral", "serio normal igual", "Caras y emociones"),
        EmojiEntry("😌", "Alivio", "calma alivio paz descanso", "Caras y emociones"),
        EmojiEntry("😔", "Pensativo triste", "triste desanimo bajon", "Caras y emociones"),
        EmojiEntry("😪", "Sueño", "cansado dormir bostezo", "Caras y emociones"),
        EmojiEntry("😴", "Dormido", "descanso dormir sueno noche", "Caras y emociones"),
        EmojiEntry("😷", "Mascarilla", "enfermo salud medico proteccion", "Caras y emociones"),
        EmojiEntry("🤒", "Fiebre", "enfermo termometro fiebre temperatura", "Caras y emociones"),
        EmojiEntry("🤕", "Vendado", "recuperacion golpe herida dolor", "Caras y emociones"),
        EmojiEntry("🤢", "Náusea", "mareo malestar estomago", "Caras y emociones"),
        EmojiEntry("🤮", "Vómito", "malestar enfermo estomago", "Caras y emociones"),
        EmojiEntry("🤧", "Resfriado", "gripe alergia estornudo panuelo", "Caras y emociones"),
        EmojiEntry("🥵", "Calor", "calor sofoco fiebre verano", "Caras y emociones"),
        EmojiEntry("🥶", "Frío", "frio hielo invierno", "Caras y emociones"),
        EmojiEntry("😵", "Mareado", "mareo vertigo cansado", "Caras y emociones"),
        EmojiEntry("🤯", "Sorprendido", "increible mente explotada", "Caras y emociones"),
        EmojiEntry("🥳", "Fiesta", "cumpleanos celebracion gorro", "Caras y emociones"),
        EmojiEntry("😎", "Genial", "lentes sol tranquilo cool", "Caras y emociones"),
        EmojiEntry("🤓", "Estudioso", "lentes leer aprender", "Caras y emociones"),
        EmojiEntry("😕", "Confundido", "duda preocupado raro", "Caras y emociones"),
        EmojiEntry("😟", "Preocupado", "inquieto ansiedad alerta", "Caras y emociones"),
        EmojiEntry("😮", "Sorpresa", "boca abierta oh asombro", "Caras y emociones"),
        EmojiEntry("😳", "Sonrojado", "pena sorpresa verguenza", "Caras y emociones"),
        EmojiEntry("🥺", "Tierno", "por favor ojitos emocion", "Caras y emociones"),
        EmojiEntry("🥹", "Emocionado", "ternura lagrima feliz orgullo", "Caras y emociones"),
        EmojiEntry("😢", "Llorando", "triste lagrima dolor", "Caras y emociones"),
        EmojiEntry("😭", "Llanto", "muy triste lagrimas", "Caras y emociones"),
        EmojiEntry("😱", "Susto", "miedo alarma panico", "Caras y emociones"),
        EmojiEntry("😤", "Esfuerzo", "molesto firme resoplo", "Caras y emociones"),
        EmojiEntry("😡", "Enojado", "rabia molestia rojo", "Caras y emociones"),
        EmojiEntry("😴", "Descanso profundo", "zzz dormir sueno", "Caras y emociones"),
        EmojiEntry("❤️", "Corazón rojo", "amor salud vida familia", "Caras y emociones"),
        EmojiEntry("🧡", "Corazón naranja", "calidez amistad energia", "Caras y emociones"),
        EmojiEntry("💛", "Corazón amarillo", "alegria sol amistad", "Caras y emociones"),
        EmojiEntry("💚", "Corazón verde", "salud bienestar esperanza", "Caras y emociones"),
        EmojiEntry("💙", "Corazón azul", "cuidado paz medfamily calma", "Caras y emociones"),
        EmojiEntry("💜", "Corazón morado", "carino respeto apoyo", "Caras y emociones"),
        EmojiEntry("🤍", "Corazón blanco", "paz pureza serenidad", "Caras y emociones"),
        EmojiEntry("💗", "Corazón creciente", "amor latido afecto", "Caras y emociones"),
        EmojiEntry("💖", "Corazón brillante", "amor especial estrella", "Caras y emociones"),
        EmojiEntry("💞", "Corazones girando", "amor union pareja familia", "Caras y emociones"),
        EmojiEntry("🫶", "Manos corazón", "amor familia cuidado gratitud", "Caras y emociones"),

        // Personas y gestos
        EmojiEntry("👋", "Saludo mano", "hola adios saludar", "Personas y gestos"),
        EmojiEntry("🤚", "Mano levantada", "saludo alto presente", "Personas y gestos"),
        EmojiEntry("👌", "Perfecto", "ok excelente bien listo", "Personas y gestos"),
        EmojiEntry("✌️", "Paz", "victoria dos bien", "Personas y gestos"),
        EmojiEntry("🤞", "Dedos cruzados", "suerte deseo ojala", "Personas y gestos"),
        EmojiEntry("🤙", "Llamar", "telefono contacto gesto", "Personas y gestos"),
        EmojiEntry("👍", "Me gusta", "ok bien perfecto aprobado", "Personas y gestos"),
        EmojiEntry("👎", "No me gusta", "mal desacuerdo", "Personas y gestos"),
        EmojiEntry("👏", "Aplauso", "bravo felicidades logro", "Personas y gestos"),
        EmojiEntry("🙌", "Manos arriba", "celebrar alegria bravo gracias", "Personas y gestos"),
        EmojiEntry("👐", "Manos abiertas", "recibir abrazo apertura", "Personas y gestos"),
        EmojiEntry("🤲", "Palmas juntas arriba", "ofrecer cuidado peticion", "Personas y gestos"),
        EmojiEntry("🤝", "Apretón de manos", "acuerdo trato equipo apoyo", "Personas y gestos"),
        EmojiEntry("🙏", "Gracias", "oracion gracias favor bendicion", "Personas y gestos"),
        EmojiEntry("💪", "Fuerza", "animo fuerte energia musculo", "Personas y gestos"),
        EmojiEntry("✍️", "Escribiendo", "nota firmar receta escribir", "Personas y gestos"),
        EmojiEntry("👀", "Ojos", "ver mirar atento revisar", "Personas y gestos"),
        EmojiEntry("👶", "Bebé", "hijo nino familia recien nacido", "Personas y gestos"),
        EmojiEntry("🧒", "Niño", "hijo familia joven", "Personas y gestos"),
        EmojiEntry("👦", "Chico", "hijo hermano nino", "Personas y gestos"),
        EmojiEntry("👧", "Chica", "hija hermana nina", "Personas y gestos"),
        EmojiEntry("👩", "Mujer", "mama tia hermana persona", "Personas y gestos"),
        EmojiEntry("👨", "Hombre", "papa tio hermano persona", "Personas y gestos"),
        EmojiEntry("👵", "Abuela", "mayor adulto familia abuelita", "Personas y gestos"),
        EmojiEntry("👴", "Abuelo", "mayor adulto familia abuelito", "Personas y gestos"),
        EmojiEntry("👩‍⚕️", "Doctora", "medico salud hospital enfermera", "Personas y gestos"),
        EmojiEntry("👨‍⚕️", "Doctor", "medico salud hospital enfermero", "Personas y gestos"),
        EmojiEntry("👨‍👩‍👧‍👦", "Familia", "hogar familia padres hijos juntos", "Personas y gestos"),
        EmojiEntry("👨‍👩‍👦", "Familia con hijo", "hogar padres hijo juntos", "Personas y gestos"),
        EmojiEntry("👨‍👩‍👧", "Familia con hija", "hogar padres hija juntos", "Personas y gestos"),
        EmojiEntry("🤰", "Embarazo", "bebe mama futura familia", "Personas y gestos"),
        EmojiEntry("🧑‍🦼", "Silla de ruedas", "movilidad cuidado accesibilidad", "Personas y gestos"),
        EmojiEntry("🫂", "Personas abrazándose", "abrazo apoyo consuelo familia", "Personas y gestos"),
        EmojiEntry("🚶", "Caminando", "paseo ejercicio salud", "Personas y gestos"),
        EmojiEntry("🏃", "Corriendo", "ejercicio deporte correr", "Personas y gestos"),
        EmojiEntry("🧘", "Meditando", "calma yoga respiracion paz", "Personas y gestos"),

        // Animales y naturaleza
        EmojiEntry("🐶", "Perro", "mascota perrito cachorro animal", "Animales y naturaleza"),
        EmojiEntry("🐱", "Gato", "mascota gatito felino animal", "Animales y naturaleza"),
        EmojiEntry("🐰", "Conejo", "mascota tierno animal", "Animales y naturaleza"),
        EmojiEntry("🐦", "Pájaro", "ave naturaleza canto", "Animales y naturaleza"),
        EmojiEntry("🐠", "Pez", "acuario mar animal", "Animales y naturaleza"),
        EmojiEntry("🦋", "Mariposa", "naturaleza cambio belleza", "Animales y naturaleza"),
        EmojiEntry("🐢", "Tortuga", "calma animal lento", "Animales y naturaleza"),
        EmojiEntry("🐾", "Huellas", "mascota perro gato patitas", "Animales y naturaleza"),
        EmojiEntry("🌹", "Rosa", "flor amor detalle", "Animales y naturaleza"),
        EmojiEntry("🌸", "Flor cerezo", "primavera flor rosa", "Animales y naturaleza"),
        EmojiEntry("🌺", "Flor hibisco", "flor tropical naturaleza", "Animales y naturaleza"),
        EmojiEntry("🌻", "Girasol", "sol alegria flor", "Animales y naturaleza"),
        EmojiEntry("🌷", "Tulipán", "flor primavera regalo", "Animales y naturaleza"),
        EmojiEntry("💐", "Ramo de flores", "animo recuperate pronto regalo", "Animales y naturaleza"),
        EmojiEntry("🌿", "Hoja verde", "naturaleza herbal calma salud", "Animales y naturaleza"),
        EmojiEntry("🍀", "Trébol", "suerte verde esperanza", "Animales y naturaleza"),
        EmojiEntry("🌳", "Árbol", "naturaleza sombra vida familia", "Animales y naturaleza"),
        EmojiEntry("☀️", "Sol", "buenos dias calor dia luz", "Animales y naturaleza"),
        EmojiEntry("🌤️", "Sol y nube", "clima dia agradable", "Animales y naturaleza"),
        EmojiEntry("🌧️", "Lluvia", "clima agua nubes", "Animales y naturaleza"),
        EmojiEntry("🌈", "Arcoíris", "esperanza bienestar alegria calma", "Animales y naturaleza"),
        EmojiEntry("🌙", "Luna", "buenas noches descanso sueno", "Animales y naturaleza"),
        EmojiEntry("⭐", "Estrella", "destacado brillo genial", "Animales y naturaleza"),
        EmojiEntry("🌟", "Estrella brillante", "excelente importante especial", "Animales y naturaleza"),
        EmojiEntry("✨", "Destellos", "especial brillo limpio", "Animales y naturaleza"),
        EmojiEntry("🔥", "Fuego", "energia animo genial", "Animales y naturaleza"),
        EmojiEntry("💧", "Gota de agua", "agua hidratacion tomar beber", "Animales y naturaleza"),
        EmojiEntry("🌊", "Ola", "mar playa calma agua", "Animales y naturaleza"),

        // Comidas y bebidas
        EmojiEntry("🍎", "Manzana roja", "fruta saludable nutricion comida", "Comidas y bebidas"),
        EmojiEntry("🍌", "Banano", "fruta potasio energia", "Comidas y bebidas"),
        EmojiEntry("🍊", "Naranja", "fruta vitamina c citrico", "Comidas y bebidas"),
        EmojiEntry("🍋", "Limón", "citrico vitamina agua te", "Comidas y bebidas"),
        EmojiEntry("🍓", "Fresa", "fruta dulce saludable", "Comidas y bebidas"),
        EmojiEntry("🍇", "Uvas", "fruta merienda saludable", "Comidas y bebidas"),
        EmojiEntry("🥑", "Aguacate", "saludable grasa buena comida", "Comidas y bebidas"),
        EmojiEntry("🥦", "Brócoli", "verdura saludable dieta", "Comidas y bebidas"),
        EmojiEntry("🥕", "Zanahoria", "verdura vista saludable", "Comidas y bebidas"),
        EmojiEntry("🥗", "Ensalada", "comida sana nutricion dieta", "Comidas y bebidas"),
        EmojiEntry("🥣", "Sopa o avena", "caldo desayuno cena suave", "Comidas y bebidas"),
        EmojiEntry("🍲", "Comida casera", "sopa olla almuerzo familia", "Comidas y bebidas"),
        EmojiEntry("🍞", "Pan", "desayuno comida tostada", "Comidas y bebidas"),
        EmojiEntry("🥚", "Huevo", "proteina desayuno saludable", "Comidas y bebidas"),
        EmojiEntry("🥛", "Leche", "vaso calcio bebida desayuno", "Comidas y bebidas"),
        EmojiEntry("🍵", "Té caliente", "infusion calma garganta descanso", "Comidas y bebidas"),
        EmojiEntry("☕", "Café", "manana bebida desayuno energia", "Comidas y bebidas"),
        EmojiEntry("🧃", "Jugo", "bebida fruta hidratacion", "Comidas y bebidas"),
        EmojiEntry("🥤", "Vaso bebida", "agua jugo hidratacion", "Comidas y bebidas"),
        EmojiEntry("🎂", "Pastel", "cumpleanos fiesta celebracion", "Comidas y bebidas"),
        EmojiEntry("🍕", "Pizza", "cena comida compartir familia", "Comidas y bebidas"),
        EmojiEntry("🍯", "Miel", "dulce garganta natural remedio", "Comidas y bebidas"),

        // Actividades y deportes
        EmojiEntry("🎉", "Celebración", "fiesta logro completado confeti", "Actividades y deportes"),
        EmojiEntry("🎊", "Confeti", "fiesta sorpresa celebracion", "Actividades y deportes"),
        EmojiEntry("🎁", "Regalo", "sorpresa cumpleanos detalle", "Actividades y deportes"),
        EmojiEntry("🎈", "Globo", "fiesta celebracion cumpleanos", "Actividades y deportes"),
        EmojiEntry("🏆", "Trofeo", "meta lograda exito premio", "Actividades y deportes"),
        EmojiEntry("🥇", "Medalla oro", "primero logro exito", "Actividades y deportes"),
        EmojiEntry("⚽", "Fútbol", "deporte balon partido", "Actividades y deportes"),
        EmojiEntry("🏀", "Baloncesto", "deporte balon juego", "Actividades y deportes"),
        EmojiEntry("🏊", "Natación", "ejercicio agua piscina salud", "Actividades y deportes"),
        EmojiEntry("🚴", "Ciclismo", "bicicleta ejercicio deporte", "Actividades y deportes"),
        EmojiEntry("🎵", "Nota musical", "musica cancion relax", "Actividades y deportes"),
        EmojiEntry("🎶", "Música", "cancion alegria fiesta", "Actividades y deportes"),
        EmojiEntry("🎮", "Videojuegos", "juego diversion tiempo libre", "Actividades y deportes"),
        EmojiEntry("🎨", "Arte", "pintura creativo terapia", "Actividades y deportes"),
        EmojiEntry("🧩", "Rompecabezas", "mente juego memoria", "Actividades y deportes"),

        // Viajes y lugares
        EmojiEntry("🏠", "Hogar", "casa familia vivir", "Viajes y lugares"),
        EmojiEntry("🏡", "Casa con jardín", "hogar familia campo", "Viajes y lugares"),
        EmojiEntry("🏥", "Hospital", "clinica centro medico salud emergencia", "Viajes y lugares"),
        EmojiEntry("🏨", "Edificio atención", "centro alojamiento descanso", "Viajes y lugares"),
        EmojiEntry("🏫", "Escuela", "colegio clase estudio", "Viajes y lugares"),
        EmojiEntry("🏢", "Oficina", "trabajo edificio ciudad", "Viajes y lugares"),
        EmojiEntry("🛒", "Supermercado", "farmacia lista compra", "Viajes y lugares"),
        EmojiEntry("🚗", "Auto", "carro viaje transporte cita", "Viajes y lugares"),
        EmojiEntry("🚑", "Ambulancia", "emergencia hospital urgencia", "Viajes y lugares"),
        EmojiEntry("🚌", "Autobús", "transporte viaje ruta", "Viajes y lugares"),
        EmojiEntry("✈️", "Avión", "viaje vacaciones vuelo", "Viajes y lugares"),
        EmojiEntry("🏖️", "Playa", "vacaciones descanso mar sol", "Viajes y lugares"),
        EmojiEntry("⛰️", "Montaña", "naturaleza paisaje paseo", "Viajes y lugares"),
        EmojiEntry("🗺️", "Mapa", "ubicacion direccion lugar", "Viajes y lugares"),

        // Objetos
        EmojiEntry("💊", "Medicamento", "pastilla medicina dosis toma capsula", "Objetos"),
        EmojiEntry("🩺", "Estetoscopio", "doctor consulta medico cita", "Objetos"),
        EmojiEntry("💉", "Inyección", "vacuna tratamiento dosis jeringa", "Objetos"),
        EmojiEntry("🩹", "Curita", "cuidado herida recuperacion venda", "Objetos"),
        EmojiEntry("🌡️", "Termómetro", "temperatura fiebre salud", "Objetos"),
        EmojiEntry("🧬", "Análisis", "laboratorio estudio genetica adn", "Objetos"),
        EmojiEntry("🩻", "Radiografía", "estudio medico rayos x", "Objetos"),
        EmojiEntry("🦽", "Silla de ruedas", "apoyo movilidad paciente", "Objetos"),
        EmojiEntry("🩼", "Muleta", "apoyo recuperacion caminar", "Objetos"),
        EmojiEntry("🧴", "Crema o frasco", "locion gel pomada medicamento", "Objetos"),
        EmojiEntry("📅", "Calendario", "fecha cita agenda recordatorio", "Objetos"),
        EmojiEntry("⏰", "Alarma", "hora recordatorio puntual reloj", "Objetos"),
        EmojiEntry("⏳", "Tiempo espera", "paciencia reloj arena", "Objetos"),
        EmojiEntry("📌", "Chincheta", "fijar destacado importante aviso", "Objetos"),
        EmojiEntry("📝", "Nota", "lista nota indicacion escribir", "Objetos"),
        EmojiEntry("📋", "Lista médica", "receta reporte historial", "Objetos"),
        EmojiEntry("📊", "Reporte", "estadistica grafica encuesta resultado", "Objetos"),
        EmojiEntry("📁", "Carpeta", "archivo documento historial", "Objetos"),
        EmojiEntry("📞", "Teléfono", "llamar contacto emergencia", "Objetos"),
        EmojiEntry("📱", "Celular", "mensaje app telefono", "Objetos"),
        EmojiEntry("💻", "Computadora", "laptop trabajo consulta", "Objetos"),
        EmojiEntry("🔑", "Llave", "acceso seguridad casa", "Objetos"),
        EmojiEntry("💡", "Idea", "consejo luz tip recordar", "Objetos"),
        EmojiEntry("🔔", "Campana", "notificacion aviso alerta", "Objetos"),
        EmojiEntry("🔕", "Silencio", "sin sonido silenciar", "Objetos"),
        EmojiEntry("📚", "Libros", "estudio leer receta guia", "Objetos"),
        EmojiEntry("🛏️", "Cama", "descanso dormir reposo", "Objetos"),
        EmojiEntry("🧼", "Jabón", "higiene lavar manos salud", "Objetos"),

        // Símbolos
        EmojiEntry("✅", "Completado", "listo hecho confirmado ok verde", "Símbolos"),
        EmojiEntry("☑️", "Verificado", "seleccionado listo check", "Símbolos"),
        EmojiEntry("✔️", "Correcto", "si bien listo aprobado", "Símbolos"),
        EmojiEntry("❌", "Cancelar", "no error mal rojo", "Símbolos"),
        EmojiEntry("⚠️", "Advertencia", "alerta atencion cuidado urgente", "Símbolos"),
        EmojiEntry("🚨", "Urgencia", "emergencia alerta sirena", "Símbolos"),
        EmojiEntry("ℹ️", "Información", "info detalle ayuda", "Símbolos"),
        EmojiEntry("❓", "Pregunta", "duda ayuda interrogacion", "Símbolos"),
        EmojiEntry("❗", "Importante", "atencion exclamacion aviso", "Símbolos"),
        EmojiEntry("💯", "Cien por ciento", "perfecto completo excelente", "Símbolos"),
        EmojiEntry("🔁", "Repetir", "frecuencia diario rutina", "Símbolos"),
        EmojiEntry("➕", "Agregar", "mas nuevo sumar", "Símbolos"),
        EmojiEntry("➖", "Restar", "menos quitar bajar", "Símbolos"),
        EmojiEntry("♻️", "Reciclar", "renovar sostenible limpio", "Símbolos"),
        EmojiEntry("🔒", "Privado", "candado seguro protegido", "Símbolos"),
        EmojiEntry("🔓", "Abierto", "desbloqueado acceso", "Símbolos"),
        EmojiEntry("🆘", "SOS", "ayuda emergencia auxilio", "Símbolos"),
        EmojiEntry("💬", "Mensaje", "chat hablar conversacion", "Símbolos"),

        // Banderas
        EmojiEntry("🇩🇴", "República Dominicana", "bandera pais rd dominicana", "Banderas"),
        EmojiEntry("🇺🇸", "Estados Unidos", "bandera pais usa eeuu", "Banderas"),
        EmojiEntry("🇲🇽", "México", "bandera pais mexico", "Banderas"),
        EmojiEntry("🇪🇸", "España", "bandera pais espana", "Banderas"),
        EmojiEntry("🇨🇴", "Colombia", "bandera pais colombia", "Banderas"),
        EmojiEntry("🇦🇷", "Argentina", "bandera pais argentina", "Banderas"),
        EmojiEntry("🇨🇱", "Chile", "bandera pais chile", "Banderas"),
        EmojiEntry("🇵🇪", "Perú", "bandera pais peru", "Banderas"),
        EmojiEntry("🇻🇪", "Venezuela", "bandera pais venezuela", "Banderas"),
        EmojiEntry("🇵🇷", "Puerto Rico", "bandera pais puerto rico", "Banderas"),
        EmojiEntry("🇨🇺", "Cuba", "bandera pais cuba", "Banderas"),
        EmojiEntry("🇪🇨", "Ecuador", "bandera pais ecuador", "Banderas"),
        EmojiEntry("🇬🇹", "Guatemala", "bandera pais guatemala", "Banderas"),
        EmojiEntry("🇵🇦", "Panamá", "bandera pais panama", "Banderas"),
        EmojiEntry("🇨🇷", "Costa Rica", "bandera pais costa rica", "Banderas"),
        EmojiEntry("🇧🇷", "Brasil", "bandera pais brasil", "Banderas"),
        EmojiEntry("🇨🇦", "Canadá", "bandera pais canada", "Banderas"),
        EmojiEntry("🇫🇷", "Francia", "bandera pais francia", "Banderas"),
        EmojiEntry("🇮🇹", "Italia", "bandera pais italia", "Banderas"),
        EmojiEntry("🇩🇪", "Alemania", "bandera pais alemania", "Banderas"),
        EmojiEntry("🏳️", "Bandera blanca", "bandera paz tregua", "Banderas"),
        EmojiEntry("🏁", "Bandera meta", "bandera carrera logro final", "Banderas")
    ).distinctBy { it.unicode }

    private const val KEY_RECENTS = "chat_emoji_recents"
    private const val KEY_FAVORITES = "chat_emoji_favorites"

    fun search(query: String, category: String, recents: List<String>, favorites: List<String>): List<EmojiEntry> {
        val q = query.trim().lowercase()
        val base = when (category) {
            "Recientes" -> recents.map { u -> allEmojis.firstOrNull { it.unicode == u } ?: EmojiEntry(u, u, "", "Recientes") }
            "Favoritos" -> favorites.map { u -> allEmojis.firstOrNull { it.unicode == u } ?: EmojiEntry(u, u, "", "Favoritos") }
            else -> allEmojis.filter { it.category == category }
        }
        val pool = if (q.isBlank()) base else allEmojis
        if (q.isBlank()) return pool
        return pool.filter {
            it.name.lowercase().contains(q) || it.keywords.lowercase().contains(q) || it.unicode.contains(q)
        }.distinctBy { it.unicode }
    }

    fun getRecents(context: Context): List<String> {
        val prefs = context.getSharedPreferences("medfamilia_prefs", Context.MODE_PRIVATE)
        return prefs.getString(KEY_RECENTS, null)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: listOf("❤️", "👍", "🙏", "💊", "🩺", "😊")
    }

    fun recordRecent(context: Context, emoji: String) {
        val current = getRecents(context).toMutableList()
        current.remove(emoji)
        current.add(0, emoji)
        val prefs = context.getSharedPreferences("medfamilia_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_RECENTS, current.take(36).joinToString(",")).apply()
    }

    fun getFavorites(context: Context): List<String> {
        val prefs = context.getSharedPreferences("medfamilia_prefs", Context.MODE_PRIVATE)
        return prefs.getString(KEY_FAVORITES, null)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: listOf("❤️", "👍", "💊", "🩺", "🎉")
    }

    fun toggleFavorite(context: Context, emoji: String): List<String> {
        val current = getFavorites(context).toMutableList()
        if (emoji in current) current.remove(emoji) else current.add(0, emoji)
        val prefs = context.getSharedPreferences("medfamilia_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FAVORITES, current.take(48).joinToString(",")).apply()
        return current
    }
}
