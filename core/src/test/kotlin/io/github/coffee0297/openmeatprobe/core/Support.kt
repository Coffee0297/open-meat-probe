package io.github.coffee0297.openmeatprobe.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

fun bytes(s: String): ByteArray =
    s.trim().split(Regex("[\\s-]+")).map { it.toInt(16).toByte() }.toByteArray()

fun h(b: ByteArray): String = Frames.hex(b)

class Curve(val oven: Double, val shape: Shape, val pts: List<Sample>)

val curves: Map<String, Curve> by lazy {
    val text = object {}.javaClass.getResourceAsStream("/curves.json")!!.readBytes().decodeToString()
    val root: JsonObject = Json.parseToJsonElement(text).jsonObject
    root.mapValues { (_, v) ->
        val o = v.jsonObject
        val shape = Shape.entries.first { it.key == o["shape"]!!.jsonPrimitive.content }
        val pts = (o["pts"] as JsonArray).map { p -> p.jsonArray.let { Sample(it[0].jsonPrimitive.double, it[1].jsonPrimitive.double) } }
        Curve(o["oven"]!!.jsonPrimitive.double, shape, pts)
    }
}

fun cut(pts: List<Sample>, tMax: Double) = pts.filter { it.t <= tMax }
fun goalTime(pts: List<Sample>, goal: Double) = pts.first { it.c >= goal }.t