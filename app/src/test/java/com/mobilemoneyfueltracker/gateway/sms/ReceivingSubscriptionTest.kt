package com.mobilemoneyfueltracker.gateway.sms

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReceivingSubscriptionTest {
    @Test fun acceptsOnlyConsistentDeliveryMetadata() {
        assertThat(receivingSubscriptionId(12, null)).isEqualTo(12)
        assertThat(receivingSubscriptionId(null, 4L)).isEqualTo(4)
        assertThat(receivingSubscriptionId(3, 3L)).isEqualTo(3)
        assertThat(receivingSubscriptionId(12, 4L)).isNull()
        assertThat(receivingSubscriptionId(null, null)).isNull()
        for (invalid in listOf(-1, 0, Int.MAX_VALUE, Long.MAX_VALUE, "4")) {
            assertThat(receivingSubscriptionId(4, invalid)).isNull()
        }
    }
}
