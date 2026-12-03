package app.cobre.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectQueueTest {
    @Test fun carriesPositionAndDuplicateSlots() {
        val queue = ConnectQueue("host-a", listOf(7, 26, 7), 2, 123_456, true, false, 2)
        assertEquals(queue, ConnectQueue.parse(queue.json(), "host-a"))
        assertNull(ConnectQueue.parse(queue.json(), "host-b"))
        assertNull(ConnectQueue.parse(queue.json().put("index", 3), "host-a"))
        assertNull(ConnectQueue.parse(queue.json().put("positionMs", -1), "host-a"))
    }
}
