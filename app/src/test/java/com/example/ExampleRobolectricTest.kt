package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FirestoreRestClient
import com.example.data.TournamentRepository
import com.example.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read app name from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Okwin eSports", appName)
  }

  @Test
  fun `vip and individual item ownership respect expiry timestamps`() {
    val futureIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis() + 86_400_000L)
    val pastIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis() - 86_400_000L)

    val activeVipUser = UserProfile(vipExpiryIso = futureIso)
    val expiredVipUser = UserProfile(vipExpiryIso = pastIso)
    assertTrue(TournamentRepository.isVipActive(activeVipUser))
    assertFalse(TournamentRepository.isVipActive(expiredVipUser))

    val itemUser =
      UserProfile(
        purchasedItems = listOf("gold_crown", "blue_tick"),
        purchasedItemExpiries = mapOf("gold_crown" to futureIso, "blue_tick" to pastIso),
      )
    assertTrue(TournamentRepository.ownsItem(itemUser, "gold_crown"))
    assertFalse(TournamentRepository.ownsItem(itemUser, "blue_tick"))
    assertFalse(TournamentRepository.ownsItem(itemUser, "avatar_upload"))
  }
}
