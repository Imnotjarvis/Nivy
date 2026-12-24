package com.nivy.data.insights

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nivy.base.threading.DispatchersProvider
import com.nivy.data.datastore.DatastoreKeys.InsightsChat
import com.nivy.data.datastore.DatastoreKeys.InsightsKey
import com.nivy.data.datastore.DatastoreKeys.InsightsKeyIv
import com.nivy.data.datastore.DatastoreKeys.InsightsLastAnswer
import com.nivy.data.datastore.DatastoreKeys.InsightsModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What Insights keeps on the phone: the person's OpenRouter key, sealed by [KeyCipher], the model
 * it asks, and the chat. In the app's DataStore under keys of their own, which a backup
 * never carries and Delete everything clears ([clear]).
 */
@Singleton
class InsightsSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val cipher: KeyCipher,
    private val dispatchers: DispatchersProvider,
) {
    /** Whether a key is kept, as it changes: Insights shows in quick access while one is. */
    val keyAdded: Flow<Boolean> = dataStore.data.map { it[InsightsKey] != null }.distinctUntilChanged()

    /** The OpenRouter model asked, its whole id, as it changes. */
    val model: Flow<String> = dataStore.data.map { it[InsightsModel] ?: DefaultModel }.distinctUntilChanged()

    /**
     * The chat, as it changes; null before the first question, once it's cleared, and when what's kept
     * doesn't read, as another version's may not. Read only when it has changed, as it can be long.
     */
    val chat: Flow<SavedChat?> = dataStore.data.map { it[InsightsChat] }
        .distinctUntilChanged()
        .map { kept -> kept?.let { decode(SavedChat.serializer(), it) } }
        .flowOn(dispatchers.default)

    /**
     * Keeps [key], sealed, in place of any kept before: true once it's kept, false when the
     * Keystore wouldn't seal it, and nothing changed.
     */
    suspend fun saveKey(key: String): Boolean {
        val sealed = withContext(dispatchers.io) {
            try {
                cipher.seal(key.trim().toByteArray(Charsets.UTF_8))
            } catch (_: GeneralSecurityException) {
                // The Keystore refused: nothing is kept, rather than the key in clear.
                null
            }
        } ?: return false
        dataStore.edit {
            it[InsightsKey] = sealed.ciphertext.base64()
            it[InsightsKeyIv] = sealed.iv.base64()
        }
        return true
    }

    /**
     * The key kept, opened; null without one, or when it can't be opened, as on a new phone the
     * file was moved to without the Keystore's key: then it's removed, to be added again.
     */
    suspend fun key(): String? {
        val prefs = dataStore.data.first()
        val ciphertext = prefs[InsightsKey] ?: return null
        val plain = sealedOrNull(ciphertext, prefs[InsightsKeyIv])?.let { sealed ->
            withContext(dispatchers.io) { cipher.open(sealed) }
        }
        if (plain == null) removeKey()
        return plain?.toString(Charsets.UTF_8)
    }

    /** Removes the key, and the Keystore's key that sealed it. */
    suspend fun removeKey() {
        dataStore.edit {
            it.remove(InsightsKey)
            it.remove(InsightsKeyIv)
        }
        withContext(dispatchers.io) { cipher.forget() }
    }

    /** Asks [id] from now on; the default once it's blank. */
    suspend fun setModel(id: String) {
        val model = id.trim()
        dataStore.edit { if (model.isEmpty()) it.remove(InsightsModel) else it[InsightsModel] = model }
    }

    /** Keeps [chat] in place of the one before. */
    suspend fun saveChat(chat: SavedChat) {
        dataStore.edit {
            // Written out in its turn, so that a chat cleared right after stays cleared.
            it[InsightsChat] = withContext(dispatchers.default) {
                Format.encodeToString(SavedChat.serializer(), chat)
            }
            it.remove(InsightsLastAnswer)
        }
    }

    /** Forgets the chat. */
    suspend fun clearChat() {
        dataStore.edit {
            it.remove(InsightsChat)
            it.remove(InsightsLastAnswer)
        }
    }

    // The last answer alone, as Insights' page keeps it until it's a chat: these two go with SavedAnswer
    // then (JsonAnswer.kt), and the key they keep it under stays, to be removed above.

    /** The last answer, as it changes; null before the first, or once it's cleared. */
    val lastAnswer: Flow<SavedAnswer?> = dataStore.data
        .map { prefs ->
            // One kept by an older version may have no sentence: as good as none.
            prefs[InsightsLastAnswer]?.let { decode(SavedAnswer.serializer(), it) }?.takeIf { it.lines.isNotEmpty() }
        }
        .distinctUntilChanged()

    /** Keeps [answer] as the last one. */
    suspend fun saveAnswer(answer: SavedAnswer) {
        dataStore.edit { it[InsightsLastAnswer] = Format.encodeToString(SavedAnswer.serializer(), answer) }
    }

    /**
     * Forgets the key, the model and the chat, as Delete everything does, and the Keystore's key with
     * them.
     */
    suspend fun clear() {
        dataStore.edit {
            it.remove(InsightsKey)
            it.remove(InsightsKeyIv)
            it.remove(InsightsModel)
            it.remove(InsightsChat)
            it.remove(InsightsLastAnswer)
        }
        withContext(dispatchers.io) { cipher.forget() }
    }

    // What was kept, as it was sealed; null when part of it is missing or isn't Base64.
    private fun sealedOrNull(ciphertext: String, iv: String?): Sealed? = try {
        iv?.let { Sealed(ciphertext.fromBase64(), it.fromBase64()) }
    } catch (_: IllegalArgumentException) {
        null
    }

    // What was kept, null when it doesn't read.
    private fun <T> decode(serializer: KSerializer<T>, json: String): T? = try {
        Format.decodeFromString(serializer, json)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    companion object {
        /** The model asked until another is chosen. */
        const val DefaultModel = "mistralai/mistral-5-flash"

        /**
         * A model's short name, as Insights and Settings show it: its id's last part, "fast-model"
         * of "acme/fast-model".
         */
        fun shortName(model: String): String = model.substringAfterLast('/')

        private val Format = Json { ignoreUnknownKeys = true }
    }
}

private fun ByteArray.base64(): String = Base64.getEncoder().encodeToString(this)

private fun String.fromBase64(): ByteArray = Base64.getDecoder().decode(this)
