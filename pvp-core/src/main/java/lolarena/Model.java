package lolarena;
import java.nio.*;
/** Arena 0.5 catalog: four accepted, three experimental candidates and one archived model. */
final class Model {
static int size() { return pvp.ModelCatalog.size(); }
private final float[] w=new float[187];
Model(int agent) {
var bytes=ByteBuffer.wrap(pvp.ModelCatalog.bytes(agent)).order(ByteOrder.LITTLE_ENDIAN);
if(bytes.remaining()!=w.length*4) throw new IllegalArgumentException("Invalid model");
for(int i=0;i<w.length;i++) { w[i]=bytes.getFloat(); if(!Float.isFinite(w[i])) throw new IllegalArgumentException("Invalid weight"); }
}
String fingerprint() {
try { var b=ByteBuffer.allocate(w.length*4).order(ByteOrder.LITTLE_ENDIAN); for(float x:w) b.putFloat(x); return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(b.array())); }
catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
}
int action(float[] state) {
if(state.length!=10) throw new IllegalArgumentException("Invalid state");
for(float x:state) if(!Float.isFinite(x)) return 0;
float[] h=new float[8];
for(int j=0;j<8;j++) {
float x=w[80+j];
for(int k=0;k<10;k++) x+=w[j*10+k]*state[k];
h[j]=Math.max(0,x);
}
int best=0; float value=Float.NEGATIVE_INFINITY;
for(int a=0;a<11;a++) {
float q=w[176+a];
for(int j=0;j<8;j++) q+=w[88+a*8+j]*h[j];
if(q>value) { value=q; best=a; }
}
return best;
}
}
