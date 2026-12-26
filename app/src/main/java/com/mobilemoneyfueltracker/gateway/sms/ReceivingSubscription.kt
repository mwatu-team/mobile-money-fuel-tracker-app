package com.mobilemoneyfueltracker.gateway.sms

// Only transport metadata attached to this delivery is evidence of the receiving SIM.
internal fun receivingSubscriptionId(current: Any?, legacy: Any?): Int? {
    val values = listOfNotNull(current, legacy).map {
        val id = when (it) {
            is Int -> it.toLong()
            is Long -> it
            else -> return null
        }
        if (id !in 1L until Int.MAX_VALUE.toLong()) return null
        id.toInt()
    }
    return values.distinct().singleOrNull()
}
