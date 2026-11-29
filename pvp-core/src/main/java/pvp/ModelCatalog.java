package pvp;
import java.nio.*;
import java.util.Base64;
import java.security.MessageDigest;
import java.util.HexFormat;
/** Read-only archive of the Arena 0.2 models, for reproducible local research.
 * Not wired to client input, targeting, attack or movement. */
public final class ModelCatalog {
private static final String[] DATA={
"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"
};
public static final int INPUTS=10,HIDDEN=8,OUTPUTS=11,PARAMETERS=187;
public static final int TRAINING_DUELS=1_000_000;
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
var text=new StringBuilder("Arena model archive: 4 agents; source=C++ Arena 0.2; training=1000000 simulated duels; native retraining=not yet; no client inference");
for(int i=0;i<size();i++) text.append("\n  Agent ").append(i).append(" | 187 float32 | SHA256 ").append(fingerprint(i));
return text.toString();
}
private ModelCatalog() {}
}
