package leihgut

import leihgut.adapter.persistence.exposed.DatabaseFactory

fun main(args: Array<String>) {
    DatabaseFactory.init()
    println("Leihgut gestartet.")
}
