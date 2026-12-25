package com.acfinder

import android.content.Context
import android.hardware.ConsumerIrManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface IrSender {
    val available: Boolean

    /** Sends the signal and returns null, or returns why it could not be sent. */
    suspend fun send(hz: Int, pattern: IntArray): String?
}

/** The phone's own infrared LED. */
class PhoneIrSender(context: Context) : IrSender {
    private val manager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    override val available = manager?.hasIrEmitter() == true

    // transmit() blocks until the last pulse is out, up to 0.6 s for the longest code.
    override suspend fun send(hz: Int, pattern: IntArray): String? = withContext(Dispatchers.IO) {
        try {
            manager?.transmit(hz, pattern) ?: return@withContext "This phone has no IR blaster."
            null
        } catch (e: RuntimeException) {
            "The phone refused to send this code (${e.message ?: e.javaClass.simpleName})."
        }
    }
}
