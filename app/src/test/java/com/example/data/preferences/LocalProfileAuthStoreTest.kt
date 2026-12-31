package com.example.data.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalProfileAuthStoreTest {
    private lateinit var context: Context
    private lateinit var store: LocalProfileAuthStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("strict_blocker_local_profile_auth", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        store = LocalProfileAuthStore(context)
    }

    @Test
    fun biometricUnlockCannotBeEnabledBeforePinExists() {
        store.setBiometricEnabled(true)

        assertFalse(store.isBiometricEnabled())
    }

    @Test
    fun biometricUnlockRequiresExplicitEnablementAndCanBeDisabled() {
        store.savePin("123456")
        assertFalse(store.isBiometricEnabled())

        store.setBiometricEnabled(true)
        assertTrue(store.isBiometricEnabled())

        store.setBiometricEnabled(false)
        assertFalse(store.isBiometricEnabled())
    }
}
