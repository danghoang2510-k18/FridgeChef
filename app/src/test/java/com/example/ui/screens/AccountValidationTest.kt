package com.example.ui.screens

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AccountValidationTest {
    @Test fun registrationRejectsMissingNameBadEmailWeakAndMismatchedPasswords() {
        assertNotNull(validRegistration(" ", "a@example.com", "password8", "password8"))
        assertNotNull(validRegistration("Nam", "invalid", "password8", "password8"))
        assertNotNull(validRegistration("Nam", "a@example.com", "short", "short"))
        assertNotNull(validRegistration("Nam", "a@example.com", "password8", "password9"))
        assertNull(validRegistration(" Nam ", " a@example.com ", "password8", "password8"))
    }
}
