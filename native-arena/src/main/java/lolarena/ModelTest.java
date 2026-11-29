package lolarena;
public final class ModelTest {
public static void main(String[] args) {
for(int i=0;i<4;i++) {
var m=new Model(i);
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
