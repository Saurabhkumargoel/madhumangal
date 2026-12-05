package com.madhumangal

import androidx.room.Room
import com.madhumangal.core.database.Migration5To6
import com.madhumangal.core.database.Migration6To7
import com.madhumangal.core.database.PendingLlmJob
import com.madhumangal.core.database.PendingLlmJobDao
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.llm.LlmCapabilities
import com.madhumangal.core.pluginapi.llm.LlmMessage
import com.madhumangal.core.pluginapi.llm.LlmRequest
import com.madhumangal.core.pluginapi.llm.LlmRoute
import com.madhumangal.core.pluginapi.llm.LlmRuntimeConfigProvider
import com.madhumangal.core.pluginapi.llm.PrivacyTier
import com.madhumangal.core.security.TinkCredentialVault
import com.madhumangal.data.AppDatabase
import com.madhumangal.plugins.llm.router.HybridLlmRouter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = MadhumangalApplication::class)
class AppColdLaunchSmokeTest {

    @Test(timeout = 30_000)
    fun coldLaunchBootsApplicationAndVaultRoundTripsWithoutThrowing() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as MadhumangalApplication
        assertNotNull(app.pluginRegistry)
        assertNotNull(app.eventBus)
        assertNotNull(app.credentialVault)
        assertNotNull(app.preferencesRepository)

        val directVault = TinkCredentialVault(app)
        val alias = "smoke_test_alias"
        assertTrue(directVault.putSecret(alias, "smoke_value").isSuccess)
        assertEquals("smoke_value", directVault.getSecret(alias).getOrNull())
        assertTrue(directVault.deleteSecret(alias).isSuccess)
        assertNull(directVault.getSecret(alias).getOrNull())

        assertTrue(app.credentialVault.putSecret(alias, "app_vault_value").isSuccess)
        assertEquals("app_vault_value", app.credentialVault.getSecret(alias).getOrNull())
        app.credentialVault.deleteSecret(alias)
        Unit
    }

    @Test(timeout = 30_000)
    fun networkSecurityConfigsParseWithZeroWildcardOrCidrDomains() {
        val xmlPaths = listOf(
            "src/main/res/xml/network_security_config.xml",
            "src/debug/res/xml/network_security_config.xml"
        )
        val factory = DocumentBuilderFactory.newInstance()
        for (relPath in xmlPaths) {
            val file = listOf(File(relPath), File("app", relPath)).firstOrNull { it.exists() }
            assertNotNull("Missing XML file $relPath", file)
            val doc = factory.newDocumentBuilder().parse(file!!)
            assertEquals("network-security-config", doc.documentElement.tagName)
            val nodes = doc.getElementsByTagName("domain")
            val domains = (0 until nodes.length).map { nodes.item(it).textContent.trim() }
            assertNoWildcardOrCidr(domains, relPath)
        }
    }

    @Test(timeout = 30_000)
    fun appDatabaseAndMigration5To6OpenCleanly() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as MadhumangalApplication
        assertEquals(5, Migration5To6.MIGRATION_5_6.startVersion)
        assertEquals(6, Migration5To6.MIGRATION_5_6.endVersion)
        assertEquals(6, Migration6To7.MIGRATION_6_7.startVersion)
        assertEquals(7, Migration6To7.MIGRATION_6_7.endVersion)

        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .addMigrations(Migration5To6.MIGRATION_5_6, Migration6To7.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()
        try {
            assertTrue(db.speakerProfileDao().getAllList().isEmpty())
            assertTrue(db.pendingLlmJobDao().getByStatus(PendingLlmJob.STATUS_PENDING).isEmpty())
            assertNotNull(db.audioSegmentDao())
        } finally {
            db.close()
        }
    }

    @Test(timeout = 30_000)
    fun hybridLlmRouterAndLlmContractsAreCompatible() = runBlocking {
        val emptyDao = object : PendingLlmJobDao {
            private val countFlow = MutableStateFlow(0)
            override suspend fun upsert(job: PendingLlmJob) = Unit
            override suspend fun getById(id: String): PendingLlmJob? = null
            override suspend fun getByStatus(status: String): List<PendingLlmJob> = emptyList()
            override fun getPendingCountFlow(): Flow<Int> = countFlow
            override suspend fun updateStatus(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
            override suspend fun incrementRetry(id: String, status: String, lastError: String?, updatedAtMs: Long) = Unit
            override suspend fun deleteCompletedBefore(beforeMs: Long) = Unit
            override suspend fun deleteById(id: String) = Unit
        }
        val config = object : LlmRuntimeConfigProvider {
            override suspend fun geminiFastModel(): String = "gemini-3.5-flash-lite"
            override suspend fun geminiSynthesisModel(): String = "gemini-3.8-flash"
            override suspend fun lanEndpointUrl(): String = ""
            override suspend fun lanModelName(): String = "qwen2.5:7b"
            override suspend fun routeOrder(): List<LlmRoute> = listOf(LlmRoute.LOCAL_LLM, LlmRoute.LAN_PC)
        }
        val router = HybridLlmRouter(
            pluginRegistry = PluginRegistry(emptySet()),
            runtimeConfigProvider = config,
            pendingLlmJobDao = emptyDao
        )
        val caps = LlmCapabilities(maxContextTokens = 4096, supportsJsonMode = true, estimatedRamMb = 1024, isOnDevice = true)
        assertTrue(caps.isOnDevice)

        val request = LlmRequest(
            messages = listOf(LlmMessage(role = "user", content = "smoke")),
            modelId = "local-test",
            privacyTier = PrivacyTier.LOCAL_ONLY
        )
        val result = router.routeAndComplete(request)
        assertTrue(result.isFailure)
    }

    private fun assertNoWildcardOrCidr(domains: List<String>, source: String) {
        for (domain in domains) {
            assertFalse("Wildcard domain '$domain' in $source", domain.contains("*"))
            assertFalse("CIDR domain '$domain' in $source", domain.contains("/"))
            assertFalse("Blank domain in $source", domain.isBlank())
        }
    }
}
