package com.madhumangal.core.security

import com.madhumangal.core.pluginapi.security.CredentialVault
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt binding exposing Keystore/Tink CredentialVault across modules. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {

    @Binds
    @Singleton
    abstract fun bindCredentialVault(impl: TinkCredentialVault): CredentialVault
}
