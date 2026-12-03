package sk.teswear.ble;
import java.util.*;
public class FramesTest {
 public static void main(String[] args){
  byte[] a=new byte[257];new Random(17).nextBytes(a);byte[] b={1,2,3};byte[] fa=Frames.encode(a),fb=Frames.encode(b);if(fa[0]!=1||fa[1]!=1)throw new AssertionError("big endian");
  Frames f=new Frames();List<byte[]> got=new ArrayList<>();byte[] both=new byte[fa.length+fb.length];System.arraycopy(fa,0,both,0,fa.length);System.arraycopy(fb,0,both,fa.length,fb.length);
  for(int i=0;i<both.length;i+=7)f.append(Arrays.copyOfRange(both,i,Math.min(i+7,both.length)),got::add);
  if(got.size()!=2||!Arrays.equals(got.get(0),a)||!Arrays.equals(got.get(1),b))throw new AssertionError("fragmentation");
  got.clear();new Frames().append(both,got::add);if(got.size()!=2)throw new AssertionError("multiple messages");
  got.clear();Frames split=new Frames();split.append(new byte[]{fa[0]},got::add);split.append(Arrays.copyOfRange(fa,1,fa.length),got::add);if(got.size()!=1||!Arrays.equals(got.get(0),a))throw new AssertionError("split header");
  try {Frames.encode(new byte[0]);throw new AssertionError("empty accepted");}catch(IllegalArgumentException expected){}
  System.out.println("PASS: endian, fragmented frames, multiple frames, split header, empty validation");
 }
}
