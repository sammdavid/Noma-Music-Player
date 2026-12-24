package com.example.noma.acquire

import com.example.noma.data.acquire.AcquireNetworkPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AcquireNetworkPolicyTest {

    @Test
    fun warnsOnlyWhenMobileDataIsDisallowedAndNetworkIsMetered() {
        assertTrue(AcquireNetworkPolicy.shouldWarn(allowMobileData = false, isMetered = true))
        assertFalse(AcquireNetworkPolicy.shouldWarn(allowMobileData = false, isMetered = false))
        assertFalse(AcquireNetworkPolicy.shouldWarn(allowMobileData = true, isMetered = true))
        assertFalse(AcquireNetworkPolicy.shouldWarn(allowMobileData = true, isMetered = false))
    }
}
