package io.github.andreygladkov.inknotes.vault

sealed interface VaultFile {
    val path: String
    val documentId: String
}
