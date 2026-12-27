package com.nivy.domain.di

import com.nivy.data.backup.BaseCurrencyOnRestore
import com.nivy.domain.features.Features
import com.nivy.domain.features.NivyFeatures
import com.nivy.domain.notification.AndroidReaderOnPhone
import com.nivy.domain.notification.ReaderOnPhone
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface NivyCoreBindingsModule {
    @Binds
    fun bindFeatures(features: NivyFeatures): Features

    @Binds
    fun bindReaderOnPhone(reader: AndroidReaderOnPhone): ReaderOnPhone

    @Binds
    fun bindBaseCurrencyOnRestore(amounts: BaseCurrencyAmountsUseCase): BaseCurrencyOnRestore
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface FeaturesEntryPoint {
    fun getFeatures(): Features
}
