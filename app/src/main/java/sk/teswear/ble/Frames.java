package sk.teswear.ble;
import java.util.Arrays;
import java.util.function.Consumer;
final class Frames {
 private byte[] pending=new byte[0];
 static byte[] encode(byte[] b) { if(b.length==0 || b.length>65535) throw new IllegalArgumentException("BLE frame size"); byte[] out=new byte[b.length+2]; out[0]=(byte)(b.length>>8);out[1]=(byte)b.length;System.arraycopy(b,0,out,2,b.length);return out; }
 synchronized void append(byte[] b, Consumer<byte[]> receiver) {
  int n=pending.length; pending=Arrays.copyOf(pending,n+b.length);System.arraycopy(b,0,pending,n,b.length);
  while(pending.length>=2){int len=((pending[0]&255)<<8)|(pending[1]&255);if(len==0){pending=new byte[0];throw new IllegalArgumentException("Empty frame");} if(pending.length<len+2)return;byte[] msg=Arrays.copyOfRange(pending,2,len+2);pending=Arrays.copyOfRange(pending,len+2,pending.length);receiver.accept(msg);}
 }
}
