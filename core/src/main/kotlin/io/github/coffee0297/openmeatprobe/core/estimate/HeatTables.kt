package io.github.coffee0297.openmeatprobe.core

enum class Shape(val key: String) { FLAT("flad"), OBLONG("aflang"), ROUND("rund") }

/** Core temperature of a body heated from outside: dimensionless time [fo] against remaining fraction [th]. */
class HeatTable(val fo: DoubleArray, val th: DoubleArray, val kt: Double)

object HeatTables {
    val TPL: Map<Shape, HeatTable> = emptyMap()
}