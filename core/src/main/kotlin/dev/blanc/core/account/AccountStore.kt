package dev.blanc.core.account

import dev.blanc.core.launch.Account
import dev.blanc.core.model.BlancJson
import kotlinx.serialization.Serializable
import java.io.File

/**
 * A saved account. Only "offline" exists today. A Microsoft account type can be added later by
 * adding fields (refresh token, expiry) and handling `type == "microsoft"` in [AccountStore.selectedAccount].
 */
@Serializable
data class StoredAccount(val type: String = "offline", val name: String, val uuid: String)

@Serializable
data class AccountsFile(val selected: String? = null, val accounts: List<StoredAccount> = emptyList())

/** Keeps the account list in one JSON file inside the app's private storage. */
class AccountStore(private val file: File) {

    fun load(): AccountsFile {
        if (!file.isFile) return AccountsFile()
        return runCatching {
            BlancJson.decodeFromString(AccountsFile.serializer(), file.readText())
        }.getOrDefault(AccountsFile())
    }

    private fun save(data: AccountsFile) {
        file.parentFile?.mkdirs()
        file.writeText(BlancJson.encodeToString(AccountsFile.serializer(), data))
    }

    /** Adds an offline profile and selects it. Throws IllegalArgumentException with a readable message. */
    fun addOffline(name: String): StoredAccount {
        val n = name.trim()
        require(NAME.matches(n)) { "Name must be 3-16 letters, digits or _" }
        val data = load()
        require(data.accounts.none { it.name.equals(n, ignoreCase = true) }) { "This account already exists" }
        val account = StoredAccount("offline", n, Account.offline(n).uuid)
        save(AccountsFile(selected = n, accounts = data.accounts + account))
        return account
    }

    fun remove(name: String) {
        val data = load()
        val rest = data.accounts.filter { it.name != name }
        val selected = if (data.selected == name) rest.firstOrNull()?.name else data.selected
        save(AccountsFile(selected = selected, accounts = rest))
    }

    fun select(name: String) {
        val data = load()
        if (data.accounts.any { it.name == name }) save(data.copy(selected = name))
    }

    /** The account to launch with, or null when none was added yet. */
    fun selectedAccount(): Account? {
        val data = load()
        val s = data.accounts.firstOrNull { it.name == data.selected } ?: data.accounts.firstOrNull() ?: return null
        return Account(username = s.name, uuid = s.uuid)
    }

    private companion object {
        val NAME = Regex("^[A-Za-z0-9_]{3,16}$")
    }
}
