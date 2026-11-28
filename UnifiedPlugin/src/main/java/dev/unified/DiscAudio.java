package dev.unified;

import com.sedmelluq.discord.lavaplayer.player.*;
import com.sedmelluq.discord.lavaplayer.track.*;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioFrame;
import com.sedmelluq.discord.lavaplayer.format.Pcm16AudioDataFormat;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Jukebox;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One bounded audio session per jukebox. All world and session-map access is on the server thread. */
final class DiscAudio implements VoicechatPlugin {
private final UnifiedPlugin host;
private final NamespacedKey discKey;
private final Map<Location,Session> sessions=new HashMap<>();
private DefaultAudioPlayerManager manager;
private volatile VoicechatServerApi api;
private BukkitTask monitor;
private static final int MAX_SESSIONS=4;
private static final long LOAD_LIMIT=30_000L, TRACK_LIMIT=20*60_000L;
private static final short[] SILENCE=new short[960];

DiscAudio(UnifiedPlugin host,NamespacedKey discKey){this.host=host;this.discKey=discKey;}
@Override public String getPluginId(){return "minecraftunified_disc";}
@Override public void registerEvents(EventRegistration r){
r.registerEvent(VoicechatServerStartedEvent.class,e->api=e.getVoicechat());
r.registerEvent(VoicechatServerStoppedEvent.class,e->api=null);
}
void enable(){
BukkitVoicechatService service=Bukkit.getServicesManager().load(BukkitVoicechatService.class);
if(service==null)throw new IllegalStateException("voicechat service unavailable");
manager=new DefaultAudioPlayerManager();
manager.getConfiguration().setOutputFormat(new Pcm16AudioDataFormat(1,48000,960,false));
manager.registerSourceManager(new YoutubeAudioSourceManager());
service.registerPlugin(this);
monitor=Bukkit.getScheduler().runTaskTimer(host,this::check,10L,10L);
host.getLogger().info("DiscAudio: YouTube source registered; awaiting voice chat server");
}
private void message(UUID player,String text){Player p=Bukkit.getPlayer(player);if(p!=null)p.sendMessage("§6Media §8» §r"+text);}
private boolean valid(Session s){
World w=s.key.getWorld();if(w==null||!w.isChunkLoaded(s.key.getBlockX()>>4,s.key.getBlockZ()>>4))return false;
if(!(s.key.getBlock().getState() instanceof Jukebox j))return false;
var m=j.getRecord().getItemMeta();
return m!=null&&s.url.equals(m.getPersistentDataContainer().get(discKey,PersistentDataType.STRING));
}
boolean play(Block block,String url,Player owner){
VoicechatServerApi current=api;if(current==null||manager==null)return false;
Location key=block.getLocation();Session old=sessions.get(key);if(old!=null)stop(old,null);
if(sessions.size()>=MAX_SESSIONS){message(owner.getUniqueId(),"§cВсе музыкальные каналы заняты.");return false;}
if(!(block.getState() instanceof Jukebox j))return false;
LocationalAudioChannel channel=current.createLocationalAudioChannel(UUID.randomUUID(),current.fromServerLevel(block.getWorld()),current.createPosition(key.getX()+.5,key.getY()+.5,key.getZ()+.5));
if(channel==null)return false;
channel.setDistance(32F);
Session s=new Session(key,url,owner.getUniqueId(),manager.createPlayer(),channel);
s.player.setVolume(65);sessions.put(key,s);j.stopPlaying();
message(s.owner,"§7Загрузка аудио YouTube…");
try{manager.loadItemOrdered(s,url,new AudioLoadResultHandler(){
@Override public void trackLoaded(AudioTrack track){main(()->start(s,track));}
@Override public void playlistLoaded(AudioPlaylist playlist){main(()->stop(s,"§cНужна отдельная видеозапись."));}
@Override public void noMatches(){main(()->stop(s,"§cЗапись недоступна."));}
@Override public void loadFailed(FriendlyException ex){host.getLogger().warning("YouTube disc load: "+ex.getMessage());main(()->stop(s,"§cYouTube не отдал аудио. Попробуй другую ссылку."));}
});}catch(RuntimeException ex){stop(s,"§cНе удалось загрузить запись.");}
return true;
}
private void main(Runnable r){if(host.isEnabled())Bukkit.getScheduler().runTask(host,r);}
private void start(Session s,AudioTrack track){
if(sessions.get(s.key)!=s||!valid(s)){stop(s,null);return;}
if(track.getInfo().isStream||track.getDuration()>TRACK_LIMIT){stop(s,"§cЗаписи должны быть не длиннее 20 минут, без прямых эфиров.");return;}
VoicechatServerApi current=api;if(current==null){stop(s,"§cГолосовой чат недоступен.");return;}
try{
s.encoder=current.createEncoder();
s.output=current.createAudioPlayer(s.channel,s.encoder,()->pcm(s));
s.output.setOnStopped(()->{s.closeEncoder();main(()->stop(s,null));});
s.player.startTrack(track,false);s.started=System.currentTimeMillis();s.output.startPlaying();
message(s.owner,"§aВоспроизведение: "+track.getInfo().title);
}catch(RuntimeException|LinkageError ex){host.getLogger().warning("Disc audio start: "+ex);stop(s,"§cНе удалось запустить звук.");}
}
private short[] pcm(Session s){
if(s.closed.get())return null;
AudioFrame frame=s.player.provide();if(frame==null)return s.player.getPlayingTrack()==null?null:SILENCE;
byte[] b=frame.getData();if(b.length!=1920)return SILENCE;
short[] out=new short[960];for(int i=0;i<out.length;i++)out[i]=(short)((b[i*2]&255)|(b[i*2+1]<<8));return out;
}
private void check(){
long now=System.currentTimeMillis();
for(Session s:new ArrayList<>(sessions.values())){
if(api==null||!valid(s)){stop(s,null);continue;}
if(s.started==0&&now-s.created>LOAD_LIMIT){stop(s,"§cYouTube не ответил вовремя.");continue;}
if(s.started!=0&&(now-s.started>TRACK_LIMIT+30_000||s.output!=null&&s.output.isStopped()))stop(s,null);
}
}
private void stop(Session s,String reason){
if(sessions.get(s.key)!=s)return;
sessions.remove(s.key);s.closed.set(true);
try{if(s.output!=null)s.output.stopPlaying();}finally{
s.player.destroy();if(s.output==null||!s.output.isStarted())s.closeEncoder();
s.channel.flush();
}
if(reason!=null)message(s.owner,reason);
}
void disable(){
if(monitor!=null)monitor.cancel();
for(Session s:new ArrayList<>(sessions.values()))stop(s,null);
if(manager!=null){manager.shutdown();manager=null;}api=null;
}
private static final class Session {
final Location key;final String url;final UUID owner;
final com.sedmelluq.discord.lavaplayer.player.AudioPlayer player;
final LocationalAudioChannel channel;
final long created=System.currentTimeMillis();
final AtomicBoolean closed=new AtomicBoolean(),encoderClosed=new AtomicBoolean();
long started;
OpusEncoder encoder;
de.maxhenkel.voicechat.api.audiochannel.AudioPlayer output;
Session(Location key,String url,UUID owner,com.sedmelluq.discord.lavaplayer.player.AudioPlayer player,LocationalAudioChannel channel){this.key=key;this.url=url;this.owner=owner;this.player=player;this.channel=channel;}
void closeEncoder(){if(encoder!=null&&encoderClosed.compareAndSet(false,true))encoder.close();}
}
}
