package sk.teswear.ble;
import java.util.concurrent.atomic.AtomicInteger;
final class RadioGate {
 static final Object LOCK=new Object();
 static final AtomicInteger EPOCH=new AtomicInteger();
 static volatile boolean manual=false;
 static volatile String outcome="";
 private RadioGate(){}
}
