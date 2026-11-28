package dev.landminimap.bridge;
import java.util.UUID;
public final class ScopeSelfTest {
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        UUID world=UUID.randomUUID(),nether=UUID.randomUUID(),clan=UUID.randomUUID(),other=UUID.randomUUID();
        SessionScope first=SessionScope.update(null,world,clan);
        check(first.matches(world,clan,first.token()),"valid");
        check(!first.matches(world,other,first.token()),"foreign clan");
        check(!first.matches(nether,clan,first.token()),"foreign world");
        check(!first.matches(world,clan,UUID.randomUUID()),"stale token");
        check(SessionScope.update(first,world,clan)==first,"stable token");
        SessionScope moved=SessionScope.update(first,nether,clan);
        check(!moved.matches(nether,clan,first.token()),"world rotation");
        SessionScope left=SessionScope.update(moved,nether,null);
        check(!left.matches(nether,null,moved.token()),"leave rotation");
        SessionScope rejoined=SessionScope.update(left,nether,clan);
        check(!rejoined.matches(nether,clan,moved.token()),"rejoin rotation");
        check(!SessionScope.update(null,world,clan).token().equals(first.token()),"reconnect rotation");
        System.out.println("PASS: 9 session-scope checks");
    }
}
