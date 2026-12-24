package com.nivy.paymentnotifications

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface PhoneBindings {
    @Binds
    fun bindPhoneApps(apps: AndroidPhoneApps): PhoneApps

    @Binds
    fun bindPhonePages(pages: AndroidPhonePages): PhonePages
}
