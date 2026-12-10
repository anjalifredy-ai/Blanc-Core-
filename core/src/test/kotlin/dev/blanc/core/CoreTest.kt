package dev.blanc.core

import dev.blanc.core.install.Rules
import dev.blanc.core.install.mavenPath
import dev.blanc.core.model.OsRule
import dev.blanc.core.model.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreTest {
    @Test
    fun mavenPathBasic() {
        assertEquals(
            "net/fabricmc/fabric-loader/0.16.9/fabric-loader-0.16.9.jar",
            mavenPath("net.fabricmc:fabric-loader:0.16.9"),
        )
    }

    @Test
    fun mavenPathClassifier() {
        assertEquals(
            "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar",
            mavenPath("org.lwjgl:lwjgl:3.3.3:natives-linux"),
        )
    }

    @Test
    fun rulesLastMatchWins() {
        val rules = listOf(Rule("allow"), Rule("disallow", OsRule(name = "osx")))
        assertTrue(Rules.allowed(rules, os = "linux"))
        assertFalse(Rules.allowed(rules, os = "osx"))
    }

    @Test
    fun noRulesMeansAllowed() {
        assertTrue(Rules.allowed(null))
    }
}
