package net.jucent.createbattlecreatures.parrot;

import com.google.gson.*;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.minecraft.world.phys.Vec3;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class ParrotPose {
    public record State(double ticks,boolean resting,float landing,double mouth,double kick,double headYaw,double headPitch){}
    public record Delta(Vec3 position,Vec3 rotation){}
    private record Frame(double time,Vec3 value){}
    private record Clip(double length,Map<String,Map<String,List<Frame>>> tracks){}
    private static final Map<String,Clip> CLIPS=load();
    public static State state(MechanicalBee bee,double partial,double kick){return new State(bee.level().getGameTime()+partial,bee.restingPose(),bee.landingProgress((float)partial),bee.parrotMouth(),kick,bee.parrotHeadYaw(),bee.parrotHeadPitch());}
    private static Map<String,Clip> load(){
        try(var stream=ParrotPose.class.getResourceAsStream("/assets/create_battle_creatures/models/entity/parrot_animations.json")){
            if(stream==null)throw new IllegalStateException("Missing parrot animations");
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();var result=new HashMap<String,Clip>();
            for(var entry:json.entrySet()){
                var raw=entry.getValue().getAsJsonObject();var tracks=new HashMap<String,Map<String,List<Frame>>>();
                for(var node:raw.getAsJsonObject("tracks").entrySet()){
                    var channels=new HashMap<String,List<Frame>>();for(var channel:node.getValue().getAsJsonObject().entrySet()){
                        var frames=new ArrayList<Frame>();for(var value:channel.getValue().getAsJsonArray()){
                            var a=value.getAsJsonArray();frames.add(new Frame(a.get(0).getAsDouble(),new Vec3(a.get(1).getAsDouble(),a.get(2).getAsDouble(),a.get(3).getAsDouble())));
                        }channels.put(channel.getKey(),List.copyOf(frames));
                    }tracks.put(node.getKey(),Map.copyOf(channels));
                }result.put(entry.getKey(),new Clip(raw.get("length").getAsDouble(),Map.copyOf(tracks)));
            }return Map.copyOf(result);
        }catch(IOException e){throw new IllegalStateException("Parrot pose",e);}
    }
    private static Vec3 sample(String clip,String node,String channel,double time){
        var c=CLIPS.get(clip);var frames=c.tracks.getOrDefault(node,Map.of()).get(channel);if(frames==null||frames.isEmpty())return Vec3.ZERO;
        if(time<=frames.getFirst().time)return frames.getFirst().value;
        for(int i=1;i<frames.size();i++){var a=frames.get(i-1);var b=frames.get(i);if(time<=b.time)return a.value.lerp(b.value,(time-a.time)/Math.max(.000001,b.time-a.time));}
        return frames.getLast().value;
    }
    public static Delta delta(String node,State state){
        double t=(state.ticks/20)%CLIPS.get("hover").length;
        double fold=CLIPS.get("fold_wings").length;
        Vec3 r=sample(state.resting?"fold_wings":"hover",node,"rotation",state.resting?fold:t);
        Vec3 p=sample(state.resting?"fold_wings":"hover",node,"position",state.resting?fold:t);
        if(!state.resting&&state.landing>0){r=r.lerp(sample("fold_wings",node,"rotation",fold),state.landing);p=p.scale(1-state.landing);}
        if(node.startsWith("jaw_upper_"))r=r.add(25*state.mouth,0,0);
        if(node.startsWith("jaw_lower_"))r=r.add(-24*state.mouth,0,0);
        if(node.startsWith("chassis_")){r=r.add(1.4*state.kick,0,.4*state.kick);p=p.add(0,0,.25*state.kick);}
        if(node.startsWith("head_鹦鹉头"))r=r.add(-state.headPitch-.6*state.kick,-state.headYaw,0);
        if(node.startsWith("mouth_emitter_"))p=p.add(0,0,.1*state.kick);
        if(node.startsWith("tail_阶梯尾羽"))r=r.add(-.7*state.kick,0,0);
        return new Delta(p,r);
    }
}
