package com.vandorlabs.neoforge.screen;
import com.vandorlabs.redstone.ChannelList;
import net.minecraft.nbt.*;
import java.util.*;
/** Immutable standalone control rows; configuration copies exclude active output ownership. */
public record NativeScreenControls(boolean enabled,String title,List<Row> rows) implements com.vandorlabs.screen.ScreenControlOverlay.Contents {
 public static final int STANDALONE_ROWS=8,HALF_ROWS=4,MAX_LABEL=24,MAX_TITLE=32,SLIDER_LABEL=11;
 public static final String DEFAULT_TITLE="REDSTONE CONTROL";
 public NativeScreenControls{Objects.requireNonNull(title);rows=List.copyOf(rows);if(rows.size()>STANDALONE_ROWS)throw new IllegalArgumentException("Too many standalone rows");}
 public record Row(String label,ChannelList channels,boolean slider,boolean pulse,int min,int max,int level,Map<Integer,Integer> levels,ChannelList latched,boolean active,long pulseUntil,boolean status) implements com.vandorlabs.screen.ScreenControlOverlay.Row {
  public Row(String label,ChannelList channels,boolean slider,boolean pulse,int min,int max,int level,Map<Integer,Integer> levels,ChannelList latched,boolean active,long pulseUntil){
   this(label,channels,slider,pulse,min,max,level,levels,latched,active,pulseUntil,false);
  }
  public int statusLevel(){return status?level:-1;}
  public Row{Objects.requireNonNull(label);Objects.requireNonNull(channels);Objects.requireNonNull(latched);levels=Map.copyOf(levels);}
  /** Pulse visibility follows its own deadline; the saved active field is ALL-bank feedback. */
  public boolean active(long now){return pulse?pulseUntil>0&&now<pulseUntil:active;}
  public int selectedSegment(){return com.vandorlabs.persistence.SignalControlData.stepForLevel(level,min,max);}
  public int segmentValue(int index){return com.vandorlabs.persistence.SignalControlData.levelForStep(index,min,max);}
  public int latchedLevel(int channel){return levels.getOrDefault(channel,latched.contains(channel)?15:0);}
  private void choices(CompoundTag tag){tag.putString("Label",label);tag.putIntArray("RedstoneChannels",channels.toArray());tag.putBoolean("Slider",slider);tag.putBoolean("Pulse",pulse);if(status)tag.putBoolean("Status",true);else tag.remove("Status");tag.putInt("Min",min);tag.putInt("Max",max);}
  private void saved(CompoundTag tag){choices(tag);ChannelList bank=channels.isEmpty()?ChannelList.of(levels.keySet().stream().mapToInt(Integer::intValue).toArray()).union(latched):channels;
   int[] values=new int[bank.size()];for(int i=0;i<values.length;i++)values[i]=latchedLevel(bank.get(i));
   if(bank.equals(channels))tag.remove("LevelChannels");else tag.putIntArray("LevelChannels",bank.toArray());
   tag.putIntArray("Levels",values);tag.putInt("Level",level);tag.putLong("PulseUntil",pulseUntil);tag.putIntArray("LatchedChannels",latched.toArray());tag.putBoolean("Active",active);}
 }
 private static boolean validText(String text,int length){if(text==null||text.length()>length)return false;for(int i=0;i<text.length();i++)if(Character.isISOControl(text.charAt(i))||text.charAt(i)=='\u00a7')return false;return true;}
 public static boolean validTitle(String title){return validText(title,MAX_TITLE);}public static boolean validLabel(String label){return validText(label,MAX_LABEL)&&!label.trim().isEmpty();}
 private static ChannelList channels(CompoundTag tag,String key,ChannelList fallback){if(!tag.contains(key,Tag.TAG_INT_ARRAY))return fallback;try{return ChannelList.of(tag.getIntArray(key));}catch(IllegalArgumentException malformed){return fallback;}}
 public static NativeScreenControls read(CompoundTag root,int standaloneCapacity){if(standaloneCapacity!=STANDALONE_ROWS&&standaloneCapacity!=HALF_ROWS&&standaloneCapacity!=6&&standaloneCapacity!=3)throw new IllegalArgumentException("Invalid standalone capacity");List<Row> rows=new ArrayList<>();ListTag list=root.getList("Rows",Tag.TAG_COMPOUND);for(int i=0;i<Math.min(STANDALONE_ROWS,list.size());i++){CompoundTag entry=list.getCompound(i);String label=entry.getString("Label");if(!validLabel(label))continue;ChannelList channels=channels(entry,"RedstoneChannels",ChannelList.EMPTY);boolean status=entry.getBoolean("Status"),pulse=!status&&entry.getBoolean("Pulse"),slider=!status&&!pulse&&entry.getBoolean("Slider");int max=entry.contains("Max",Tag.TAG_INT)?Math.max(3,Math.min(15,entry.getInt("Max"))):15,low=entry.getInt("Min"),min=Math.max(1,Math.min(max-2,low==0?5:low));ChannelList bank=channels.isEmpty()?channels(entry,"LevelChannels",channels):channels;
   int[] keys=entry.getIntArray(channels.isEmpty()?"LevelChannels":"RedstoneChannels"),saved=entry.getIntArray("Levels");
   Map<Integer,Integer> levels=new HashMap<>();
   for(int j=0;j<Math.min(Math.min(saved.length,keys.length),ChannelList.MAX_CHANNELS);j++)
    if(bank.contains(keys[j]))levels.put(keys[j],Math.max(0,Math.min(15,saved[j])));
   rows.add(new Row(label,channels,slider,pulse,min,max,Math.max(0,Math.min(15,entry.getInt("Level"))),status?Map.of():levels,status?ChannelList.EMPTY:channels(entry,"LatchedChannels",ChannelList.EMPTY).intersect(bank),!status&&entry.getBoolean("Active"),pulse?Math.max(0,entry.getLong("PulseUntil")):0,status));}if(rows.size()>standaloneCapacity)rows=new ArrayList<>(rows.subList(0,standaloneCapacity));return new NativeScreenControls(root.getBoolean("Enabled"),root.contains("Title",Tag.TAG_STRING)&&validTitle(root.getString("Title"))?root.getString("Title"):DEFAULT_TITLE,rows);}
 public static boolean validConfiguration(CompoundTag root){if(!validTitle(root.getString("Title")))return false;ListTag rows=root.getList("Rows",Tag.TAG_COMPOUND);if(rows.size()>STANDALONE_ROWS)return false;for(int i=0;i<rows.size();i++){CompoundTag row=rows.getCompound(i);if(!validLabel(row.getString("Label"))||row.getBoolean("Status")&&(row.getBoolean("Slider")||row.getBoolean("Pulse"))||row.getBoolean("Pulse")&&row.getBoolean("Slider"))return false;if(row.getBoolean("Slider")&&(row.getString("Label").length()>SLIDER_LABEL||row.getInt("Min")<0||row.getInt("Max")>15||row.getInt("Min")>row.getInt("Max")))return false;}return true;}
 public CompoundTag configuration(){CompoundTag root=new CompoundTag();root.putBoolean("Enabled",enabled);root.putString("Title",title);ListTag list=new ListTag();for(Row row:rows){CompoundTag entry=new CompoundTag();row.choices(entry);list.add(entry);}root.put("Rows",list);return root;}
 public void write(CompoundTag root){ListTag old=root.getList("Rows",Tag.TAG_COMPOUND),list=new ListTag();for(int i=0;i<rows.size();i++){CompoundTag entry=i<old.size()?old.getCompound(i).copy():new CompoundTag();rows.get(i).saved(entry);list.add(entry);}root.putBoolean("Enabled",enabled);root.putString("Title",title);root.put("Rows",list);}
 public static final class Saved{private final CompoundTag original;public final NativeScreenControls controls;public Saved(CompoundTag root,int standaloneCapacity){original=root.copy();controls=read(original,standaloneCapacity);}public CompoundTag unchanged(){return original.copy();}public CompoundTag edited(NativeScreenControls next){CompoundTag root=original.copy();if(!next.equals(controls))next.write(root);return root;}}
}
