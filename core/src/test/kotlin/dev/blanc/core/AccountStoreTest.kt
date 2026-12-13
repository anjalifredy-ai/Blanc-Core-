package dev.blanc.core

import dev.blanc.core.account.AccountStore
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AccountStoreTest {
    private fun store() = AccountStore(Files.createTempDirectory("blanc").resolve("accounts.json").toFile())

    @Test
    fun addSelectRemove() {
        val s = store()
        assertNull(s.selectedAccount())
        s.addOffline("Steve_01")
        s.addOffline("Alex")
        assertEquals("Alex", s.selectedAccount()?.username)
        s.select("Steve_01")
        assertEquals("Steve_01", s.selectedAccount()?.username)
        s.remove("Steve_01")
        assertEquals("Alex", s.selectedAccount()?.username)
    }

    @Test
    fun rejectsBadAndDuplicateNames() {
        val s = store()
        assertFailsWith<IllegalArgumentException> { s.addOffline("ab") }
        assertFailsWith<IllegalArgumentException> { s.addOffline("bad name") }
        s.addOffline("Steve")
        assertFailsWith<IllegalArgumentException> { s.addOffline("steve") }
    }

    @Test
    fun offlineUuidIsStable() {
        val a = store().addOffline("Steve").uuid
        val b = store().addOffline("Steve").uuid
        assertEquals(a, b)
    }
}
