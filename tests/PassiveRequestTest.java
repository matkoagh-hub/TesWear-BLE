package sk.teswear.ble;
public class PassiveRequestTest {
 public static void main(String[] args){
  byte[] request={26,9,18,3,10,1,7,24,2,32,5};
  if(!"Kľučka • DRIVE".equals(PassiveRequest.describe(request)))throw new AssertionError("handle pull");
  byte[] packed={26,10,18,3,10,1,7,24,1,34,1,5};
  if(!"Kľučka • UNLOCK".equals(PassiveRequest.describe(packed)))throw new AssertionError("packed reason");
  if(PassiveRequest.describe(new byte[]{26,2,24,2})!=null)throw new AssertionError("missing token");
  if(PassiveRequest.describe(new byte[]{26,9,18})!=null)throw new AssertionError("truncated");
  if(PassiveRequest.describe(new byte[]{10,0})!=null)throw new AssertionError("unrelated");
  System.out.println("PASS: synthetic handle request, packed reason, missing token, truncated and unrelated messages");
 }
}
