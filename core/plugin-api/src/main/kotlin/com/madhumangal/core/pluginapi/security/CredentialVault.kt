package com.madhumangal.core.pluginapi.security

/** Contract for Keystore/Tink encrypted storage of API keys, HF tokens, and LAN secrets. */
interface CredentialVault {
    suspend fun putSecret(alias: String, plaintext: String): Result<Unit>
    suspend fun getSecret(alias: String): Result<String?>
    suspend fun deleteSecret(alias: String): Result<Unit>
    suspend fun hasSecret(alias: String): Boolean
}

/** Standardized secret aliases stored inside CredentialVault. */
object SecretAliases {
    const val CLOUD_GEMINI_API_KEY = "cloud_gemini_api_key"
    const val HUGGING_FACE_TOKEN = "hugging_face_token"
    const val LAN_PC_AUTH_TOKEN = "lan_pc_auth_token"
    const val OPENAI_API_KEY = "openai_api_key"
    const val ASK_CACHE_HMAC_KEY = "ask_cache_hmac_key"
}
