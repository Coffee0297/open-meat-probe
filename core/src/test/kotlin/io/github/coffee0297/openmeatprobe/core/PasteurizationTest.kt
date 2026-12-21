package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasteurizationTest {
    private fun constant(c: Double, seconds: Double, step: Double = 1.0): List<Sample> {
        val out = ArrayList<Sample>()
        var t = 0.0
        while (t < seconds) { out += Sample(t, c); t += step }
        out += Sample(seconds, c)
        return out
    }

    @Test fun table_sizes_and_endpoints_match_the_publication() {
        assertEquals(31, PasteurTables.MEAT_7LOG.size)
        assertEquals(30, PasteurTables.POULTRY_MAX.size)
        assertEquals(7260.0, PasteurTables.MEAT_7LOG.first().seconds, 0.0)   // 130 F, 121 min
        assertEquals(240.0, PasteurTables.MEAT_7LOG.first { it.tempF == 145 }.seconds, 0.0)
        assertTrue(PasteurTables.MEAT_7LOG.first { it.tempF == 158 }.instant)
        assertEquals(4884.0, PasteurTables.POULTRY_MAX.first().seconds, 0.0)
        assertEquals(14.4, PasteurTables.POULTRY_MAX.first { it.tempF == 163 }.seconds, 0.0) // turkey's time, chicken is 0
        assertTrue(PasteurTables.POULTRY_MAX.first { it.tempF == 165 }.instant)
        assertEquals(54.44, PasteurTables.MEAT_7LOG.first().tempC, 0.01)
        assertEquals(73.89, PasteurTables.POULTRY_MAX.last().tempC, 0.01)
    }

    @Test fun every_meat_row_reaches_one_at_the_published_time_and_not_before() {
        for (row in PasteurTables.MEAT_7LOG.filter { !it.instant }) checkRow(PasteurCategory.OTHER_MEAT, row)
    }

    @Test fun every_poultry_row_reaches_one_at_the_published_time_and_not_before() {
        for (row in PasteurTables.POULTRY_MAX.filter { !it.instant }) checkRow(PasteurCategory.POULTRY, row)
    }

    private fun checkRow(cat: PasteurCategory, row: PasteurRow) {
        // readings are whole degrees of unknown rounding, so each is counted 0.5 C lower: feed row + 0.5
        val rc = row.tempC + 0.5
        // 1 s steps up to the published time (fractional seconds: the last step is the remainder)
        val whole = Math.floor(row.seconds)
        val s = ArrayList<Sample>()
        var t = 0.0
        while (t <= whole) { s += Sample(t, rc); t += 1.0 }
        val before = Pasteurization.evaluate(if (row.seconds == whole) s.dropLast(1) else s, cat)!!
        assertFalse("${row.tempF} F not done before ${row.seconds}", before.done)
        assertTrue(before.fraction < 1.0)
        val full = Pasteurization.evaluate(s + Sample(row.seconds, rc), cat)!!
        assertTrue("${row.tempF} F done at ${row.seconds}", full.done)
        assertEquals(1.0, full.fraction, 1e-6)
        assertEquals(row.tempC, full.referenceC, 1e-9)
        assertEquals(row.seconds, full.requiredSec, 0.0)
    }

    @Test fun between_rows_the_temperature_is_rounded_down() {
        // reading 63.0 C counts as 62.5 C = 144.5 F, between 144 F (300 s) and 145 F (240 s): the 144 F time applies
        val r = Pasteurization.evaluate(constant(63.0, 150.0), PasteurCategory.OTHER_MEAT)!!
        assertEquals(0.5, r.fraction, 1e-9)
        assertEquals(300.0, r.requiredSec, 0.0)
        assertEquals(Units.fToC(144.0), r.referenceC, 1e-9)
        assertEquals(150.0, r.heldSec, 1e-9)
        assertFalse(r.done)
    }

    @Test fun below_the_lowest_row_nothing_counts() {
        val r = Pasteurization.evaluate(constant(54.0, 3600.0, step = 30.0), PasteurCategory.OTHER_MEAT)!!
        assertEquals(0.0, r.fraction, 0.0)
        assertTrue(r.belowTable)
        assertFalse(r.done)
        assertEquals(PasteurTables.MEAT_7LOG.first().tempC, r.referenceC, 1e-9)
        assertEquals(0.0, r.heldSec, 0.0)
        val p = Pasteurization.evaluate(constant(57.0, 3600.0, step = 30.0), PasteurCategory.POULTRY)!! // 134.6 F < 136 F
        assertTrue(p.belowTable); assertEquals(0.0, p.fraction, 0.0)
    }

    @Test fun a_single_reading_at_the_instant_row_is_not_enough() {
        // 70.5 C counts as 70.0 C = 158 F (instant), but one reading, or a jump, has not been held for 30 s
        assertFalse(Pasteurization.evaluate(listOf(Sample(0.0, 70.5)), PasteurCategory.OTHER_MEAT)!!.done)
        assertFalse(Pasteurization.evaluate(listOf(Sample(0.0, 20.0), Sample(10.0, 70.5)), PasteurCategory.OTHER_MEAT)!!.done)
        assertFalse(Pasteurization.evaluate(listOf(Sample(0.0, 20.0), Sample(10.0, 74.5)), PasteurCategory.POULTRY)!!.done)
        // a lone spike between low readings: neither interval has both endpoints at the instant row
        val spike = listOf(Sample(0.0, 65.0), Sample(15.0, 75.0), Sample(30.0, 65.0), Sample(45.0, 65.0))
        assertFalse(Pasteurization.evaluate(spike, PasteurCategory.OTHER_MEAT)!!.done)
    }

    @Test fun the_instant_row_needs_30_seconds_with_both_endpoints_at_or_above_it() {
        fun run(c: Double, seconds: Int, cat: PasteurCategory) =
            Pasteurization.evaluate((0..seconds).map { Sample(it.toDouble(), c) }, cat)!!
        assertFalse(run(70.5, 29, PasteurCategory.OTHER_MEAT).done)
        assertTrue(run(70.5, 30, PasteurCategory.OTHER_MEAT).done)
        assertEquals(1.0, run(70.5, 30, PasteurCategory.OTHER_MEAT).fraction, 0.0)
        // 70 C counts as 69.5 C, below the instant row: only the 157 F dwell time (15 s) applies, so 30 s also finishes there
        assertTrue(run(70.0, 30, PasteurCategory.OTHER_MEAT).done)
        assertFalse(run(70.0, 10, PasteurCategory.OTHER_MEAT).done)
        // poultry: 165 F = 73.89 C. 74 C counts as 73.5 C (164 F, 11.7 s), so it is not instant; 74.4 C is
        assertFalse(run(74.4, 29, PasteurCategory.POULTRY).done)
        assertTrue(run(74.4, 30, PasteurCategory.POULTRY).done)
        assertEquals(1.0, run(74.0, 12, PasteurCategory.POULTRY).fraction, 0.2)  // 164 F row: 12 s of 11.7 s
    }

    @Test fun the_30_second_hold_must_be_continuous() {
        // 20 s at the instant row, a dip below it, then 20 s again: never 30 s in a row
        val dip = (0..20).map { Sample(it.toDouble(), 70.5) } + (21..40).map { Sample(it.toDouble(), if (it == 21) 60.0 else 70.5) }
        assertFalse(Pasteurization.evaluate(dip, PasteurCategory.OTHER_MEAT)!!.done)
        // a gap longer than 90 s breaks the run as well
        val gap = (0..20).map { Sample(it.toDouble(), 70.5) } + (200..220).map { Sample(it.toDouble(), 70.5) }
        assertFalse(Pasteurization.evaluate(gap, PasteurCategory.OTHER_MEAT)!!.done)
        // the dip does not matter once 30 s have been held, done stays done
        val after = (0..30).map { Sample(it.toDouble(), 70.5) } + Sample(60.0, 40.0)
        assertTrue(Pasteurization.evaluate(after, PasteurCategory.OTHER_MEAT)!!.done)
    }

    @Test fun poultry_uses_the_max_table_so_it_is_stricter_than_meat_at_145F() {
        val c = Units.fToC(145.0) + 0.5
        val meat = Pasteurization.evaluate(constant(c, 240.0), PasteurCategory.OTHER_MEAT)!!
        val poultry = Pasteurization.evaluate(constant(c, 240.0), PasteurCategory.POULTRY)!!
        assertTrue(meat.done); assertFalse(poultry.done)
        // the max of the chicken and turkey 12 % columns: 828 s at 145 F
        assertEquals(828.0, poultry.requiredSec, 0.0)
    }

    @Test fun lethality_accumulates_over_changing_temperatures_using_the_lower_reading() {
        // readings count 0.5 C lower. 15 s from 60.5 C (60.0 C = 140 F, 720 s) to 63.9 C (63.4 C = 146 F): lower reading -> 15/720;
        // then 15 s at 63.9 C: 15/182
        val s = listOf(Sample(0.0, 60.5), Sample(15.0, 63.9), Sample(30.0, 63.9))
        val r = Pasteurization.evaluate(s, PasteurCategory.OTHER_MEAT)!!
        assertEquals(15.0 / 720 + 15.0 / 182, r.fraction, 1e-9)
    }

    @Test fun gaps_longer_than_90_seconds_count_for_nothing() {
        val s = listOf(Sample(0.0, 63.0), Sample(60.0, 63.0), Sample(5000.0, 63.0), Sample(5060.0, 63.0))
        val r = Pasteurization.evaluate(s, PasteurCategory.OTHER_MEAT)!! // 63 C counts as 62.5 C = 144.5 F -> 300 s
        assertEquals(120.0 / 300, r.fraction, 1e-9)
        assertEquals(120.0, r.heldSec, 1e-9)
    }

    @Test fun a_whole_degree_reading_is_counted_half_a_degree_lower() {
        // 63 C is 145.4 F as read, but may be 62.5 C: the 144 F row (300 s) applies, not the 145 F row (240 s)
        val r = Pasteurization.evaluate(constant(63.0, 60.0), PasteurCategory.OTHER_MEAT)!!
        assertEquals(Units.fToC(144.0), r.referenceC, 1e-9)
        assertEquals(300.0, r.requiredSec, 0.0)
        // 55 C counts as 54.5 C, just above the 130 F row (54.44 C); 54 C counts as 53.5 C, below the table
        assertFalse(Pasteurization.evaluate(constant(55.0, 60.0), PasteurCategory.OTHER_MEAT)!!.belowTable)
        assertTrue(Pasteurization.evaluate(constant(54.0, 60.0), PasteurCategory.OTHER_MEAT)!!.belowTable)
    }

    @Test fun off_and_empty_give_nothing() {
        assertNull(Pasteurization.evaluate(constant(70.0, 10.0), PasteurCategory.OFF))
        assertNull(Pasteurization.evaluate(emptyList(), PasteurCategory.POULTRY))
        assertNotNull(Pasteurization.evaluate(listOf(Sample(0.0, 40.0)), PasteurCategory.POULTRY))
    }
}
