package lolarena;
import java.util.Locale;
/** Observed health changes, not hit attribution or exact damage events. */
final class DuelTrace {
private static final int CAP=2400;
private final StringBuilder csv=new StringBuilder("tick,player_hp,bot_hp,center_distance\n");
private int samples,rows,lastTick=-1;
private double playerLoss,botLoss,distance,lastPlayer,lastBot;
void observe(int tick,double player,double bot,double separation) {
if(tick<=lastTick || !Double.isFinite(player) || !Double.isFinite(bot) || !Double.isFinite(separation) || player<0 || bot<0 || separation<0) return;
if(samples>0 && tick==lastTick+1) { playerLoss+=Math.max(0,lastPlayer-player); botLoss+=Math.max(0,lastBot-bot); }
lastTick=tick; lastPlayer=player; lastBot=bot; samples++; distance+=separation;
if(rows<CAP) { csv.append(tick).append(',').append(player).append(',').append(bot).append(',').append(separation).append('\n'); rows++; }
}
int samples() { return samples; }
int rows() { return rows; }
double playerLoss() { return playerLoss; }
double botLoss() { return botLoss; }
double averageDistance() { return samples==0?Double.NaN:distance/samples; }
String summary() { return String.format(Locale.ROOT,"samples=%d observed HP loss player=%.2f bot=%.2f mean distance=%.2f CSV rows=%d%s",samples,playerLoss,botLoss,averageDistance(),rows,samples>rows?" (truncated)":""); }
String csv() { return csv.toString(); }
}
