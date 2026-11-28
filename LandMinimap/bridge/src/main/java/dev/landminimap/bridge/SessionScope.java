package dev.landminimap.bridge;
import java.util.Objects;
import java.util.UUID;
/** Immutable server-owned scope; a token is not an authentication credential. */
record SessionScope(UUID world,UUID clan,UUID token){
    static SessionScope update(SessionScope old,UUID world,UUID clan){
        if(old!=null&&old.matches(world,clan,old.token))return old;
        return new SessionScope(world,clan,UUID.randomUUID());
    }
    boolean matches(UUID currentWorld,UUID currentClan,UUID supplied){
        return world.equals(currentWorld)&&Objects.equals(clan,currentClan)&&token.equals(supplied);
    }
}
