package leihgut.adapter.persistence.exposed

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.*

object KategorieTable : Table("kategorien") {
    val id = uuid("id")
    val name = varchar("name", 255)
    val leihdauerTage = integer("leihdauer_tage")
    val wartungsintervallAnzahl = integer("wartungsintervall_anzahl")
    val einweisungspflichtig = bool("einweisungspflichtig")
    override val primaryKey = PrimaryKey(id)
}

object GegenstandTable : Table("gegenstaende") {
    val id = uuid("id")
    val inventarnummer = varchar("inventarnummer", 100).uniqueIndex()
    val status = varchar("status", 50)
    val wiederbeschaffungswertEur = decimal("wiederbeschaffungswert_eur", 10, 2)
    val nutzungszaehler = integer("nutzungszaehler").default(0)
    val kategorieId = uuid("kategorie_id").references(KategorieTable.id)
    override val primaryKey = PrimaryKey(id)
}

object EinweisungTable : Table("einweisungen") {
    val id = uuid("id")
    val mitgliedId = varchar("mitglied_id", 255)
    val kategorieId = uuid("kategorie_id").references(KategorieTable.id)
    val dokumentiertAm = date("dokumentiert_am")
    override val primaryKey = PrimaryKey(id)
}

object AusleihTable : Table("ausleihen") {
    val id = uuid("id")
    val gegenstandId = uuid("gegenstand_id").references(GegenstandTable.id)
    val mitgliedId = varchar("mitglied_id", 255)
    val ausgabeDatum = date("ausgabe_datum")
    val rueckgabefrist = date("rueckgabefrist")
    val kautionBetragEur = decimal("kaution_betrag_eur", 10, 2)
    val verlaengert = bool("verlaengert").default(false)
    val status = varchar("status", 50)
    val auffaelligkeiten = text("auffaelligkeiten").nullable()
    override val primaryKey = PrimaryKey(id)
}

object PruefprotokollTable : Table("pruefprotokolle") {
    val id = uuid("id")
    val ausleihId = uuid("ausleihe_id").references(AusleihTable.id)
    val zustandsBeschreibung = text("zustands_beschreibung")
    val kautionsabzugEur = decimal("kautionsabzug_eur", 10, 2)
    val erstelltAm = timestamp("erstellt_am")
    override val primaryKey = PrimaryKey(id)
}

object KautionsbewegungTable : Table("kautionsbewegungen") {
    val id = uuid("id")
    val ausleihId = uuid("ausleihe_id").references(AusleihTable.id)
    val typ = varchar("typ", 20)
    val betragEur = decimal("betrag_eur", 10, 2)
    val zeitstempel = timestamp("zeitstempel")
    val ausloser = varchar("ausloser", 255)
    override val primaryKey = PrimaryKey(id)
}

object VormerkungTable : Table("vormerkungen") {
    val id = uuid("id")
    val mitgliedId = varchar("mitglied_id", 255)
    val kategorieId = uuid("kategorie_id").references(KategorieTable.id)
    val eingangszeit = timestamp("eingangszeit")
    override val primaryKey = PrimaryKey(id)
}

object ReservierungTable : Table("reservierungen") {
    val id = uuid("id")
    val gegenstandId = uuid("gegenstand_id").references(GegenstandTable.id)
    val mitgliedId = varchar("mitglied_id", 255)
    val erstelltAm = timestamp("erstellt_am")
    val verfaelltAm = timestamp("verfaellt_am")
    override val primaryKey = PrimaryKey(id)
}

object ZustandswechselLogTable : Table("zustandswechsel_log") {
    val id = uuid("id")
    val ereignisTyp = varchar("ereignis_typ", 100)
    val entityId = uuid("entity_id")
    val vonStatus = varchar("von_status", 50).nullable()
    val nachStatus = varchar("nach_status", 50).nullable()
    val zeitstempel = timestamp("zeitstempel")
    val ausloser = varchar("ausloser", 255)
    override val primaryKey = PrimaryKey(id)
}
