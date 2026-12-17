package com.nivy.data.di

import com.nivy.data.insights.KeyCipher
import com.nivy.data.insights.KeystoreKeyCipher
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface InsightsModule {
    /** The OpenRouter key is sealed under a key the Android Keystore holds. */
    @Binds
    fun keyCipher(impl: KeystoreKeyCipher): KeyCipher
}
