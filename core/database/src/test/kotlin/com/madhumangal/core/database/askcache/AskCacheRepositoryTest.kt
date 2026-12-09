package com.madhumangal.core.database.askcache

import android.content.Context
import androidx.room.Room
import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.data.AppDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AskCacheRepositoryTest {

    private class FakeVault : CredentialVault {
        private val store = mutableMapOf<String, String>()
        override suspend fun putSecret(alias: String, plaintext: String): Result<Unit> {
            store[alias] = plaintext
            return Result.success(Unit)
        }
        override suspend fun getSecret(alias: String): Result<String?> = Result.success(store[alias])
        override suspend fun deleteSecret(alias: String): Result<Unit> {
            store.remove(alias)
            return Result.success(Unit)
        }
        override suspend fun hasSecret(alias: String): Boolean = store.containsKey(alias)
    }

    private lateinit var db: AppDatabase
    private lateinit var repo: AskCacheRepository

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AskCacheRepository(db.askCacheDao(), AskCacheHmacSigner(FakeVault()))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun missCreatesApprovedWhenAutoAddTrueAndPendingWhenFalse() = runTest {
        val pending = repo.storeMissEntry("market list", "Tomatoes and milk", autoApprove = false)
        assertNotNull(pending)
        assertEquals(AskCacheEntity.APPROVAL_PENDING_CONFIRMATION, pending!!.approvalState)
        assertNull(repo.lookupBestMatch("market list"))

        val approved = repo.storeMissEntry("urgent tasks", "Call doctor", autoApprove = true)
        assertNotNull(approved)
        assertEquals(AskCacheEntity.APPROVAL_APPROVED, approved!!.approvalState)

        val hit = repo.lookupBestMatch("urgent tasks")
        assertNotNull(hit)
        assertEquals(1, hit!!.entity.hitCount)
    }

    @Test
    fun unhelpfulVotesAutoDemoteEntryToRejected() = runTest {
        val entry = repo.storeMissEntry("morning alarm", "Set for 7 AM", autoApprove = true)!!
        val afterDown = repo.voteHelpful(entry.id, isHelpful = false)!!
        assertEquals(1, afterDown.helpfulDownCount)
        assertEquals(AskCacheEntity.APPROVAL_REJECTED, afterDown.approvalState)
        assertNull(repo.lookupBestMatch("morning alarm"))
    }

    @Test
    fun searchEscapesLikeWildcardsAndSimilarityTesterHasNoSideEffects() = runTest {
        repo.storeMissEntry("discount 50% off", "Use code SAVE50", autoApprove = true)
        repo.storeMissEntry("discount 500 off", "Regular price", autoApprove = true)

        val literalPercent = repo.searchEntries("50%")
        assertEquals(1, literalPercent.size)
        assertEquals("discount 50% off", literalPercent.first().canonicalQuery)

        val simResult = repo.testLiveSimilarity("discount 50% off", topK = 2)
        assertEquals(2, simResult.candidates.size)
        assertEquals(0, simResult.candidates.first().entity.hitCount)
    }
}
