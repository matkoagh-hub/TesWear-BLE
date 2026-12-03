package sk.teswear.ble;
/** Read-only recognizer for legacy VCSEC authentication requests. No credentials or replies. */
final class PassiveRequest {
 static String describe(byte[] data) {
  try {
   Reader outer=new Reader(data); byte[] auth=null;
   while(outer.more()) {long t=outer.varint();if(t==26){if(auth!=null)return null;auth=outer.bytes();}else {outer.skip(t);}}
   if(auth==null)return null;
   Reader r=new Reader(auth);long level=0;boolean levelSeen=false,handle=false,start=false,token=false;
   while(r.more()) {long t=r.varint();if(t==24){if(levelSeen)return null;level=r.varint();levelSeen=true;}
    else if(t==18){Reader s=new Reader(r.bytes());while(s.more()){long a=s.varint();if(a==10){byte[] b=s.bytes();token=b.length>0;}else s.skip(a);}}
    else if(t==32){long v=r.varint();handle|=v==5;start|=v==2||v==10;}
    else if(t==34){Reader s=new Reader(r.bytes());while(s.more()){long v=s.varint();handle|=v==5;start|=v==2||v==10;}}
    else r.skip(t);
   }
   if(!levelSeen||level>2||!token)return null;
   return (handle?"Kľučka":start?"Štart":"Autentifikácia")+" • "+(level==2?"DRIVE":level==1?"UNLOCK":"NONE");
  }catch(IllegalArgumentException e){return null;}
 }
 private static final class Reader {
  final byte[] b;int p;Reader(byte[] b){this.b=b;}
  boolean more(){return p<b.length;}
  long varint(){long x=0;for(int i=0;i<10;i++){if(!more())throw new IllegalArgumentException();int v=b[p++]&255;if(i==9&&(v&254)!=0)throw new IllegalArgumentException();x|=(long)(v&127)<<(7*i);if((v&128)==0)return x;}throw new IllegalArgumentException();}
  byte[] bytes(){long n=varint();if(n<0||n>b.length-p)throw new IllegalArgumentException();int end=p+(int)n;byte[] out=java.util.Arrays.copyOfRange(b,p,end);p=end;return out;}
  void advance(int n){if(n>b.length-p)throw new IllegalArgumentException();p+=n;}
  void skip(long tag){if(tag<8)throw new IllegalArgumentException();switch((int)(tag&7)){case 0:varint();break;case 1:advance(8);break;case 2:bytes();break;case 5:advance(4);break;default:throw new IllegalArgumentException();}}
 }
}
