package com.deadrater.vitaflow.lab

import org.junit.Assert.*
import org.junit.Test

class UpdateAssetTest {
    @Test fun onlyVersionedApkIsAccepted() {
        assertEquals(1003, parseAssetCode("vitaflow-lab-1003.apk"))
        assertNull(parseAssetCode("app-debug.apk"))
        assertNull(parseAssetCode("vitaflow-lab-2.apk.zip"))
        assertNull(parseAssetCode("vitaflow-lab-9999999999999999.apk"))
    }
}
