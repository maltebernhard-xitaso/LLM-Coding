package leihgut.domain.model

import java.util.UUID

data class Kategorie(
    val id: KategorieId = UUID.randomUUID(),
    val name: String,
    val leihdauerTage: Int,
    val wartungsintervallAnzahl: Int,
    val einweisungspflichtig: Boolean
)
