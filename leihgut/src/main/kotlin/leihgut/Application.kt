package leihgut

import io.ktor.server.engine.*
import io.ktor.server.netty.*
import leihgut.adapter.api.leihgutModule
import leihgut.adapter.cli.LeihgutCli
import leihgut.adapter.persistence.exposed.*
import leihgut.domain.port.*
import leihgut.domain.service.*
import java.time.Clock

fun main(args: Array<String>) {
    val db = DatabaseFactory.init()
    val clock = Clock.systemUTC()

    val katalogRepo = ExposedKatalogRepository(db)
    val einweisungRepo = ExposedEinweisungRepository(db)
    val auditRepo = ExposedAuditRepository(db)
    val ausleihRepo = ExposedAusleihRepository(db)
    val vormerkungRepo = ExposedVormerkungRepository(db)
    val pruefungRepo = ExposedPruefungRepository(db)
    val kautionRepo = ExposedKautionRepository(db)

    val auditService = AuditService(auditRepo, clock)
    val katalogService = KatalogService(katalogRepo, auditService, clock)
    val einweisungService = EinweisungService(einweisungRepo, katalogRepo, clock)
    val ausleihService = AusleihService(ausleihRepo, vormerkungRepo, katalogRepo, einweisungRepo, auditRepo, auditService, clock)
    val rueckgabeService = RueckgabeService(ausleihRepo, katalogRepo, auditService, clock)
    val pruefungService = PruefungService(ausleihRepo, katalogRepo, pruefungRepo, kautionRepo, vormerkungRepo, auditService, clock)
    val verlustService = VerlustService(ausleihRepo, katalogRepo, kautionRepo, auditService, clock)
    val wartungService = WartungService(katalogRepo, ausleihRepo, vormerkungRepo, auditService, clock)
    val vormerkungService = VormerkungService(katalogRepo, vormerkungRepo, auditService, clock)

    if (args.isEmpty() || args[0] == "server") {
        startServer(
            ausleihService, rueckgabeService, pruefungService, verlustService,
            wartungService, vormerkungService, katalogRepo, ausleihRepo,
            vormerkungRepo, einweisungRepo, clock
        )
    } else {
        val cli = LeihgutCli(katalogService, einweisungService, pruefungService, wartungService)
        cli.main(args.toList())
    }
}

fun startServer(
    ausleihService: AusleihService,
    rueckgabeService: RueckgabeService,
    pruefungService: PruefungService,
    verlustService: VerlustService,
    wartungService: WartungService,
    vormerkungService: VormerkungService,
    katalogRepo: KatalogRepository,
    ausleihRepo: AusleihRepository,
    vormerkungRepo: VormerkungRepository,
    einweisungRepo: EinweisungRepository,
    clock: Clock
) {
    embeddedServer(Netty, port = 8080) {
        leihgutModule(
            ausleihService, rueckgabeService, pruefungService, verlustService,
            wartungService, vormerkungService, katalogRepo, ausleihRepo,
            vormerkungRepo, einweisungRepo, clock
        )
    }.start(wait = true)
}
