package com.deadrater.vitaflow.lab
import org.junit.Assert.*
import org.junit.Test
class ApprovalTest {
    private val a=AccessAccount("abc","test@example.com","approved",true)
    @Test fun offlineApprovalIsBoundToAccountAndTime(){
        val cache=CachedApproval(a,1000L)
        assertFalse(usableApproval(cache,"abc",2000L)!!.admin)
        assertNull(usableApproval(cache,"other",2000L))
        assertNull(usableApproval(cache,"abc",1000L+OFFLINE_APPROVAL_MS+1))
        assertNull(usableApproval(cache,"abc",999L))
        assertNull(usableApproval(CachedApproval(a.copy(status="revoked"),1000L),"abc",2000L))
    }
}
