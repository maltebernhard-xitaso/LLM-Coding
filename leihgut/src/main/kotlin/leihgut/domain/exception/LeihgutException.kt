package leihgut.domain.exception

sealed class LeihgutException(message: String) : RuntimeException(message) {
    // Katalog
    class InventarnummerBereitsVergeben(nr: String) : LeihgutException("Inventarnummer bereits vergeben: $nr")
    class KategorieNichtGefunden(id: String) : LeihgutException("Kategorie nicht gefunden: $id")
    class GegenstandNichtGefunden(id: String) : LeihgutException("Gegenstand nicht gefunden: $id")
    // Ausleihe
    class GegenstandNichtVerfuegbar(id: String) : LeihgutException("Gegenstand nicht verfügbar: $id")
    class MitgliedGesperrt(mitgliedId: String) : LeihgutException("Mitglied ist gesperrt: $mitgliedId")
    class AusleihLimitUeberschritten(mitgliedId: String) : LeihgutException("Maximale Ausleihlimite erreicht für: $mitgliedId")
    class EinweisungFehlt(mitgliedId: String, kategorieId: String) : LeihgutException("Einweisung fehlt für $mitgliedId / $kategorieId")
    class GegenstandWartungsfaellig(id: String) : LeihgutException("Gegenstand ist wartungsfällig: $id")
    class AusleiheNichtGefunden(id: String) : LeihgutException("Ausleihe nicht gefunden: $id")
    class BereitsVerlaengert(id: String) : LeihgutException("Ausleihe bereits verlängert: $id")
    class VerlängerungNichtMoeglich(reason: String) : LeihgutException("Verlängerung nicht möglich: $reason")
    class AusleiheNichtAktiv(id: String) : LeihgutException("Ausleihe ist nicht aktiv: $id")
    // Prüfung
    class AbzugUebersteigtKaution(abzug: String, kaution: String) : LeihgutException("Abzug $abzug übersteigt Kaution $kaution")
    class GegenstandNichtInPruefung(id: String) : LeihgutException("Gegenstand ist nicht in Prüfung: $id")
    class GegenstandNichtWartungsfaellig(id: String) : LeihgutException("Gegenstand ist nicht wartungsfällig: $id")
    class AusleiheNichtZurueckgegeben(id: String) : LeihgutException("Ausleihe ist nicht zurückgegeben: $id")
    class GegenstandNichtInAusleihe(id: String) : LeihgutException("Gegenstand ist nicht in Ausleihe: $id")
    class UngueltigerZustand(zustand: String) : LeihgutException("Ungültiger Zustand: $zustand")
}
