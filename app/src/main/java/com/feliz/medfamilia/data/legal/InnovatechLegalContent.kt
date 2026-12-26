package com.feliz.medfamilia.data.legal

/**
 * Contenido legal oficial e institucional de INNOVATECH, obtenido fielmente de:
 * - https://innovatech1801.netlify.app/legal/
 * - https://innovatech1801.netlify.app/legal/terminos
 * - https://innovatech1801.netlify.app/legal/privacidad
 * - https://innovatech1801.netlify.app/legal/aviso-legal
 * - https://innovatech1801.netlify.app/legal/cookies
 * - https://innovatech1801.netlify.app/legal/reembolsos
 * - https://innovatech1801.netlify.app/legal/propiedad-intelectual
 * - https://innovatech1801.netlify.app/legal/seguridad
 * - https://innovatech1801.netlify.app/business-license/
 *
 * Última actualización verificada en las fuentes oficiales: 28 de noviembre de 2026.
 * No sustituye asesoría jurídica.
 */
enum class LegalDocumentId(val routeKey: String) {
    TERMINOS("terminos"),
    PRIVACIDAD("privacidad"),
    AVISO_LEGAL("aviso_legal"),
    COOKIES("cookies"),
    REEMBOLSOS("reembolsos"),
    PROPIEDAD_INTELECTUAL("propiedad_intelectual"),
    SEGURIDAD("seguridad"),
    BUSINESS_LICENSE("business_license");

    companion object {
        fun fromRouteKey(raw: String?): LegalDocumentId? {
            val clean = raw?.trim().orEmpty().replace("-", "_")
            return entries.firstOrNull { it.routeKey.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true) }
        }
    }
}

sealed interface LegalBlock {
    data class Paragraph(val text: String) : LegalBlock
    data class Bullets(val items: List<String>) : LegalBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : LegalBlock
    data class Callout(val title: String, val text: String, val isWarning: Boolean = false) : LegalBlock
}

data class LegalSection(
    val id: String,
    val title: String,
    val blocks: List<LegalBlock>
)

data class LegalDocumentLink(
    val label: String,
    val route: String
)

data class LegalDocumentData(
    val id: LegalDocumentId,
    val title: String,
    val subtitle: String,
    val lastUpdated: String,
    val categoryLabel: String,
    val noticeBanner: String,
    val sections: List<LegalSection>,
    val relatedLinks: List<LegalDocumentLink>,
    val footerNotice: String = "Documentos informativos. No constituyen asesoría jurídica."
)

object InnovatechLegalContent {

    const val COMMERCIAL_NAME = "INNOVATECH"
    const val ACTIVITY = "Desarrollo de software, aplicaciones y plataformas digitales; soporte técnico, diseño web, marketing digital y tutorías"
    const val LEGAL_ENTITY = "No aplica: INNOVATECH opera de forma informal como persona física (nombre comercial)."
    const val REGISTRY = "No aplica: negocio informal sin RNC ni registro mercantil constituido."
    const val LOCATION = "Baní, Peravia, República Dominicana"
    const val CONTACT_EMAIL = "innovatech.1801@gmail.com"
    const val CONTACT_WHATSAPP = "18097560288"
    const val OFFICIAL_SITE = "innovatech1801.netlify.app"
    const val LAST_UPDATED = "28 de noviembre de 2026"
    const val COPYRIGHT = "© 2026 INNOVATECH. Baní, Peravia, República Dominicana"

    private const val UPDATE_NOTE =
        "Documento con información confirmada por INNOVATECH. Si una condición comercial o técnica cambia, se actualizará este centro legal con la nueva fecha."

    fun get(id: LegalDocumentId): LegalDocumentData = when (id) {
        LegalDocumentId.TERMINOS -> terminos
        LegalDocumentId.PRIVACIDAD -> privacidad
        LegalDocumentId.AVISO_LEGAL -> avisoLegal
        LegalDocumentId.COOKIES -> cookies
        LegalDocumentId.REEMBOLSOS -> reembolsos
        LegalDocumentId.PROPIEDAD_INTELECTUAL -> propiedadIntelectual
        LegalDocumentId.SEGURIDAD -> seguridad
        LegalDocumentId.BUSINESS_LICENSE -> businessLicense
    }

