package com.feliz.medfamilia.data.model

data class AppNotification(
    val id: String = "",
    val userId: String = "",
    val familyId: String = "",
    val treatmentId: String = "",
    val mensaje: String = "",
    val fecha: String = "",
    val hora: String = "",
    val leido: Boolean = false
)
