package pvp;
import java.nio.*;
import java.util.Base64;
import java.security.MessageDigest;
import java.util.HexFormat;
/** Read-only archive of the Arena 0.4 gated models, for reproducible local research.
 * Not wired to client input, targeting, attack or movement. */
public final class ModelCatalog {
private static final String[] DATA={
"iHbKvoicsb7+kH++5iVVPhrnxr6YBUs9AYC2vVNSpb2f80C+ZzcYPnSfEsDOI8I+oyzMvgDj6z3cNSG+jBrOPYwdIzvG95g9u0eMPVkRMz1YMSLAPvZtvhPAhz4Qco2+yctqPlvSpz00Is49kIzBPYuF9jzOeqs9z8REPgAxbLt+sJY+EBZTPmrjjT90Z7e8N4wdvY2nEb2ox3W9GpghPv2bFr8UpZm+hha/vCWw6r3Esoo9KOBRPZY1uT6Bc82+VXSGPcxuIT6k1r4+6EEbPrDIO76HRZU/lbt2PqqHLj2SuxY+0J+EvVqUsj0LFIc+a6ilPkCjRr4j6BE+G+sDwPjgC0AyA2U85kZpvZrbJDwJ32M9Rzg+PkpBxz66l5m+jkLPPcK3iz/9KZm/8+EiPZEBw711/mI9j43uPW07cj6z+de8l4OfP8uFpj9uLQm/qk2EPdtKIbwj48w+Yh/APhCckb5KkEg/1exJv7SYej1ZomU+ETNvPip3O79CUhg/LdiAvpeKFj/LFhm/hAcuvs62Dr6kIeU+SsA7v/iq/T4225k+C04kP/7Za78PZKk9YtlDvnNQFj6lvlq/jH8OPwG0Tb65kSM/Wb4tv6sCHr1Z6ki+W66rPveoPr+Q4QI/KgDWveuOJj+7nDC/EvxMvRW+E75UE7I+AJRCv9dLBj/clTY+BA0oP22hML8PhEm9VGpxvi+Zsz5zS0O/JssFPyB1t7ybJSg/bTASvyIFGb5iiw0/2cPpPsyBOL+E1QA/Vp3zu5sT3z5vLl2/DBEbPtgtgbzM8jE+PwBivxnLBT8zjEw+wt6yP+rvur+8wY8/RxPCvTsWNL+koZy/IJUVP2Znjr64t00/UQRIv3c3iz7S6G6+C1GTPUHmWr9/Tvs+gTeZPrcz1T7ZB9W+1MmIveh6AT/R2ME+NBR0v/5pcT4cNYS9kCAHvlBJFD58dIi9DHN0vX+wWL1BSju+hs85PhF6JD/XNeI917cYPg==",
"Jkufv1BgmL6O//4+M5dTvykWFD/mCA0+TsUIviJerTxk904+RtTMPvBZkT14pu49b3A3vjQBrz/pbu2//6ymvBriCD2cFsw8CbQCPmbwRT5z5m+/7mUaP6F5EL+u0bu+laV0v7WRVT3Q74S+ErauPdcwEbzOlJW9/406PuAHeL4+Y106JrFlPV4fpb4JaoS+8XHWvS82GLwUSZ0+oB6IvIAYjTzy5Sy+JCozvotv0rzfOjk8UJwavhqXhb44WHy+6hD9Pex6AL7B1YY/Pj7NPhujmrzWXtk9YpbivWm//zxNEAE9damJvdq+E70VcQg/QG5Kvp/j677cW5s+h38XwIKY+j+CV1O9tAATPU5BHD1md+o932uOvVmBgL7Er3S/w3IFP4tpcb7kJqi9BMm7PhRyBb26Q5Q+uSSGvamUrj5kpNY9pha+Pnk9yD55Ji2+a/i1vUX3W78dQHE/qYBQvQvqDr7rphk/jyXsPosdFLzJhWY+vS8Bvhtvab+8pdu+tHruvqMoKz8I3eM9W5Atvj7VLL6d4zS+gHJpv0AEEL4qhNe+1GRWPxLttT5ZXnu9zIAyPQurgb7a83+/+Kufvj50nDzorUQ/ND3WPvSwfT7RkAA+IoSivmB+g79c+US/1qn4vgtKKj8JOv49ikRFPpd1QL4i5FS+n2tqv/Oj8r0Xfs++XBgpPyYh5rz5Dju9PzqyPeQqOb6jlWu/0KxOvraSYb++gBg/2Iy/PVLmjL7skG++sS48vfqrR7+lrq8+sOnOvryZGz+NVXq862eRu4zsPT5+n1q+XU6Hv/OtsL6/FOm+2Z4IP9RvsT78n5m9KHpiPn+d777rjGe//Y4Pvh2BO78wNig/MwaeP8CQCb7OEhS+D9GRv8NslL8Rx7++ZkGuvoAPEz+ZkUk9fuNZPjATaz6qq+O+sCxbv2YPdL6CaJk+qo2XPn+epD4mSro+FoyaPuF6nD6BzDQ+62zVPv6foz6AOAk/WaCFPg==",
"AncNvvtGzL1Wqgo8NDIWQFs6BMCZOxy7uZXcPFti/bz9VyA9CxecvBbPqb92eSe/JQ4YP9Tapr+Cl40/VLMvPJbZhz0HTjk+qs73PBnFs70ik7S+SAKbPm/zCb9a1Zi/5TzFv12zmLypcxc+zm+/PVlCHL5ng8a+MkWPvwUguT7vRcy+wAHmPpi01r4Ygck9zhOovv8bTT0hQ6C8f88Bv625T72Guo6/um+wP5ntnL43KCE+CiOWPlgYZb5NfLY+DzgePVv5Wb4WYP09E9OFvkjq1L06LYu+TJ1oPSx0jz5HV/K9i+WSPnAwXT7f2ow9i8kxvpxyk778GxA+2XUrvSAAJb5IG5++F7dtvk7Llb4VL5i+R4QbvaIFNz7As8C8Sm21vozKzr7bwCg+wUO3PQusS772Rbc+JnMBPkbQdr4Ufi4/pJliP0X7BT9t7g4/l6a/vofCbL42HVi99PLbvXLFZz/OOhq/ui0lPp4yID6LZMG+ZwXrPTOuXz50t4Q7pp1jP+s2I7/7QuS8wgkbPmDbq75XEO27c3PEvY+N4jw6a3E/lQ0Qvw+FVz49Mt49Lvbgvp9aLb7Fk7U8wcU8PsO9UD+Y9Ty/dmcVPnQqnD5sNcO9SEk8PZjJiz4fndM9UWZpP0EjGL+vXT4+v7UWPtqCxr4griY+Do99vgkO7D2z4GY/a4ocv413Iz5ZDAw+YKezvi2WDr7d+Ii+mJUbPJABYj+bDxa/hmJCPjIiRz7IK82+QmNdvrfekj6oaTc+NlSVPzh83733lZe+LwOsvcANvb+TUD47NqL1vWwxc77e10Y/g+lWvxoRwr3lIRk/ADmePYnbwD3meO8969ZnvrZHLT9EnIe/OeQBQAfHaT9oOes+EDPJPZ3jQD7IRWW+FThVP/F7RL96XbC9UoDnPrLo9TwVuMS9oaQCvtaVYL4ycc++h9bIvhYF5L6I5Le+I4PQvgIQzr6/csS+S1Eiv0tkur4qXae+OFPcvg==",
"wX6qPYFAKr/9mmQ//mL0vqD3Pz4yvWQ+kaL/PXDsTT7271G+TggCPgkq/72hqhK+fGEDPuHf2b+g7PA/3NiivddypLuELxs8cYfHPSxDAD1LgR5AZjO4PtEeLr1lPJM9V/IPvQG6nbsDVxe+tYGBvTa5sL10BpC9Ks9Hvs34X74RnY09NPfNvsirUT5tGzi9JE5EPjSfXD4famq7CbhmvPPWBsDcNCi91WMaP31mfruXcJu8pj3yvVP3G75cWzS+xADRvK97Nz8Q1xK/rx8Wv/WUIz7Ks309LLWRPGinEz0gB6k+k/M3vaXMjz5Sk98+dYLgP8g8x74uyiM//Fv7vB28DD3WONg9OkKAPbvXrj2CzZ+8YWmNPtaKoT6hor0+FkmvvtvkvD9JyoS/nRhzvS3nr73RND29L1kRPWoEJ749RsC8bVIoP2rtxL+NpBW+4GrRveuXYz9QkI2/7LLhPt+vhL79cBu/T572vp/zC76KZe++tV6lvUZ2+T7mlQ8/6KrvvTC5Ir+TaKC+GGlzPugVjr8jRfk9OJiUPu5+JT8T+F++rCBGvylU4r6bXD0+UT7+vjUwGL5jB/A+bhL3PuRwXr6JJiC/Bqq/vj3glT699Ku+ydguvP9KzD6bURQ/LKhjvsWkH7+yYdK+1UZIPSCYfr67oES981HcPuQPFj9GMQ+//lE+v71BTLxb8U09kAEjPuzx2D4MEzW+dDa6Pid/WL5csB6/qwbAvkqeIb6pi6i+4VFIvBtjzT4zThY/USt5vjOINb/ONTu/18RZvmMB0L+7bEm+LitBP9qOAD9XUDu/Q39Tv3e7A8D9w/Y9c362PGy9ar8/kcM/uL3MPp0cEb4wqCS/wUzxvisATj7q7l++9jMKvijN6D5QOxs//a1WvskWFL9XtwC/00ccvsPevb4Eg4+8wz24PorLGj9CgvA8gQQGvvh6Wz74Y8m8Qt6bvD1G1D37Pxq9g2hOPgKbNj86iXq8OWdlvQ=="
};
public static final int INPUTS=10,HIDDEN=8,OUTPUTS=11,PARAMETERS=187;
public static final int TRAINING_DUELS=10_000_000;
public static final int PHASE_TARGET_DUELS=100_000_000;
public static int size() { return DATA.length; }
public static byte[] bytes(int agent) {
if(agent<0 || agent>=size()) throw new IllegalArgumentException("Unknown agent");
var result=Base64.getDecoder().decode(DATA[agent]);
if(result.length!=PARAMETERS*Float.BYTES) throw new IllegalStateException("Invalid weight length");
var b=ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN);
while(b.hasRemaining()) if(!Float.isFinite(b.getFloat())) throw new IllegalStateException("Invalid weight");
return result;
}
public static String fingerprint(int agent) {
try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes(agent))); }
catch(java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
}
public static String report() {
var text=new StringBuilder("Arena model archive: 4 agents; source=C++ Arena 0.4; phase training=10000000/100000000 simulated duels; Agent 3 promoted; agents 0-2 retained from 0.3; native retraining=not yet; no client inference");
for(int i=0;i<size();i++) text.append("\n  Agent ").append(i).append(" | 187 float32 | SHA256 ").append(fingerprint(i));
return text.toString();
}
private ModelCatalog() {}
}
