package net.jucent.createbattlecreatures.combat;

import java.util.*;
import net.minecraft.server.level.ServerLevel;

public final class FormationRoutes {
    private FormationRoutes(){}
    private static final Map<ServerLevel,FormationRouteCache> worlds=new WeakHashMap<>();
    public static FormationRouteCache get(ServerLevel world){return worlds.computeIfAbsent(world,key->new FormationRouteCache());}
}
