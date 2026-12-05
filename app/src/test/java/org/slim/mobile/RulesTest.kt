package org.slim.mobile
import org.junit.Test
import org.junit.Assert.*
class RulesTest {
    @Test fun channels() { assertEquals("telegram",Rules.channel("org.telegram.messenger")); assertEquals("max",Rules.channel("ru.oneme.app")); assertNull(Rules.channel("com.bank.fake")) }
    @Test fun numbers() { assertEquals("+79991234567",Rules.normalize("phone","+7 (999) 123-45-67")); assertEquals("",Rules.normalize("phone","123")); assertEquals("",Rules.normalize("phone","8 999 123 45 67")) }
    @Test fun titles() { assertTrue(Rules.matchTitle("Recruiter","Recruiter")); assertFalse(Rules.matchTitle("Recruiter","Recruiter group")); assertFalse(Rules.matchTitle("",null)) }
    @Test fun ids() { assertTrue(Rules.caseId("JOB-001")); assertFalse(Rules.caseId("")); assertFalse(Rules.caseId("name surname")) }
}
