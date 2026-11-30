package lolarena;
public final class ModelTest {
public static void main(String[] args) {
String[] expected={"21ced4750d3590ad061874bc2c6cd08e604fe12c264122074f5b0568593ce3ae","388131688438c3c94e1c5103419573e3092289179c59c435de1450fe3ae4ffee","fb7362ca538c7e02bed49054553d2080b60ca26efb9039cf3b7acff0e4349b0e","ae8f93b89c634055ce68f4542275a7b3ca3777a097c50d3145910317a949dd6d","97d2e965ef3b3ec88e7da8ba8ed5425634a80450406b4695b5166eaafb1b4069","c72b07d8dafdbed760219bd63581dd50b3af8add31bd92f0b7252e9909ccfaf7","5704788882c3c93c4bca320cb270f55c5db917466526d0828038e731076a6090","7b013da69deb0df1ec38e13e67b234eee379b5f8e21525d11e4eec5e4e3e52b4"};
for(int i=0;i<Model.size();i++) {
var m=new Model(i);
if(!expected[i].equals(m.fingerprint())) throw new AssertionError("Model hash "+i);
for(int k=0;k<100;k++) {
float[] x=new float[10];
for(int j=0;j<10;j++) x[j]=(k+j)%9/8f;
int a=m.action(x);
if(a<0 || a>=11 || a!=m.action(x)) throw new AssertionError("Model action");
}
}
var trace=new DuelTrace();
trace.observe(0,20,20,4);
trace.observe(1,18,19,3);
trace.observe(2,19,18,2);
if(trace.samples()!=3 || trace.playerLoss()!=2 || trace.botLoss()!=2 || Math.abs(trace.averageDistance()-3)>1e-9) throw new AssertionError("Duel trace");
trace.observe(2,0,0,1);
trace.observe(3,Double.NaN,1,1);
if(trace.samples()!=3) throw new AssertionError("Invalid trace accepted");
for(int i=3;i<3000;i++) trace.observe(i,19,18,3);
if(trace.samples()!=3000 || trace.rows()!=2400) throw new AssertionError("Trace bound");
System.out.println("Eight model hash and inference tests; bounded duel trace tests passed");
}
}
