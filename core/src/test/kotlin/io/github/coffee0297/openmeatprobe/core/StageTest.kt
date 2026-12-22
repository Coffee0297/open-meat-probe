package io.github.coffee0297.openmeatprobe.core

import org.junit.Test
import org.junit.Assert.assertEquals

class StageTest {
    private fun cooking(c: Double?, pull: Double? = 49.0, rem: Double? = null, live: Boolean = true, alarm: Boolean = false) =
        Stages.of(Phase.COOKING, live, c, pull, rem, alarm)

    @Test fun far_from_the_goal_is_cooking() = assertEquals(Stage.COOKING, cooking(30.0, rem = 1800.0))
    @Test fun five_minutes_or_less_is_nearly() { assertEquals(Stage.NEARLY, cooking(44.0, rem = 300.0)); assertEquals(Stage.COOKING, cooking(40.0, rem = 301.0)) }
    @Test fun within_two_degrees_is_nearly_without_an_estimate() { assertEquals(Stage.NEARLY, cooking(47.0)); assertEquals(Stage.COOKING, cooking(46.9)) }
    @Test fun at_the_pull_temperature_or_with_the_alarm_it_is_take_out() {
        assertEquals(Stage.TAKE_OUT, cooking(49.0)); assertEquals(Stage.TAKE_OUT, cooking(30.0, alarm = true))
    }
    @Test fun no_goal_never_nearly_by_degrees() = assertEquals(Stage.COOKING, cooking(60.0, pull = null))
    @Test fun resting_and_done_follow_the_phase() {
        assertEquals(Stage.RESTING, Stages.of(Phase.RESTING, true, 50.0, 49.0, null, false))
        assertEquals(Stage.DONE, Stages.of(Phase.DONE, true, 52.0, 49.0, null, false))
    }
    @Test fun no_live_reading_is_never_a_live_stage() {
        assertEquals(Stage.NO_LIVE, cooking(49.0, live = false, alarm = true))
        assertEquals(Stage.NO_LIVE, Stages.of(Phase.RESTING, false, 50.0, 49.0, null, false))
        assertEquals(Stage.NO_LIVE, cooking(null))
    }
}
