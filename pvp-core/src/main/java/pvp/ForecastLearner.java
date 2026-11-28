package pvp;
import java.util.Arrays;
import java.util.Locale;
/** Diagnostic-only online mixture of three existing scalar forecast models.
 * Score each prediction using its saved value before updating from the outcome.
 * No game actions, inference on remote players, or persistent learned weights. */
public final class ForecastLearner {
private static final double ETA=.5,UNIFORM=.03;
private final double[][] weights=new double[3][3];
private final long[] count=new long[3];
private final double[] squared=new double[3];
public ForecastLearner() { reset(); }
public void reset() {
for(var row:weights) Arrays.fill(row,1.0/3);
Arrays.fill(count,0); Arrays.fill(squared,0);
}
private static boolean valid(double v) { return Double.isFinite(v) && v>=0 && v<=128; }
public double forecast(int horizon,double still,double linear,double tracker) {
if(!valid(still) || !valid(linear) || !valid(tracker)) return Double.NaN;
var w=weights[horizon];
return w[0]*still+w[1]*linear+w[2]*tracker;
}
private static double factor(double error) { return Math.exp(-ETA*Math.min(4,error*error)); }
public void observe(int horizon,double actual,double still,double linear,double tracker,double issued) {
if(!valid(actual) || !valid(still) || !valid(linear) || !valid(tracker) || !valid(issued)) return;
double error=actual-issued; squared[horizon]+=error*error; count[horizon]++;
var w=weights[horizon];
double a=w[0]*factor(actual-still),b=w[1]*factor(actual-linear),c=w[2]*factor(actual-tracker),sum=a+b+c;
w[0]=(1-UNIFORM)*a/sum+UNIFORM/3;
w[1]=(1-UNIFORM)*b/sum+UNIFORM/3;
w[2]=(1-UNIFORM)*c/sum+UNIFORM/3;
}
public long samples(int horizon) { return count[horizon]; }
public double rms(int horizon) { return count[horizon]==0?Double.NaN:Math.sqrt(squared[horizon]/count[horizon]); }
public double weight(int horizon,int model) { return weights[horizon][model]; }
public String report(int horizon) {
var w=weights[horizon];
return count[horizon]==0?"ensemble: insufficient samples":String.format(Locale.ROOT,"ensemble RMS=%.4f samples=%d weights[still,linear,tracker]=[%.3f,%.3f,%.3f]",rms(horizon),count[horizon],w[0],w[1],w[2]);
}
}