    val terminos = LegalDocumentData(
        id = LegalDocumentId.TERMINOS,
        title = "Términos y condiciones generales",
        subtitle = "Condiciones generales de uso de los servicios, plataformas y productos de INNOVATECH.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "aceptacion",
                title = "Aceptación de los términos",
                blocks = listOf(
                    LegalBlock.Paragraph("Al utilizar los sitios web, productos, plataformas o servicios de INNOVATECH, aceptas estas condiciones generales. Si no estás de acuerdo, debes dejar de utilizarlos."),
                    LegalBlock.Paragraph("Cuando un servicio tenga condiciones particulares, contrato, propuesta comercial o términos de una tienda, esos documentos se aplicarán además de estas condiciones generales.")
                )
            ),
            LegalSection(
                id = "servicios",
                title = "Servicios ofrecidos",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH ofrece soluciones tecnológicas, desarrollo de software y aplicaciones, plataformas digitales, soporte técnico, diseño web, marketing digital y tutorías. La disponibilidad y características de cada servicio se describen en los canales oficiales del negocio.")
                )
            ),
            LegalSection(
                id = "cuentas",
                title = "Cuentas y accesos",
                blocks = listOf(
                    LegalBlock.Paragraph("Si un servicio requiere cuenta, la persona responsable debe mantener sus credenciales seguras y es responsable de la actividad realizada desde su cuenta."),
                    LegalBlock.Paragraph("INNOVATECH puede suspender o limitar accesos ante usos no autorizados, incumplimientos de estas condiciones o riesgos de seguridad, conforme a la normativa aplicable.")
                )
            ),
            LegalSection(
                id = "contenido",
                title = "Contenido aportado por el usuario",
                blocks = listOf(
                    LegalBlock.Paragraph("La persona conserva la titularidad del contenido que introduce en los servicios. Otorga a INNOVATECH únicamente los permisos técnicos necesarios para almacenarlo, mostrarlo y prestar el servicio solicitado."),
                    LegalBlock.Paragraph("INNOVATECH no utiliza el contenido del usuario para mejoras, analítica ni entrenamiento de modelos de inteligencia artificial.")
                )
            ),
            LegalSection(
                id = "pagos",
                title = "Pagos, facturación y condiciones comerciales",
                blocks = listOf(
                    LegalBlock.Paragraph("Cuando un servicio tenga un costo, las condiciones de precio, forma de pago y facturación se indicarán en la propuesta, factura o canal de contratación correspondiente."),
                    LegalBlock.Paragraph("El momento del cobro, sea adelanto o pago total, se define en la propuesta o contrato; no hay una regla general."),
                    LegalBlock.Paragraph("Las solicitudes de cancelación o reembolso se rigen por la política de reembolsos y cancelaciones y por las condiciones específicas del servicio contratado."),
                    LegalBlock.Paragraph("Los pagos se realizan mediante transferencia bancaria. La moneda de cobro es el peso dominicano (DOP); los requisitos fiscales y las condiciones concretas se indican en la propuesta, el contrato o el comprobante correspondiente; no se procesan pagos online.")
                )
            ),
            LegalSection(
                id = "propiedad",
                title = "Propiedad intelectual",
                blocks = listOf(
                    LegalBlock.Paragraph("Los derechos sobre marcas, logotipos, software, diseños, textos y demás materiales de INNOVATECH pertenecen al negocio o a sus licenciantes. Consulta la sección «Propiedad intelectual» para más detalles.")
                )
            ),
            LegalSection(
                id = "limitaciones",
                title = "Limitaciones del servicio",
                blocks = listOf(
                    LegalBlock.Paragraph("Los servicios se ofrecen «tal cual» y según disponibilidad. INNOVATECH no garantiza resultados específicos ni funcionamiento ininterrumpido."),
                    LegalBlock.Callout(
                        title = "Aviso profesional",
                        text = "Los productos de gestión, educación o tecnología no sustituyen consejo profesional médico, legal, fiscal o de seguridad cuando este sea necesario.",
                        isWarning = true
                    )
                )
            ),
            LegalSection(
                id = "terceros",
                title = "Servicios de terceros y enlaces",
                blocks = listOf(
                    LegalBlock.Paragraph("Algunos servicios dependen de proveedores externos o enlazan sitios de terceros. INNOVATECH no controla sus contenidos ni sus políticas, y no se responsabiliza por daños derivados de su uso.")
                )
            ),
            LegalSection(
                id = "responsabilidad",
                title = "Responsabilidad",
                blocks = listOf(
                    LegalBlock.Paragraph("En la medida permitida por la ley, INNOVATECH no responde por daños indirectos, pérdida de información o lucro cesante derivados del uso de sus servicios. Nada de lo aquí indicado limita derechos irrenunciables conforme a la ley aplicable.")
                )
            ),
            LegalSection(
                id = "modificaciones",
                title = "Modificaciones de estas condiciones",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH puede actualizar estas condiciones generales. La versión vigente será la publicada en el centro legal con su fecha de actualización. El uso continuado de los servicios implica la aceptación de la versión vigente.")
                )
            ),
            LegalSection(
                id = "ley",
                title = "Ley aplicable y contacto",
                blocks = listOf(
                    LegalBlock.Paragraph("Estas condiciones se rigen por la legislación de República Dominicana, sin perjuicio de los derechos que correspondan según el lugar de residencia del usuario."),
                    LegalBlock.Paragraph("Consultas: $CONTACT_EMAIL · Contacto y soporte.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Política de privacidad corporativa", "legal_doc/privacidad"),
            LegalDocumentLink("Reembolsos y cancelaciones", "legal_doc/reembolsos"),
            LegalDocumentLink("Propiedad intelectual", "legal_doc/propiedad_intelectual"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val privacidad = LegalDocumentData(
        id = LegalDocumentId.PRIVACIDAD,
        title = "Política de privacidad corporativa",
        subtitle = "Cómo INNOVATECH trata los datos personales en el marco de sus actividades y servicios.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "responsable",
                title = "Responsable del tratamiento",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH es el nombre comercial con el que este negocio desarrolla aplicaciones, software, plataformas y servicios digitales, además de ofrecer soporte técnico, diseño web, marketing digital y tutorías."),
                    LegalBlock.Paragraph("A los efectos de esta política, el responsable del tratamiento es INNOVATECH. INNOVATECH opera de forma informal como persona física bajo ese nombre comercial, por lo que no aplica razón social, registro mercantil/RNC ni domicilio fiscal constituido."),
                    LegalBlock.Paragraph("Localidad indicada en el sitio web: $LOCATION. Correo de contacto: $CONTACT_EMAIL. WhatsApp: $CONTACT_WHATSAPP."),
                    LegalBlock.Paragraph("La condición de responsable o encargado del tratamiento puede variar según el servicio y la relación con cada cliente.")
                )
            ),
            LegalSection(
                id = "ambito",
                title = "Ámbito de esta política",
                blocks = listOf(
                    LegalBlock.Paragraph("Esta política corporativa se aplica a los sitios web de INNOVATECH, a sus canales de atención y, con carácter general, a los productos, plataformas y servicios digitales que desarrolla o comercializa."),
                    LegalBlock.Paragraph("INNOVATECH no declara que todos sus productos recopilen los mismos datos ni que tengan idénticas prácticas de privacidad. Cuando un servicio tenga diferencias importantes en el tratamiento de información, se publicará un aviso complementario o una política específica que prevalecerá sobre esta para ese servicio."),
                    LegalBlock.Paragraph("Actualmente no se han publicado avisos específicos para servicios concretos; cualquier diferencia relevante se documentará en un aviso complementario.")
                )
            ),
            LegalSection(
                id = "datos",
                title = "Datos personales que puede recopilar",
                blocks = listOf(
                    LegalBlock.Paragraph("Los datos tratados dependen del servicio utilizado, de la información que la persona decida proporcionar y de la configuración de cada herramienta. INNOVATECH procura limitarse a lo necesario para las finalidades descritas."),
                    LegalBlock.Table(
                        headers = listOf("Categoría", "Ejemplos", "Origen y alcance"),
                        rows = listOf(
                            listOf("Identificación y contacto", "Nombre, correo electrónico, teléfono.", "Formularios de contacto y comunicación directa."),
                            listOf("Datos de clientes o negocios", "Nombre del negocio, datos de facturación o identificación fiscal que la persona proporcione.", "Servicios contratados y documentación comercial."),
                            listOf("Contenido introducido por el usuario", "Textos, listas, notas, archivos, imágenes o capturas según la herramienta utilizada.", "Uso de productos y plataformas de INNOVATECH."),
                            listOf("Datos técnicos y de uso", "Dirección IP, navegador, sistema operativo, idioma, registros de errores.", "Navegación web y funcionamiento técnico. No se usan cookies ni herramientas de analítica propia."),
                            listOf("Pagos y facturación", "Datos necesarios para emitir comprobantes o gestionar cobros.", "Servicios de pago. Los cobros se realizan por transferencia bancaria y los comprobantes los emite INNOVATECH directamente; no hay proveedor de pagos online."),
                            listOf("Consultas y soporte", "Mensajes, historial de incidencias y datos de contacto.", "Atención al cliente y soporte técnico."),
                            listOf("Preferencias y cookies", "Tema visual, idioma y ajustes almacenados en el navegador o dispositivo.", "Sitios web y aplicaciones."),
                            listOf("Datos sensibles", "Información de salud, credenciales o cualquier otro dato especialmente protegido.", "Solo si la persona los introduce voluntariamente. No se solicitan datos sensibles para los servicios ofrecidos.")
                        )
                    ),
                    LegalBlock.Paragraph("Los servicios no se dirigen a menores y no se recopilan datos de menores de forma consciente.")
                )
            ),
            LegalSection(
                id = "finalidades",
                title = "Finalidades del tratamiento",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH utiliza los datos personales para:"),
                    LegalBlock.Bullets(
                        listOf(
                            "Prestar, configurar y mantener los servicios, productos y plataformas solicitados.",
                            "Crear y administrar cuentas o accesos, cuando existan.",
                            "Responder consultas, brindar soporte técnico y dar seguimiento a incidencias.",
                            "Emitir facturas, gestionar cobros y cumplir obligaciones comerciales y fiscales.",
                            "Mejorar la usabilidad, la seguridad y el funcionamiento de los servicios.",
                            "Enviar comunicaciones relacionadas con el servicio, si corresponde.",
                            "Cumplir obligaciones legales y defender derechos ante reclamaciones."
                        )
                    ),
                    LegalBlock.Paragraph("INNOVATECH no realiza publicidad dirigida, recomendaciones automatizadas ni entrenamiento de modelos con datos de los usuarios.")
                )
            ),
            LegalSection(
                id = "bases",
                title = "Bases legales del tratamiento",
                blocks = listOf(
                    LegalBlock.Paragraph("Según el servicio, la jurisdicción y la naturaleza del dato, el tratamiento puede apoyarse en una o varias de las siguientes bases, cuando resulten aplicables:"),
                    LegalBlock.Table(
                        headers = listOf("Base legal", "Uso orientativo", "Uso por INNOVATECH"),
                        rows = listOf(
                            listOf("Consentimiento", "Comunicaciones opcionales, cookies no esenciales o tratamiento de datos sensibles.", "Aplica cuando la persona otorga su consentimiento para una finalidad concreta."),
                            listOf("Ejecución de un contrato o solicitud de medidas previas", "Prestación de servicios contratados y gestión de cuentas.", "Aplica para la prestación de los servicios solicitados."),
                            listOf("Interés legítimo", "Seguridad, prevención de abusos y mejoras técnicas.", "Aplica para seguridad, prevención de abusos y mejoras técnicas."),
                            listOf("Cumplimiento de obligaciones legales", "Facturación, registros fiscales y requerimientos de autoridades.", "Aplica conforme a las obligaciones comerciales y fiscales correspondientes.")
                        )
                    ),
                    LegalBlock.Paragraph("Cuando el tratamiento dependa del consentimiento, la persona puede retirarlo sin afectar la legalidad del tratamiento previo. Puede retirarse escribiendo a $CONTACT_EMAIL.")
                )
            ),
            LegalSection(
                id = "almacenamiento",
                title = "Almacenamiento y conservación",
                blocks = listOf(
                    LegalBlock.Paragraph("La información se guarda en los entornos técnicos que utilice INNOVATECH para cada servicio. El sitio web se aloja en Netlify y las aplicaciones y proyectos utilizan Firebase para base de datos y autenticación; el resto de la información se mantiene en los entornos propios de cada servicio."),
                    LegalBlock.Paragraph("Los datos se conservan mientras dure el servicio contratado y durante un año adicional para seguimiento, facturación y obligaciones comerciales, salvo que se solicite su eliminación antes o que exista un plazo legal superior de conservación."),
                    LegalBlock.Paragraph("Las copias de seguridad se conservan bajo el mismo criterio y se eliminan cuando dejan de ser necesarias para esos fines.")
                )
            ),
            LegalSection(
                id = "seguridad",
                title = "Protección y seguridad de la información",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH aplica medidas de seguridad razonables y proporcionales al tipo de información tratada, entre ellas control de accesos, comunicación cifrada cuando corresponde y copias de seguridad."),
                    LegalBlock.Paragraph("Ningún entorno es absolutamente seguro. Las medidas concretas pueden variar según el servicio y se resumen en la sección «Seguridad y protección de datos».")
                )
            ),
            LegalSection(
                id = "terceros",
                title = "Compartición con terceros y proveedores de servicios",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH no vende datos personales. Puede compartir información con proveedores que apoyan sus actividades, siempre en la medida necesaria y sujeto a sus propias políticas."),
                    LegalBlock.Paragraph("Entre los servicios externos verificables en el sitio web de INNOVATECH se encuentran:"),
                    LegalBlock.Table(
                        headers = listOf("Servicio", "Función observada", "Consideraciones"),
                        rows = listOf(
                            listOf("Formspree", "Recepción de mensajes del formulario de contacto.", "Los datos enviados por la persona se entregan solo al correo de INNOVATECH; no se almacenan en Firebase."),
                            listOf("Google Fonts", "Carga de tipografías del sitio.", "Puede recibir dirección IP y cabeceras del navegador."),
                            listOf("cdnjs / Cloudflare", "Carga de biblioteca de iconos.", "Puede recibir dirección IP y cabeceras del navegador."),
                            listOf("YouTube / Google", "Reproducción de videos incrustados en el sitio.", "Puede recibir información técnica de la reproducción."),
                            listOf("WhatsApp", "Canal de contacto activo.", "El uso se rige por la política del proveedor."),
                            listOf("Netlify", "Alojamiento del sitio web.", "Se rige por la política del proveedor."),
                            listOf("Firebase (Google)", "Base de datos y autenticación de aplicaciones y proyectos.", "Sin Analytics ni Crashlytics; se rige por la política del proveedor."),
                            listOf("Facebook Marketplace", "Canal externo de venta de productos.", "La operación se rige por la política de la plataforma."),
                            listOf("Transferencias bancarias", "Cobros en pesos dominicanos (DOP) y comprobantes emitidos por INNOVATECH; sin pasarela de pago online.", "Los datos bancarios se gestionan entre el cliente y su banco.")
                        )
                    ),
                    LegalBlock.Paragraph("La lista anterior puede no ser exhaustiva. Esta lista puede ampliarse a medida que se incorporen nuevos servicios.")
                )
            ),
            LegalSection(
                id = "transferencias",
                title = "Transferencias internacionales",
                blocks = listOf(
                    LegalBlock.Paragraph("Algunos proveedores procesan información principalmente en Estados Unidos, fuera de República Dominicana. En esos casos se aplican las garantías previstas en la normativa aplicable y en las políticas de dichos proveedores."),
                    LegalBlock.Paragraph("Los países y garantías concretos pueden variar según el proveedor y se rigen por sus políticas publicadas.")
                )
            ),
            LegalSection(
                id = "derechos",
                title = "Derechos de las personas",
                blocks = listOf(
                    LegalBlock.Paragraph("De acuerdo con la legislación aplicable en cada jurisdicción, las personas pueden solicitar: acceso a sus datos, corrección, eliminación, limitación del tratamiento, portabilidad, oposición al tratamiento y retirada del consentimiento cuando este sea la base del tratamiento."),
                    LegalBlock.Paragraph("También pueden presentar una reclamación ante la autoridad de protección de datos o de consumidores competente. En República Dominicana, las reclamaciones de consumo pueden presentarse ante Pro Consumidor; en materia de protección de datos, la autoridad competente dependerá del país de residencia de la persona y del lugar donde se prestó el servicio.")
                )
            ),
            LegalSection(
                id = "solicitud",
                title = "Cómo solicitar acceso, modificación o eliminación",
                blocks = listOf(
                    LegalBlock.Bullets(
                        listOf(
                            "Enviar un correo a $CONTACT_EMAIL indicando el derecho que se desea ejercer.",
                            "Aportar los datos de contacto asociados al servicio y, si es posible, la referencia del producto o de la consulta.",
                            "INNOVATECH podrá solicitar información adicional para verificar la identidad de la persona.",
                            "Una vez verificada la solicitud, se dará respuesta en el plazo legal aplicable y se informará sobre las medidas adoptadas."
                        )
                    ),
                    LegalBlock.Paragraph("No es necesario iniciar sesión para realizar la solicitud. Si la información se encuentra en un dispositivo del usuario, INNOVATECH podrá orientar sobre cómo eliminarla localmente.")
                )
            ),
            LegalSection(
                id = "menores",
                title = "Datos de menores",
                blocks = listOf(
                    LegalBlock.Paragraph("Los servicios de INNOVATECH no están dirigidos a menores de 18 años. No se recopilan datos de menores de forma consciente sin la autorización de su padre, madre o tutor legal."),
                    LegalBlock.Paragraph("Si consideras que un menor ha proporcionado información personal, escríbenos a $CONTACT_EMAIL para retirarla.")
                )
            ),
            LegalSection(
                id = "cambios",
                title = "Cambios en esta política",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH puede actualizar este documento para reflejar cambios en sus servicios, proveedores o marco legal. La fecha de última actualización se muestra al inicio de la página."),
                    LegalBlock.Paragraph("Cuando un cambio sea relevante, se publicará un aviso en el centro legal. La fecha de actualización de este documento sirve como referencia para los usuarios.")
                )
            ),
            LegalSection(
                id = "contacto",
                title = "Contacto para asuntos de privacidad",
                blocks = listOf(
                    LegalBlock.Bullets(
                        listOf(
                            "Correo: $CONTACT_EMAIL",
                            "WhatsApp: $CONTACT_WHATSAPP",
                            "Ubicación indicada en el sitio: $LOCATION."
                        )
                    )
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Seguridad y protección de datos", "legal_doc/seguridad"),
            LegalDocumentLink("Política de cookies", "legal_doc/cookies"),
            LegalDocumentLink("Términos y condiciones generales", "legal_doc/terminos"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val avisoLegal = LegalDocumentData(
        id = LegalDocumentId.AVISO_LEGAL,
        title = "Aviso legal",
        subtitle = "Titular del negocio, responsabilidades y aspectos legales de la presencia digital de INNOVATECH.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "titular",
                title = "Titular de la presencia digital",
                blocks = listOf(
                    LegalBlock.Paragraph("Los sitios web y canales digitales de INNOVATECH son operados por INNOVATECH, nombre comercial del negocio desarrollador de aplicaciones, plataformas, software y servicios digitales."),
                    LegalBlock.Bullets(
                        listOf(
                            "Razón social o entidad jurídica: No aplica: operación informal como persona física.",
                            "Número de registro / RNC: No aplica: sin RNC ni registro mercantil constituido.",
                            "Domicilio o dirección fiscal: No aplica: sin dirección fiscal formal declarada.",
                            "Localidad indicada en el sitio: $LOCATION.",
                            "Correo: $CONTACT_EMAIL",
                            "WhatsApp: $CONTACT_WHATSAPP"
                        )
                    )
                )
            ),
            LegalSection(
                id = "actividad",
                title = "Actividad",
                blocks = listOf(
                    LegalBlock.Paragraph("Actividad declarada: $ACTIVITY.")
                )
            ),
            LegalSection(
                id = "contenidos",
                title = "Responsabilidad sobre los contenidos",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH procura que la información publicada en sus canales oficiales sea precisa y esté actualizada, pero no garantiza que sea exhaustiva o aplicable a cada caso particular."),
                    LegalBlock.Callout(
                        title = "Aviso informativo",
                        text = "Los contenidos de carácter informativo no constituyen asesoría profesional. Para decisiones médicas, legales, fiscales o de seguridad, consulta con un profesional competente.",
                        isWarning = true
                    )
                )
            ),
            LegalSection(
                id = "propiedad",
                title = "Propiedad intelectual",
                blocks = listOf(
                    LegalBlock.Paragraph("Marcas, logotipos, diseños, software, textos, imágenes y otros materiales publicados por INNOVATECH están protegidos por la normativa de propiedad intelectual aplicable. Consulta la sección «Propiedad intelectual».")
                )
            ),
            LegalSection(
                id = "enlaces",
                title = "Enlaces a terceros",
                blocks = listOf(
                    LegalBlock.Paragraph("Los sitios de INNOVATECH pueden incluir enlaces o contenidos incrustados de terceros. INNOVATECH no se hace responsable del contenido, disponibilidad o prácticas de privacidad de esos sitios.")
                )
            ),
            LegalSection(
                id = "legislacion",
                title = "Legislación y reclamaciones",
                blocks = listOf(
                    LegalBlock.Paragraph("Este aviso se rige por la legislación de República Dominicana, sin perjuicio de las normas imperativas que resulten aplicables según el lugar del usuario."),
                    LegalBlock.Paragraph("Para consultas o reclamaciones relacionadas con este aviso, escribe a $CONTACT_EMAIL. Para reclamaciones de consumo en República Dominicana puedes acudir a Pro Consumidor (Instituto Nacional de Protección de los Derechos del Consumidor), sin perjuicio de otras autoridades competentes según tu jurisdicción.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Propiedad intelectual", "legal_doc/propiedad_intelectual"),
            LegalDocumentLink("Términos y condiciones generales", "legal_doc/terminos"),
            LegalDocumentLink("Informal Business License", "legal_doc/business_license"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val cookies = LegalDocumentData(
        id = LegalDocumentId.COOKIES,
        title = "Política de cookies",
        subtitle = "Uso de cookies y tecnologías similares en los sitios web de INNOVATECH.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "que_son",
                title = "Qué son las cookies y tecnologías similares",
                blocks = listOf(
                    LegalBlock.Paragraph("Las cookies son pequeños archivos que un sitio web guarda en el navegador. También existen tecnologías similares, como el almacenamiento local, los identificadores de dispositivo y los registros técnicos."),
                    LegalBlock.Paragraph("Esta política se refiere a los sitios web y canales digitales de INNOVATECH.")
                )
            ),
            LegalSection(
                id = "uso",
                title = "Uso en los sitios de INNOVATECH",
                blocks = listOf(
                    LegalBlock.Paragraph("Los sitios pueden guardar preferencias visuales, como el tema claro u oscuro, mediante almacenamiento local del navegador. INNOVATECH no utiliza cookies de sesión, analítica ni publicidad."),
                    LegalBlock.Paragraph("No se emplean herramientas de medición de audiencia.")
                )
            ),
            LegalSection(
                id = "terceros",
                title = "Recursos y servicios de terceros",
                blocks = listOf(
                    LegalBlock.Paragraph("Al cargar ciertos recursos, los proveedores pueden recibir técnicamente la dirección IP y las cabeceras del navegador:"),
                    LegalBlock.Table(
                        headers = listOf("Proveedor", "Función observada", "Dato técnico posible"),
                        rows = listOf(
                            listOf("Google Fonts", "Tipografías del sitio.", "Dirección IP y cabeceras del navegador."),
                            listOf("cdnjs / Cloudflare", "Biblioteca de iconos.", "Dirección IP y cabeceras del navegador."),
                            listOf("YouTube / Google", "Videos incrustados.", "Información técnica de la reproducción."),
                            listOf("No aplica", "No se realiza medición de uso del sitio.", "Sin recopilación de datos para medición de audiencia.")
                        )
                    ),
                    LegalBlock.Paragraph("Consulta las políticas de esos proveedores para conocer cómo tratan la información.")
                )
            ),
            LegalSection(
                id = "gestion",
                title = "Cómo gestionar las cookies",
                blocks = listOf(
                    LegalBlock.Paragraph("Puedes bloquear o eliminar cookies desde la configuración de tu navegador. En dispositivos móviles, revisa también los permisos y ajustes de privacidad del sistema."),
                    LegalBlock.Paragraph("Si desactivas ciertas tecnologías, algunas funciones del sitio pueden dejar de estar disponibles.")
                )
            ),
            LegalSection(
                id = "contacto",
                title = "Cambios y contacto",
                blocks = listOf(
                    LegalBlock.Paragraph("Los cambios en el uso de cookies se reflejarán en esta sección con una nueva fecha de actualización."),
                    LegalBlock.Paragraph("Consultas: $CONTACT_EMAIL · Contacto y soporte.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Política de privacidad corporativa", "legal_doc/privacidad"),
            LegalDocumentLink("Seguridad y protección de datos", "legal_doc/seguridad"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val reembolsos = LegalDocumentData(
        id = LegalDocumentId.REEMBOLSOS,
        title = "Política de reembolsos y cancelaciones",
        subtitle = "Condiciones comerciales aplicables a cancelaciones y devoluciones, cuando corresponda.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "ambito",
                title = "Ámbito",
                blocks = listOf(
                    LegalBlock.Paragraph("Esta política describe las condiciones generales para solicitar la cancelación de un servicio contratado directamente con INNOVATECH o un reembolso, cuando corresponda."),
                    LegalBlock.Paragraph("Cuando la adquisición se realice a través de una tienda de aplicaciones u otra plataforma externa, se aplican además las condiciones y procesos de reembolso de esa plataforma."),
                    LegalBlock.Paragraph("Actualmente las contrataciones se gestionan de forma directa mediante transferencia bancaria y también se venden productos mediante Facebook Marketplace. En las operaciones realizadas en esa plataforma se aplican además sus condiciones y procesos de reembolso.")
                )
            ),
            LegalSection(
                id = "condiciones",
                title = "Condiciones generales",
                blocks = listOf(
                    LegalBlock.Paragraph("Las condiciones específicas de precio, duración, alcance y cancelación se encuentran en la propuesta comercial, contrato, factura o ficha del servicio correspondiente."),
                    LegalBlock.Paragraph("No se solicita un aviso previo fijo para cancelar un servicio en curso; cada caso se revisa conforme a los términos pactados por escrito."),
                    LegalBlock.Paragraph("Los reembolsos pueden ser totales en el caso de productos y parciales en el caso de servicios, según el trabajo ya ejecutado, el momento de la solicitud y lo pactado por escrito."),
                    LegalBlock.Paragraph("Para productos físicos en mal estado o entregados por error, la solicitud de devolución puede realizarse dentro de los 30 días siguientes a la recepción."),
                    LegalBlock.Paragraph("El reembolso puede realizarse de forma inmediata cuando corresponda o cuando así se acuerde con el cliente. El reembolso parcial de servicios tiene un límite orientativo de hasta el 50 % del monto abonado, según el trabajo ejecutado. El porcentaje final se establece en los términos firmados para cada contratación.")
                )
            ),
            LegalSection(
                id = "solicitar",
                title = "Cómo solicitar una cancelación o reembolso",
                blocks = listOf(
                    LegalBlock.Bullets(
                        listOf(
                            "Enviar un correo a $CONTACT_EMAIL con el asunto indicado.",
                            "Incluir el nombre del servicio, la fecha de contratación y los datos de contacto del solicitante.",
                            "Adjuntar la factura o referencia de pago, si está disponible.",
                            "INNOVATECH revisará la solicitud y comunicará la decisión por el mismo canal."
                        )
                    )
                )
            ),
            LegalSection(
                id = "excepciones",
                title = "Excepciones",
                blocks = listOf(
                    LegalBlock.Paragraph("No se contempla reembolso completo de servicios ya ejecutados; en esos casos puede evaluarse un reembolso parcial. Los productos físicos en mal estado o entregados por error sí pueden ser reembolsados en su totalidad dentro de los 30 días siguientes a la recepción y según lo pactado por escrito."),
                    LegalBlock.Paragraph("Pueden existir servicios personalizados o compras realizadas mediante terceros cuyas condiciones no permitan reembolso total o parcial.")
                )
            ),
            LegalSection(
                id = "contacto",
                title = "Contacto",
                blocks = listOf(
                    LegalBlock.Paragraph("Para consultas sobre esta política: $CONTACT_EMAIL · Contacto y soporte.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Términos y condiciones generales", "legal_doc/terminos"),
            LegalDocumentLink("Preguntas frecuentes (FAQ)", "faq_innovatech"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val propiedadIntelectual = LegalDocumentData(
        id = LegalDocumentId.PROPIEDAD_INTELECTUAL,
        title = "Propiedad intelectual",
        subtitle = "Protección de marcas, diseños, software, contenidos y materiales de INNOVATECH.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "titularidad",
                title = "Titularidad de los activos",
                blocks = listOf(
                    LegalBlock.Paragraph("Los derechos de propiedad intelectual sobre las marcas, logotipos, nombres comerciales, diseños, software, código, documentación, textos, imágenes y demás materiales creados o publicados por INNOVATECH pertenecen al negocio o a sus licenciantes."),
                    LegalBlock.Paragraph("INNOVATECH opera de forma informal en el entorno digital, por lo que no se han declarado registros de marca o patente.")
                )
            ),
            LegalSection(
                id = "codigo_abierto",
                title = "Software y código abierto",
                blocks = listOf(
                    LegalBlock.Paragraph("El software desarrollado por INNOVATECH puede distribuirse bajo licencias propietarias o de código abierto. La licencia aplicable se indicará en cada producto, repositorio o documentación específica."),
                    LegalBlock.Paragraph("La existencia de proyectos de código abierto no implica que todos los productos de INNOVATECH sean de uso libre ni que sus marcas puedan utilizarse sin autorización.")
                )
            ),
            LegalSection(
                id = "uso",
                title = "Uso permitido",
                blocks = listOf(
                    LegalBlock.Paragraph("Se permite navegar, leer y compartir enlaces a los contenidos públicos de INNOVATECH, citando la fuente. Se requiere autorización para reproducir, modificar, distribuir o usar con fines comerciales marcas, logotipos, textos, imágenes o código, salvo que una licencia expresa lo permita.")
                )
            ),
            LegalSection(
                id = "infracciones",
                title = "Reporte de infracciones",
                blocks = listOf(
                    LegalBlock.Paragraph("Si consideras que algún contenido publicado por INNOVATECH infringe tus derechos, escríbenos a $CONTACT_EMAIL con la descripción del material, tu identidad y la documentación que sustente la reclamación."),
                    LegalBlock.Paragraph("Las reclamaciones se atienden por correo y se revisan caso por caso. INNOVATECH responderá por el mismo canal y solicitará información adicional si es necesario.")
                )
            ),
            LegalSection(
                id = "contacto",
                title = "Contacto",
                blocks = listOf(
                    LegalBlock.Paragraph("Consultas sobre licencias o autorizaciones: $CONTACT_EMAIL.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Licencias de terceros", "licenses"),
            LegalDocumentLink("Créditos de la aplicación", "credits"),
            LegalDocumentLink("Aviso legal", "legal_doc/aviso_legal"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val seguridad = LegalDocumentData(
        id = LegalDocumentId.SEGURIDAD,
        title = "Seguridad y protección de datos",
        subtitle = "Medidas, compromisos y buenas prácticas de seguridad del negocio.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Documento institucional · Información confirmada",
        noticeBanner = UPDATE_NOTE,
        sections = listOf(
            LegalSection(
                id = "compromiso",
                title = "Compromiso de seguridad",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH procura aplicar medidas de seguridad adecuadas al tipo de servicios que ofrece y a la información que trata, con el objetivo de proteger la confidencialidad, integridad y disponibilidad de los datos."),
                    LegalBlock.Paragraph("Este documento complementa la política de privacidad corporativa y no sustituye las medidas específicas que puedan describirse para cada servicio.")
                )
            ),
            LegalSection(
                id = "medidas",
                title = "Medidas orientativas",
                blocks = listOf(
                    LegalBlock.Paragraph("INNOVATECH aplica actualmente las siguientes medidas, según el servicio y la información tratada:"),
                    LegalBlock.Bullets(
                        listOf(
                            "Control de accesos a los entornos y sistemas utilizados.",
                            "Comunicación cifrada cuando corresponde.",
                            "Copias de seguridad de la información relevante."
                        )
                    ),
                    LegalBlock.Paragraph("Estas medidas se revisan a medida que cambian los servicios y los proveedores.")
                )
            ),
            LegalSection(
                id = "responsabilidades",
                title = "Responsabilidades de los usuarios",
                blocks = listOf(
                    LegalBlock.Bullets(
                        listOf(
                            "Mantener sus credenciales en secreto y utilizar contraseñas seguras.",
                            "No compartir información sensible a través de canales no oficiales.",
                            "Verificar la autenticidad de los correos o mensajes que reciban.",
                            "Notificar de inmediato cualquier actividad sospechosa."
                        )
                    )
                )
            ),
            LegalSection(
                id = "incidentes",
                title = "Reporte e incidentes",
                blocks = listOf(
                    LegalBlock.Paragraph("Si detectas una vulnerabilidad, pérdida de información o acceso no autorizado relacionado con INNOVATECH, escribe a $CONTACT_EMAIL con el mayor detalle posible."),
                    LegalBlock.Paragraph("Cada reporte se atiende por correo y se revisa caso por caso. INNOVATECH investigará lo ocurrido, adoptará las medidas razonables y notificará a las personas afectadas cuando la normativa aplicable lo exija, con un objetivo de 72 horas desde la confirmación del incidente.")
                )
            ),
            LegalSection(
                id = "terceros",
                title = "Servicios de terceros",
                blocks = listOf(
                    LegalBlock.Paragraph("La seguridad de los servicios externos utilizados por INNOVATECH se rige por las políticas de sus proveedores. La lista orientativa se encuentra en la «Política de privacidad corporativa».")
                )
            ),
            LegalSection(
                id = "contacto",
                title = "Contacto",
                blocks = listOf(
                    LegalBlock.Paragraph("Correo: $CONTACT_EMAIL · WhatsApp: $CONTACT_WHATSAPP · Contacto y soporte.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Política de privacidad corporativa", "legal_doc/privacidad"),
            LegalDocumentLink("Términos y condiciones generales", "legal_doc/terminos"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )

    val businessLicense = LegalDocumentData(
        id = LegalDocumentId.BUSINESS_LICENSE,
        title = "Informal Business License",
        subtitle = "Identificación digital corporativa y certificado informativo de INNOVATECH.",
        lastUpdated = LAST_UPDATED,
        categoryLabel = "Identificación corporativa informal · Uso interno",
        noticeBanner = "Documento corporativo informativo: no constituye una licencia emitida por el gobierno, un registro mercantil ni una autorización oficial.",
        sections = listOf(
            LegalSection(
                id = "identidad",
                title = "01 · Identidad comercial",
                blocks = listOf(
                    LegalBlock.Paragraph("Datos públicos y confirmados de INNOVATECH, sin razón social, RNC ni registros oficiales inventados."),
                    LegalBlock.Bullets(
                        listOf(
                            "Nombre comercial: $COMMERCIAL_NAME",
                            "Sector: Tecnología y soluciones digitales",
                            "Actividades comerciales: $ACTIVITY",
                            "Ubicación comercial: $LOCATION",
                            "Sitio web oficial: $OFFICIAL_SITE"
                        )
                    )
                )
            ),
            LegalSection(
                id = "certificado",
                title = "02 · Certificado digital",
                blocks = listOf(
                    LegalBlock.Paragraph("Este documento identifica a INNOVATECH como nombre comercial informal utilizado para actividades de tecnología y soluciones digitales. Se emite únicamente con fines de identificación corporativa."),
                    LegalBlock.Table(
                        headers = listOf("Campo", "Valor"),
                        rows = listOf(
                            listOf("Nombre comercial", COMMERCIAL_NAME),
                            listOf("Categoría comercial", "Tecnología y soluciones digitales"),
                            listOf("Ubicación comercial", "República Dominicana ($LOCATION)"),
                            listOf("Sitio web", OFFICIAL_SITE),
                            listOf("Referencia interna", "ITC-IBL-— (referencia documental interna)"),
                            listOf("Fecha de emisión", "—"),
                            listOf("Representante autorizado", "Ronny Feliz"),
                            listOf("Autorización interna", "Autorización interna de INNOVATECH emitida por Ronny Feliz como representante autorizado para el uso de esta identificación corporativa informal. No constituye una autorización gubernamental ni registro oficial.")
                        )
                    )
                )
            ),
            LegalSection(
                id = "transparencia",
                title = "03 · Validación y transparencia",
                blocks = listOf(
                    LegalBlock.Callout(
                        title = "Aviso obligatorio",
                        text = "ESTE ES UN DOCUMENTO INFORMAL DE IDENTIFICACIÓN COMERCIAL CORPORATIVA. NO CONSTITUYE UNA LICENCIA COMERCIAL EMITIDA POR EL GOBIERNO, UN REGISTRO MERCANTIL NI UNA AUTORIZACIÓN OFICIAL.",
                        isWarning = true
                    ),
                    LegalBlock.Paragraph("No se muestran RNC, números de registro, autorizaciones, firmas ni fechas de constitución inventados.")
                )
            )
        ),
        relatedLinks = listOf(
            LegalDocumentLink("Aviso legal", "legal_doc/aviso_legal"),
            LegalDocumentLink("Centro legal", "legal_center"),
            LegalDocumentLink("Contacto y soporte", "about_innovatech")
        )
    )
}
