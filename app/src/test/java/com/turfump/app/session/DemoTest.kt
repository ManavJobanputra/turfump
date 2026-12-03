package com.turfump.app.session

import com.turfump.core.engine.WicketKind
import com.turfump.core.hub.HubCoordinator
import com.turfump.core.net.Msg
import com.turfump.core.rules.Presets
import com.turfump.core.scene.BoxGeometry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DemoTest {
    private fun run(kind: Demo.Kind): Msg.VerdictMsg {
        val box = BoxGeometry()
        val demo = Demo(box)
        val hub = HubCoordinator(Presets.MUMBAI_BOX, box, "A", "B")
        demo.setupMessages().forEach { hub.handle(it) }
        return demo.delivery(kind).flatMap { hub.handle(it) }.filterIsInstance<Msg.VerdictMsg>().single()
    }

    @Test
    fun `demo wide is called wide`() = assertEquals(1, run(Demo.Kind.WIDE).verdict.extras.wides)

    @Test
    fun `demo four scores four`() = assertEquals(4, run(Demo.Kind.FOUR).verdict.batRuns)

    @Test
    fun `demo catch is out`() = assertEquals(WicketKind.CAUGHT, run(Demo.Kind.CATCH).verdict.wicket?.kind)

    @Test
    fun `demo dot is a dot`() {
        val v = run(Demo.Kind.DOT).verdict
        assertEquals(0, v.totalRuns, v.decisions.toString())
        assertEquals(null, v.wicket)
    }
}
