package com.minehosting.xeldev.id

import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.model.ServerStatus
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CoreLogicTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun portValid() = assertEquals(PortCheck.Ok, PortValidator.validate(25565, emptySet()))
    @Test fun portTooLow() = assertTrue(PortValidator.validate(80, emptySet()) is PortCheck.Invalid)
    @Test fun portTooHigh() = assertTrue(PortValidator.validate(70000, emptySet()) is PortCheck.Invalid)
    @Test fun portNull() = assertTrue(PortValidator.validate(null, emptySet()) is PortCheck.Invalid)
    @Test fun portDuplicate() = assertTrue(PortValidator.validate(25565, setOf(25565)) is PortCheck.Invalid)

    @Test fun java17() = assertEquals(17, JavaVersionSelector.requiredJava("1.18.2"))
    @Test fun java1204() = assertEquals(17, JavaVersionSelector.requiredJava("1.20.4"))
    @Test fun java1205() = assertEquals(21, JavaVersionSelector.requiredJava("1.20.5"))
    @Test fun java121() = assertEquals(21, JavaVersionSelector.requiredJava("1.21.4"))
    @Test fun javaOldUnsupported() = assertNull(JavaVersionSelector.requiredJava("1.12.2"))
    @Test fun javaGarbage() = assertNull(JavaVersionSelector.requiredJava("abc"))

    @Test fun pathInside() { assertTrue(PathValidator.isSafe(tmp.root, "plugins/a.jar")) }
    @Test fun pathTraversal() { assertFalse(PathValidator.isSafe(tmp.root, "../etc/passwd")) }
    @Test fun pathNestedTraversal() { assertFalse(PathValidator.isSafe(tmp.root, "a/../../x")) }
    @Test fun pathSiblingPrefix() {
        val root = tmp.newFolder("srv"); tmp.newFolder("srv2")
        assertFalse(PathValidator.isSafe(root, "../srv2/x"))
    }
    @Test(expected = IOException::class) fun pathNul() { PathValidator.resolveInside(tmp.root, "a\u0000b") }

    @Test fun lifecycleAllowed() {
        assertTrue(ServerStatus.STOPPED.canTransitionTo(ServerStatus.STARTING))
        assertTrue(ServerStatus.RUNNING.canTransitionTo(ServerStatus.STOPPING))
    }
    @Test fun lifecycleForbidden() {
        assertFalse(ServerStatus.STOPPED.canTransitionTo(ServerStatus.RUNNING))
        assertFalse(ServerStatus.STOPPING.canTransitionTo(ServerStatus.STARTING))
    }
}
