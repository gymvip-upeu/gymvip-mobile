package com.gymvip.mobile.features.receipts

import com.gymvip.mobile.domain.model.MoneyPen
import com.gymvip.mobile.domain.model.OrderPaymentReceipt
import kotlin.test.*

class ReceiptPresentationTest {
    private val receipt = OrderPaymentReceipt("test", "P-100", "Gimnasio", "Sede", "2026-12-02T02:30:00Z",
        MoneyPen(15900), MoneyPen(15900), "VERIFICADO", false, "SANDBOX", emptyList())

    @Test fun verificationDateIsDisplayedInLimaIncludingPreviousDay() {
        assertEquals("01/12/2026 · 21:30 (Lima)", receiptDate(receipt.verifiedAtUtc))
        assertEquals("Fecha no disponible", receiptDate("not-a-date"))
    }
    @Test fun refundedOrUnknownPaymentCannotBePresentedAsVerified() {
        assertEquals("Pago verificado", receipt.paymentLabel())
        assertEquals("Pago devuelto", receipt.copy(paymentStatus = "DEVUELTO").paymentLabel())
        assertFalse(receipt.copy(paymentStatus = "NEW_STATUS").paymentLabel().contains("verificado"))
        assertEquals("Consulta tu pedido", receipt.copy(pickupStatus = "UNKNOWN").pickupLabel())
    }
    @Test fun downloadNameContainsNoPathOrCustomerIdentityAndRetainsPdfExtension() {
        assertEquals("GYM-VIP-Constancia-P-100.pdf", receiptFilename("P-100"))
        val filename = receiptFilename("../../folder:\\order?" + "x".repeat(150))
        assertFalse(filename.contains('/'))
        assertFalse(filename.contains('\\'))
        assertTrue(filename.endsWith(".pdf"))
        assertTrue(filename.length <= 83)
        assertEquals("GYM-VIP-Constancia-pedido.pdf", receiptFilename("..."))
    }
    @Test fun internalDisclaimerAndSandboxMethodRemainExplicit() {
        assertTrue(receipt.internalDisclaimer().contains("No es boleta ni factura"))
        assertEquals("Aviso del servidor", receipt.copy(disclaimer = "Aviso del servidor").internalDisclaimer())
        assertEquals("Mercado Pago · prueba", receipt.copy(paymentMethod = "MERCADOPAGO_SANDBOX").methodLabel())
    }
}
