package lolarena;
public final class ModelTest {
public static void main(String[] args) {
String[] expected={"21ced4750d3590ad061874bc2c6cd08e604fe12c264122074f5b0568593ce3ae","388131688438c3c94e1c5103419573e3092289179c59c435de1450fe3ae4ffee","fb7362ca538c7e02bed49054553d2080b60ca26efb9039cf3b7acff0e4349b0e","ae8f93b89c634055ce68f4542275a7b3ca3777a097c50d3145910317a949dd6d"};
for(int i=0;i<4;i++) {
var m=new Model(i);
if(!expected[i].equals(m.fingerprint())) throw new AssertionError("Model hash "+i);
for(int k=0;k<100;k++) {
float[] x=new float[10];
for(int j=0;j<10;j++) x[j]=(k+j)%9/8f;
int a=m.action(x);
if(a<0 || a>=11 || a!=m.action(x)) throw new AssertionError("Model action");
}
}
System.out.println("Four model decoding and inference tests passed");
}
}
