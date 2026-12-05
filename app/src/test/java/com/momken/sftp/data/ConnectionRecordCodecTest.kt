package com.momken.sftp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionRecordCodecTest {
    @Test fun roundTripsCredentialsAndKeyMaterialWithDelimitersAndUnicode() {
        val record = SavedSftpConnection("id-1", "موقعي\tprod", "host.example", 2222, "user", "p@ss\nword", "cHJpdmF0ZS1rZXk=", "pass phrase")
        assertEquals(listOf(record), ConnectionRecordCodec.decode(ConnectionRecordCodec.encode(listOf(record))))
    }

    @Test fun emptyStoreDecodesToNoConnections() {
        assertTrue(ConnectionRecordCodec.decode(byteArrayOf()).isEmpty())
    }

    @Test fun roundTripsMultipleProfiles() {
        val records = listOf(
            SavedSftpConnection("1", "one", "host1", 22, "u1", "p1", "", ""),
            SavedSftpConnection("2", "two", "host2", 2222, "u2", "", "a2V5", "phrase")
        )
        assertEquals(records, ConnectionRecordCodec.decode(ConnectionRecordCodec.encode(records)))
    }
}
