package leihgut.adapter.persistence.exposed

import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction

object DatabaseFactory {
    fun init(jdbcUrl: String = "jdbc:sqlite:leihgut.db"): Database {
        val db = Database.connect(jdbcUrl, driver = "org.sqlite.JDBC")
        transaction(db) {
            SchemaUtils.create(
                KategorieTable, GegenstandTable, EinweisungTable,
                AusleihTable, PruefprotokollTable, KautionsbewegungTable,
                VormerkungTable, ReservierungTable, ZustandswechselLogTable
            )
        }
        return db
    }

    fun initInMemory(): Database {
        // SQLite in-memory is per-connection; pin a single connection so all
        // transactions within the same test see the same schema and data.
        // Wrap in NonClosableConnection so Exposed's commit/close cycle doesn't
        // discard the in-memory database between transactions.
        val raw = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:")
        val conn = NonClosableConnection(raw)
        val db = Database.connect({ conn })
        transaction(db) {
            SchemaUtils.create(
                KategorieTable, GegenstandTable, EinweisungTable,
                AusleihTable, PruefprotokollTable, KautionsbewegungTable,
                VormerkungTable, ReservierungTable, ZustandswechselLogTable
            )
        }
        return db
    }
}

/** Delegates all Connection methods to [delegate] but suppresses close() so that
 *  an SQLite in-memory database survives across multiple Exposed transactions. */
private class NonClosableConnection(
    private val delegate: java.sql.Connection
) : java.sql.Connection by delegate {
    override fun close() { /* intentionally no-op */ }
}
