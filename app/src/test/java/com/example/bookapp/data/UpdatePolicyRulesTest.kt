package com.example.bookapp.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdatePolicyRulesTest {
    @Test
    fun newerVersionIsOptionalWhenNoForceFlagAndCurrentVersionIsSupported() {
        val result = UpdatePolicyRules.evaluate(
            currentVersionCode = 10,
            updateVersionCode = 12,
            minSupportedVersion = 8,
            forceUpdate = false
        )
        assertTrue(result.updateAvailable)
        assertFalse(result.mandatory)
    }

    @Test
    fun forceUpdateFlagMakesNewerVersionMandatory() {
        val result = UpdatePolicyRules.evaluate(10, 12, 8, true)
        assertTrue(result.updateAvailable)
        assertTrue(result.mandatory)
    }

    @Test
    fun minimumSupportedVersionMakesOlderInstallationsMandatoryToUpdate() {
        val result = UpdatePolicyRules.evaluate(7, 12, 9, false)
        assertTrue(result.updateAvailable)
        assertTrue(result.mandatory)
    }

    @Test
    fun currentVersionAtMinimumBoundaryIsNotForcedByMinimumVersion() {
        val result = UpdatePolicyRules.evaluate(9, 12, 9, false)
        assertTrue(result.updateAvailable)
        assertFalse(result.mandatory)
    }

    @Test
    fun unsupportedInstalledVersionCannotBeReportedAsUpToDate() {
        assertThrows(IllegalArgumentException::class.java) {
            UpdatePolicyRules.evaluate(7, 7, 9, false)
        }
    }

    @Test
    fun invalidMinimumVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            UpdatePolicyRules.evaluate(7, 6, 8, false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            UpdatePolicyRules.evaluate(7, 10, -1, false)
        }
    }
}
