package com.okwin.gateway

import com.okwin.gateway.model.OrderStatus
import com.okwin.gateway.service.UpiAlertParser
import org.junit.Assert.*
import org.junit.Test

class GatewayParserTest {
  @Test
  fun parsesIncomingPhonePeAndGPayCreditsAccurately() {
    val phonePe =
      UpiAlertParser.parseNotification(
        packageName = "com.phonepe.app.business",
        title = "Money Received!",
        body = "You have received ₹250 from Rahul for OKW1733999888AABB. UTR: 501234567890",
      )
    assertNotNull(phonePe)
    assertEquals(250, phonePe!!.amount)
    assertEquals("501234567890", phonePe.utr)
    assertEquals("OKW1733999888AABB", phonePe.orderId)
    assertEquals("PhonePe Business", phonePe.appLabel)

    val gpay =
      UpiAlertParser.parseNotification(
        packageName = "com.google.android.apps.nbu.paisa.merchant",
        title = "Paid you Rs. 1,500",
        body = "Credited to Merchant@nyes UPI Ref 412345678901",
      )
    assertNotNull(gpay)
    assertEquals(1500, gpay!!.amount)
    assertEquals("412345678901", gpay.utr)
  }

  @Test
  fun ignoresDebitOtpAndFailedNotifications() {
    val debit =
      UpiAlertParser.parseNotification(
        packageName = "com.phonepe.app",
        title = "Money Sent",
        body = "₹500 debited from A/C and paid to Vendor",
      )
    assertNull(debit)

    val otp =
      UpiAlertParser.parseNotification(
        packageName = "com.google.android.apps.messaging",
        title = "Bank OTP",
        body = "Your OTP for ₹500 transaction is 123456",
      )
    assertNull(otp)
  }

  @Test
  fun orderStatusMappingAndActiveFlagsWork() {
    assertTrue(OrderStatus.fromRaw("Verifying").isActive)
    assertTrue(OrderStatus.fromRaw("Created").isActive)
    assertFalse(OrderStatus.fromRaw("Success").isActive)
    assertEquals(OrderStatus.CANCELLED, OrderStatus.fromRaw("canceled"))
    assertEquals(OrderStatus.FAILED, OrderStatus.fromRaw("rejected"))
  }
}
