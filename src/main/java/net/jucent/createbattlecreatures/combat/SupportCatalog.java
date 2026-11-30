package net.jucent.createbattlecreatures.combat;
import java.util.*;
public final class SupportCatalog {
    public record Type(String id,String translation,String icon){}
    private static final LinkedHashMap<String,Type> TYPES=new LinkedHashMap<>();
    static{register(new Type("create_battle_creatures:mechanical_bee","support.create_battle_creatures.gun_bee","create_battle_creatures:mechanical_bee"));}
    public static synchronized void register(Type type){if(TYPES.putIfAbsent(type.id,type)!=null)throw new IllegalArgumentException("Duplicate support family: "+type.id);}
    public static List<Type> values(){return List.copyOf(TYPES.values());}
    public static boolean contains(String id){return TYPES.containsKey(id);}
    static{register(new Type("create_battle_creatures:fluid_bee","support.create_battle_creatures.fluid_bee","create_battle_creatures:mechanical_bee"));}
    public static boolean fluid(String id){return id.equals("create_battle_creatures:fluid_bee");}
    static{register(new Type("create_battle_creatures:phantom_bomber","item.create_battle_creatures.phantom_bomber","create_battle_creatures:phantom_bomber"));register(new Type("create_battle_creatures:phantom_rocket","item.create_battle_creatures.phantom_rocket","create_battle_creatures:phantom_rocket"));}
    public static final String ALLAY="create_battle_creatures:mechanical_allay";
    static{register(new Type(ALLAY,"item.create_battle_creatures.mechanical_allay",ALLAY));}
    public static final String PARROT="create_battle_creatures:mechanical_parrot";
    static{register(new Type(PARROT,"item.create_battle_creatures.mechanical_parrot",PARROT));}
    public static final String GUARDIAN="create_battle_creatures:mechanical_guardian";
    static{register(new Type(GUARDIAN,"item.create_battle_creatures.mechanical_guardian",GUARDIAN));}
    public static final String GUARDIAN_BURST="create_battle_creatures:guardian_burst";
    public static final String GUARDIAN_SUSTAINED="create_battle_creatures:guardian_sustained";
    public static final String GUARDIAN_BREACHING="create_battle_creatures:guardian_breaching";
    static {
        register(new Type(GUARDIAN_BURST,"support.create_battle_creatures.guardian_burst",GUARDIAN));
        register(new Type(GUARDIAN_SUSTAINED,"support.create_battle_creatures.guardian_sustained",GUARDIAN));
        register(new Type(GUARDIAN_BREACHING,"support.create_battle_creatures.guardian_breaching",GUARDIAN));
    }
    public static int guardianMode(net.jucent.createbattlecreatures.guardian.GuardianAssembly assembly){return assembly.head()==0?0:7+assembly.head();}
    public static int guardianHead(String id){return switch(id){case GUARDIAN_BURST->1;case GUARDIAN_SUSTAINED->2;case GUARDIAN_BREACHING->3;default->0;};}
    public static Type guardianType(int head){return TYPES.get(switch(head){case 1->GUARDIAN_BURST;case 2->GUARDIAN_SUSTAINED;case 3->GUARDIAN_BREACHING;default->GUARDIAN;});}
    public static boolean matches(String id,int mode){if(id.equals(GUARDIAN))return mode>=8&&mode<=10;return contains(id)&&mode==switch(id){case GUARDIAN_BURST->8;case GUARDIAN_SUSTAINED->9;case GUARDIAN_BREACHING->10;case "create_battle_creatures:mechanical_parrot"->6;case "create_battle_creatures:mechanical_allay"->5;case "create_battle_creatures:fluid_bee"->2;case "create_battle_creatures:phantom_bomber"->3;case "create_battle_creatures:phantom_rocket"->4;default->1;};}
}
