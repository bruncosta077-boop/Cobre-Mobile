package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MobileLibraryRangeTest {
    @Test fun opensAndSeeksKnownLengthStreams() {
        assertEquals(MobileByteRange(0, 999, false), mobileByteRange(null, 1000))
        assertEquals(MobileByteRange(400, 999, true), mobileByteRange("bytes=400-", 1000))
        assertEquals(MobileByteRange(900, 999, true), mobileByteRange("bytes=-100", 1000))
        assertEquals(MobileByteRange(750, 999, true), mobileByteRange("bytes=750-1200", 1000))
        assertEquals(0L, mobileByteRange(null, 0)?.length)
    }

    @Test fun rejectsInvalidAndMultipleRanges() {
        for (value in listOf("bytes=10-8", "bytes=1000-", "bytes=-0", "bytes=-", "bytes=0-2,4-6", "bytes=0-9999999999999999999")) {
            assertNull(value, mobileByteRange(value, 1000))
        }
    }
}
