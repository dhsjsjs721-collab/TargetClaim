package lolarena;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.*;
import net.fabricmc.loader.api.FabricLoader;
/** Bounded worker, no game entities or mutable trace retained by the IO task. */
final class DuelExport {
private static final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(4),r->{var t=new Thread(r,"lol-duel-export");t.setDaemon(true);return t;});
static void submit(int agent,String hash,String reason,DuelTrace trace) {
if(trace.samples()==0) return;
String summary="Native Arena 0.6 | model="+agent+" | SHA256="+hash+"\nEnd: "+reason+"\n"+trace.summary()+"\nObserved consecutive health decreases only; not hit counts or causal damage.\n";
String csv=trace.csv(); Path dir=FabricLoader.getInstance().getGameDir().resolve("logs").resolve("lol-duels");
String id=UUID.randomUUID().toString();
try { worker.execute(()->{
try { Files.createDirectories(dir); Files.writeString(dir.resolve(id+".txt"),summary); Files.writeString(dir.resolve(id+".csv"),csv); }
catch(java.io.IOException | RuntimeException ex) { System.err.println("Native duel export: "+ex); }
}); } catch(RejectedExecutionException ex) { System.err.println("Native duel export queue full"); }
}
private DuelExport() {}
}
