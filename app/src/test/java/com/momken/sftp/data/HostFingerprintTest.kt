package com.momken.sftp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class HostFingerprintTest {
    @Test fun formatsKnownHostsEndpointWithPort() {
        assertEquals("example.com", HostFingerprint.knownHostsName("example.com", 22))
        assertEquals("[example.com]:2222", HostFingerprint.knownHostsName("example.com", 2222))
    }

    @Test fun fingerprintsUseSha256WithoutPadding() {
        assertEquals("SHA256:LPJNul+wow4m6DsqxbninhsWHlwfp0JecwQzYpOLmCQ", HostFingerprint.sha256("hello".toByteArray()))
    }
}
