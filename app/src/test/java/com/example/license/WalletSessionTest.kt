package com.example.license

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [WalletSessionTest.Storage::class])
class WalletSessionTest {
    @Implements(LicenseStorage::class)
    class Storage {
        @Implementation fun readLicenseKey(context: Context): String = "test-key"
    }

    @Test fun oldDiskBalanceIsIgnoredAndOnlyCurrentServerDataIsShown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("credits_server_cache", Context.MODE_PRIVATE)
        prefs.edit().putString("verified_key_scope", CreditsClient.scope("test-key"))
            .putString("account_id", "2").putString("account_name", "Ana")
            .putInt("balance", 400).apply()
        assertNull(CreditsClient.confirmedBalance(context))
        assertEquals("Ana", CreditsClient.readCached(context)?.displayName)
        val revision = CreditsClient.cacheUpdates.value
        val wallet = JSONObject().put("accountId", "2").put("balance", 37)
        CreditsClient.receiveAccount(context, "test-key", wallet, revision)
        assertEquals(37, CreditsClient.confirmedBalance(context))
        assertFalse(prefs.contains("balance"))
        CreditsClient.receiveAccount(context, "test-key", wallet.put("balance", 400), revision)
        assertEquals(37, CreditsClient.confirmedBalance(context))
        CreditsClient.clearConfirmation()
        assertNull(CreditsClient.readCached(context)?.balance)
        assertEquals("Ana", CreditsClient.readCached(context)?.displayName)
    }
}
