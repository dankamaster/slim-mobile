package org.slim.mobile
import org.junit.Test
import org.junit.Assert.*
class RulesTest {
    @Test fun channels() { assertEquals("telegram",Rules.channel("org.telegram.messenger")); assertEquals("max",Rules.channel("ru.oneme.app")); assertNull(Rules.channel("com.bank.fake")) }
    @Test fun numbers() { assertEquals("+79991234567",Rules.normalize("phone","+7 (999) 123-45-67")); assertEquals("",Rules.normalize("phone","123")); assertEquals("+79991234567",Rules.normalize("phone","8 999 123 45 67")) }
    @Test fun titles() { assertTrue(Rules.matchTitle("Recruiter","Recruiter")); assertFalse(Rules.matchTitle("Recruiter","Recruiter group")); assertFalse(Rules.matchTitle("",null)) }
    @Test fun ids() { assertTrue(Rules.caseId("JOB-001")); assertFalse(Rules.caseId("")); assertFalse(Rules.caseId("name surname")) }
    @Test fun evidenceContracts() {
        assertTrue(Rules.validEvent("telegram","notification",1,"notification",null))
        assertFalse(Rules.validEvent("phone","notification",1,"notification",null))
        assertFalse(Rules.validEvent("telegram","hired",1,"notification",null))
        assertTrue(Rules.validEvent("max","hired",1,"manual",null))
        assertTrue(Rules.validEvent("phone","call_in",1,"call_log",0))
        assertFalse(Rules.validEvent("phone","call_in",1,"call_log",-1))
        assertFalse(Rules.validEvent("phone","call_out",1,"call_log",86401))
        assertFalse(Rules.validEvent("phone","call_out",4102444800000L,"call_log",1))
    }
}
