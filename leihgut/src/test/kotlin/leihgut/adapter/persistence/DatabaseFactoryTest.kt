package leihgut.adapter.persistence

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import leihgut.adapter.persistence.exposed.DatabaseFactory
import leihgut.adapter.persistence.exposed.KategorieTable
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction

// Issue-0004
class DatabaseFactoryTest : FunSpec({
    test("DatabaseFactory creates schema without error") {
        val db = DatabaseFactory.initInMemory()
        transaction(db) {
            KategorieTable.selectAll().count() shouldBe 0L
        }
    }
})
