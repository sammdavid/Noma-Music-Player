package com.example.noma.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingFlowTest {

    @Test
    fun nextPageAdvancesAndClampsAtGetStarted() {
        assertEquals(OnboardingFlow.PAGE_PERMISSIONS, OnboardingFlow.nextPage(OnboardingFlow.PAGE_WELCOME))
        assertEquals(OnboardingFlow.PAGE_GET_STARTED, OnboardingFlow.nextPage(OnboardingFlow.PAGE_PERMISSIONS))
        assertEquals(OnboardingFlow.PAGE_GET_STARTED, OnboardingFlow.nextPage(OnboardingFlow.PAGE_GET_STARTED))
    }

    @Test
    fun previousPageStepsBackAndClampsAtWelcome() {
        assertEquals(OnboardingFlow.PAGE_WELCOME, OnboardingFlow.previousPage(OnboardingFlow.PAGE_WELCOME))
        assertEquals(OnboardingFlow.PAGE_WELCOME, OnboardingFlow.previousPage(OnboardingFlow.PAGE_PERMISSIONS))
        assertEquals(OnboardingFlow.PAGE_PERMISSIONS, OnboardingFlow.previousPage(OnboardingFlow.PAGE_GET_STARTED))
    }

    @Test
    fun warnsWhenContinuingWithoutAudioAccess() {
        assertTrue(OnboardingFlow.shouldWarnBeforeContinuing(audioGranted = false))
        assertFalse(OnboardingFlow.shouldWarnBeforeContinuing(audioGranted = true))
    }
}
