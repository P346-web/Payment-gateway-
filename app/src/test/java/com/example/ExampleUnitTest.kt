package com.example

import com.example.data.FirestoreRestClient
import com.example.data.TournamentRepository
import com.example.model.PaymentGatewayConfig
import com.example.model.PaymentOrderStatus
import com.example.model.UserProfile
import com.example.ui.components.isImageUrlOrDataUri
import com.example.ui.components.resolveImageModel
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun vipAndIndividualItemOwnershipRespectExpiry() {
    val futureIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis() + 86_400_000L)
    val pastIso = FirestoreRestClient.formatIsoUtc(System.currentTimeMillis() - 86_400_000L)

    assertTrue(TournamentRepository.isVipActive(UserProfile(vipExpiryIso = futureIso)))
    assertFalse(TournamentRepository.isVipActive(UserProfile(vipExpiryIso = pastIso)))

    val itemUser =
      UserProfile(
        purchasedItems = listOf("gold_crown", "blue_tick"),
        purchasedItemExpiries = mapOf("gold_crown" to futureIso, "blue_tick" to pastIso),
      )
    assertTrue(TournamentRepository.ownsItem(itemUser, "gold_crown"))
    assertFalse(TournamentRepository.ownsItem(itemUser, "blue_tick"))
    assertFalse(TournamentRepository.ownsItem(itemUser, "avatar_upload"))
  }

  @Test
  fun timestampParsingHandlesIsoAndSeconds() {
    val ms = TournamentRepository.parseMillis("2026-12-08T08:00:00.000Z")
    assertTrue(ms > 0L)
    assertEquals(1700000000000L, TournamentRepository.parseMillis(1700000000L))
  }

  @Test
  fun paymentOrderStatusMappingCoversAllGatewayStates() {
    assertEquals(PaymentOrderStatus.SUCCESS, PaymentOrderStatus.fromRaw("success"))
    assertEquals(PaymentOrderStatus.SUCCESS, PaymentOrderStatus.fromRaw("Approved"))
    assertEquals(PaymentOrderStatus.VERIFYING, PaymentOrderStatus.fromRaw("pending"))
    assertEquals(PaymentOrderStatus.CANCELLED, PaymentOrderStatus.fromRaw("cancelled"))
    assertEquals(PaymentOrderStatus.FAILED, PaymentOrderStatus.fromRaw("rejected"))
    assertEquals(PaymentOrderStatus.EXPIRED, PaymentOrderStatus.fromRaw("expired"))
    assertEquals(PaymentOrderStatus.CREATED, PaymentOrderStatus.fromRaw("unknown_status"))

    assertTrue(PaymentOrderStatus.SUCCESS.isTerminal)
    assertTrue(PaymentOrderStatus.CANCELLED.isTerminal)
    assertTrue(PaymentOrderStatus.FAILED.isTerminal)
    assertFalse(PaymentOrderStatus.VERIFYING.isTerminal)
  }

  @Test
  fun paymentGatewayConfigHasSafeDefaults() {
    val cfg = PaymentGatewayConfig()
    assertTrue(cfg.enabled)
    assertEquals("", cfg.gatewayUrl)
    assertEquals("Okwin Own Gateway", cfg.provider)
    assertEquals(300, cfg.timeoutSeconds)
    assertTrue(cfg.allowManualUtrFallback)
  }

  @Test
  fun utrValidationAndNormalizationChecks() {
    assertTrue(TournamentRepository.isValidUtr("4123 4567 8901"))
    assertEquals("412345678901", TournamentRepository.normalizeUtr(" 4123 4567 8901 "))
    assertFalse(TournamentRepository.isValidUtr("12345"))
    assertFalse(TournamentRepository.isValidUtr("41234567890A"))
  }

  @Test
  fun imageUrlNormalizationHandlesCommonAdminFormats() {
    assertNull(resolveImageModel("   "))
    assertEquals(
      "https://i.ibb.co/PGcLFL1n/1000266360.png",
      resolveImageModel("  https://i.ibb.co/PGcLFL1n/1000266360.png  "),
    )
    assertEquals(
      "https://cdn.example.com/banner.jpg",
      resolveImageModel("//cdn.example.com/banner.jpg"),
    )
    assertEquals(
      "https://drive.google.com/uc?export=view&id=1AbCdEfGhIjK",
      resolveImageModel("https://drive.google.com/file/d/1AbCdEfGhIjK/view?usp=sharing"),
    )
    assertTrue(isImageUrlOrDataUri("https://example.com/a.png"))
    assertTrue(isImageUrlOrDataUri("data:image/png;base64,AAAA"))
    assertFalse(isImageUrlOrDataUri("👦"))
  }
}
