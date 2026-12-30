package com.desk.dashboard

import com.desk.dashboard.system.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun comparesNumberByNumber() {
        assertTrue(Updates.newer("1.2.0", "1.1.0"))
        assertTrue(Updates.newer("1.10", "1.9.3"))
        assertTrue(Updates.newer("1.1.1", "1.1"))
        assertFalse(Updates.newer("1.1.0", "1.1"))
        assertFalse(Updates.newer("1.1.0", "1.2.0")) // a build ahead of the last release
    }

    @Test fun readsTheVersionFromTheTag() {
        assertEquals("1.2.0", Updates.version("""{"tag_name":"v1.2.0","name":"Deskdash 1.2.0","assets":[]}"""))
        assertNull(Updates.version("""{"message":"Not Found"}"""))
        assertNull(Updates.version("""{"tag_name":"nightly"}"""))
        assertNull(Updates.version("<html>"))
    }
}
