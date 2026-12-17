package com.nivy.data.datastore

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

object DatastoreKeys {
    fun nivyFeature(key: String): Preferences.Key<Boolean> {
        return booleanPreferencesKey("feature_$key")
    }

    // Insights' own (InsightsSettings). A backup carries only the settings it names, so never
    // these, and Delete everything clears them with the rest of the DataStore.

    /** The person's OpenRouter key, sealed by the Keystore's key, in Base64. */
    val InsightsKey: Preferences.Key<String> = stringPreferencesKey("insights_key")

    /** The IV that opens [InsightsKey], in Base64. */
    val InsightsKeyIv: Preferences.Key<String> = stringPreferencesKey("insights_key_iv")

    /** The OpenRouter model Insights asks, when one other than the default was chosen. */
    val InsightsModel: Preferences.Key<String> = stringPreferencesKey("insights_model")

    /** The last answer, as Insights shows it, in JSON. */
    val InsightsLastAnswer: Preferences.Key<String> = stringPreferencesKey("insights_last_answer")
}
