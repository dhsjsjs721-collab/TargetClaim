package dev.unified.test;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class TestPolicyTest {
    @Test void gatewayNeverSandbox(){assertFalse(TestPolicy.sandbox(TestPolicy.Role.GATEWAY,true,"land_test","land_test"));}
    @Test void explicitIsolation(){assertFalse(TestPolicy.sandbox(TestPolicy.Role.SANDBOX,false,"land_test","land_test"));assertFalse(TestPolicy.sandbox(TestPolicy.Role.SANDBOX,true,"world","world"));assertFalse(TestPolicy.sandbox(TestPolicy.Role.SANDBOX,true,"land_test","world"));assertTrue(TestPolicy.sandbox(TestPolicy.Role.SANDBOX,true,"land_test","land_test"));}
    @Test void names(){assertTrue(TestPolicy.serverName("test"));assertFalse(TestPolicy.serverName("127.0.0.1:25565"));assertFalse(TestPolicy.serverName("../test"));}
    @Test void modes(){assertEquals(1,TestPolicy.mode("creative"));assertEquals(3,TestPolicy.mode("3"));assertEquals(-1,TestPolicy.mode("op"));}
    @Test void slots(){long h=4*3600000L;assertEquals(h,TestPolicy.nextSlot(0,h));assertEquals(2*h,TestPolicy.nextSlot(h,h));assertEquals(h,TestPolicy.nextSlot(h-1,h));}
    @Test void cooldown(){assertTrue(TestPolicy.mayStart(100,0,60));assertFalse(TestPolicy.mayStart(100,50,60));assertTrue(TestPolicy.mayStart(110,50,60));}
}
