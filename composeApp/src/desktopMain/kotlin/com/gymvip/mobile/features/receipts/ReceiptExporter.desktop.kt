package com.gymvip.mobile.features.receipts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.gymvip.mobile.domain.model.OrderPaymentReceipt

@Composable
actual fun rememberReceiptExporter(): ReceiptExporter = remember {
    object : ReceiptExporter {
        override val supported = false
        override suspend fun save(receipt: OrderPaymentReceipt): String? = null
    }
}
