package com.lifora.app

import com.lifora.app.domain.Goals
import com.lifora.app.domain.Wishes
import com.lifora.app.ui.shell.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bucket list with the mouse: tick, and a wish that becomes a goal. */
class BucketTest {
    private fun Shot.press(name: String) = Look(this).buttons().last { it.name.startsWith(name) }.box.center.let { click(it.x.toInt(), it.y.toInt()) }

    @Test fun aWishIsTickedAndBecomesAGoal() = Shot(1240, 820).use { s ->
        s.onUi { s.app.go(Tab.TRACK, "bucket") }; s.settle(); s.save("bucket-0")
        s.press("Mark Learn to swim done"); s.settle(150)
        assertNotNull(s.app.state.bucket.first { it.name == "Learn to swim" }.doneAt)

        s.press("More actions for Trek to Everest Base Camp"); s.settle(); s.press("Make it a goal"); s.settle(); s.save("bucket-1-goal")
        s.press("Save"); s.settle()
        val trek = s.app.state.bucket.first { it.name.startsWith("Trek") }
        val goal = s.app.state.goals.first { it.id == trek.goalId }
        assertEquals(trek.name, goal.name); assertNull("saving for it is for the app Money", Goals.goalProgress(s.app.state, goal).money); assertEquals(150000.0, trek.cost!!, 0.0)
        s.onUi { s.app.update { Wishes.withGoal(it, goal.id, true) } }; s.settle()
        assertTrue(Wishes.done(s.app.state).any { it.id == trek.id })
    }
}
