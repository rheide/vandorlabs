package com.vandorlabs.client;

import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Summarizes JFR execution samples from a scene profile by thread group: self time,
 * inclusive time, and the outermost/innermost Vandor Labs frames of each stack.
 * Usage: JfrSceneSummary recording.jfr [mcp_snapshot.zip] [vandor-frame-filter]
 */
public final class JfrSceneSummary {
    private static final Map<String,String> NAMES=new HashMap<>();
    private static final class Group {
        int samples;
        final Map<String,Integer> self=new HashMap<>(),inclusive=new HashMap<>(),outer=new HashMap<>(),inner=new HashMap<>(),vandorSelf=new HashMap<>();
        int vandor;
    }
    public static void main(String[] args) throws Exception {
        if(args.length>1)loadNames(args[1]);
        Map<String,Group> groups=new TreeMap<>();
        // Allocation samples on the client thread, weighted by the bytes each sample represents.
        Map<String,Long> allocClass=new HashMap<>(),allocSite=new HashMap<>(),allocVandor=new HashMap<>(),allocInner=new HashMap<>();long allocTotal=0;
        for(RecordedEvent event:RecordingFile.readAllEvents(Paths.get(args[0]))){
            String type=event.getEventType().getName();
            if(type.equals("jdk.ObjectAllocationInNewTLAB")||type.equals("jdk.ObjectAllocationOutsideTLAB")){
                RecordedThread t=event.getThread("eventThread");
                if(t==null||!"Client thread".equals(t.getJavaName())||event.getStackTrace()==null)continue;
                long bytes=type.endsWith("InNewTLAB")?event.getLong("tlabSize"):event.getLong("allocationSize");
                allocTotal+=bytes;
                allocClass.merge(event.getClass("objectClass").getName(),bytes,Long::sum);
                List<RecordedFrame> frames=event.getStackTrace().getFrames();
                String site=null,vandor=null,inner=null;
                for(RecordedFrame f:frames){String label=frame(f);if(site==null&&!label.startsWith("java.")&&!label.startsWith("sun."))site=label;if(label.startsWith("com.vandorlabs.")&&!label.contains("SceneProfile")){vandor=label;if(inner==null)inner=label+" <- "+site;}}
                if(inner!=null)allocInner.merge(inner,bytes,Long::sum);
                if(site!=null)allocSite.merge(site,bytes,Long::sum);
                if(vandor!=null)allocVandor.merge(vandor,bytes,Long::sum);
                continue;
            }
            if(!type.equals("jdk.ExecutionSample")&&!type.equals("jdk.NativeMethodSample"))continue;
            RecordedThread thread=event.getThread("sampledThread");
            String name=thread==null?"?":String.valueOf(thread.getJavaName());
            String key=name.equals("Client thread")?"client":name.startsWith("Chunk Batcher")?"chunk-batcher":name.equals("Server thread")?"server":"other";
            RecordedStackTrace stack=event.getStackTrace();
            if(stack==null)continue;
            List<RecordedFrame> frames=stack.getFrames();
            if(frames.isEmpty())continue;
            Group g=groups.computeIfAbsent(key,k->new Group());
            g.samples++;
            bump(g.self,frame(frames.get(0)));
            Set<String> seen=new HashSet<>();
            String outer=null,inner=null;
            for(RecordedFrame f:frames){
                String label=frame(f);
                if(seen.add(label))bump(g.inclusive,label);
                if(label.startsWith("com.vandorlabs.")){if(inner==null)inner=label;outer=label;}
            }
            if(outer!=null){g.vandor++;bump(g.outer,outer);bump(g.inner,inner);if(frame(frames.get(0)).startsWith("com.vandorlabs."))bump(g.vandorSelf,inner);}
        }
        if(allocTotal>0){
            System.out.printf(Locale.ROOT,"=== client allocation samples: %.1f MB sampled%n",allocTotal/1048576.0);
            printBytes("allocated class",allocClass,allocTotal,20);
            printBytes("first non-JDK allocation frame",allocSite,allocTotal,30);
            printBytes("outermost Vandor Labs frame",allocVandor,allocTotal,20);
            printBytes("innermost Vandor Labs frame <- allocation site",allocInner,allocTotal,25);
        }
        for(Map.Entry<String,Group> e:groups.entrySet()){
            Group g=e.getValue();
            System.out.printf(Locale.ROOT,"=== %s: %d samples, %.1f%% with Vandor Labs frames%n",e.getKey(),g.samples,100.0*g.vandor/Math.max(1,g.samples));
            print("self",g.self,g.samples,25);
            print("inclusive",g.inclusive,g.samples,45);
            print("outermost Vandor Labs frame (entry from other code)",g.outer,g.samples,30);
            print("innermost Vandor Labs frame",g.inner,g.samples,30);
        }
    }
    private static String frame(RecordedFrame f){
        String type=f.getMethod().getType().getName(),method=f.getMethod().getName();
        String mapped=NAMES.get(method);
        return type+"."+(mapped==null?method:mapped+"/"+method.replaceAll("^func_(\\d+)_.*$","$1"));
    }
    private static void bump(Map<String,Integer> map,String key){map.merge(key,1,Integer::sum);}
    private static void print(String title,Map<String,Integer> map,int total,int limit){
        System.out.println("-- "+title);
        map.entrySet().stream().sorted((a,b)->b.getValue()-a.getValue()).limit(limit)
                .forEach(x->System.out.printf(Locale.ROOT,"%6.2f%% %6d  %s%n",100.0*x.getValue()/Math.max(1,total),x.getValue(),x.getKey()));
    }
    private static void printBytes(String title,Map<String,Long> map,long total,int limit){
        System.out.println("-- "+title);
        map.entrySet().stream().sorted((a,b)->Long.compare(b.getValue(),a.getValue())).limit(limit)
                .forEach(x->System.out.printf(Locale.ROOT,"%6.2f%% %9.1f MB  %s%n",100.0*x.getValue()/Math.max(1,total),x.getValue()/1048576.0,x.getKey()));
    }
    private static void loadNames(String zip) throws Exception {
        try(ZipFile file=new ZipFile(zip)){
            ZipEntry entry=file.getEntry("methods.csv");
            if(entry==null)return;
            try(BufferedReader in=new BufferedReader(new InputStreamReader(file.getInputStream(entry),StandardCharsets.UTF_8))){
                String line;in.readLine();
                while((line=in.readLine())!=null){String[] p=line.split(",",3);if(p.length>=2)NAMES.put(p[0],p[1]);}
            }
        }
    }
    private JfrSceneSummary(){}
}
