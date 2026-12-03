package sk.teswear.ble;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import bridge.Client;
import bridge.Transport;

@SuppressLint("MissingPermission")
final class BleLink implements Transport, AutoCloseable {
 private static final UUID SERVICE=UUID.fromString("00000211-b2d1-43f0-9b88-960cebf8b91e"), WRITE=UUID.fromString("00000212-b2d1-43f0-9b88-960cebf8b91e"), READ=UUID.fromString("00000213-b2d1-43f0-9b88-960cebf8b91e"), CCC=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
 private final Context context; private final BluetoothAdapter adapter;
 private final Frames frames=new Frames();
 private final CompletableFuture<Void> ready=new CompletableFuture<>();
 private volatile CompletableFuture<Integer> writeResult, rssiResult;
 private volatile java.util.function.BooleanSupplier allowed=()->true;
 void guard(java.util.function.BooleanSupplier guard){allowed=guard;}
 private volatile BluetoothGatt gatt; private volatile BluetoothGattCharacteristic writer; private volatile boolean closed=false; private volatile Client client;
 BleLink(Context c){context=c.getApplicationContext();BluetoothManager manager=c.getSystemService(BluetoothManager.class);adapter=manager==null?null:manager.getAdapter();}
 static String beacon(String vin) throws Exception {byte[] hash=MessageDigest.getInstance("SHA-1").digest(vin.getBytes(StandardCharsets.US_ASCII));StringBuilder s=new StringBuilder("S");for(int i=0;i<8;i++)s.append(String.format(Locale.ROOT,"%02x",hash[i]&255));return s.append('C').toString();}
 private volatile java.util.function.Consumer<byte[]> observer;
 void observe(java.util.function.Consumer<byte[]> o){observer=o;}
 void attach(Client c){client=c;}
 boolean isReady(){return !closed&&ready.isDone()&&!ready.isCompletedExceptionally();}
 void connect(String vin) throws Exception {
  if(adapter==null||!adapter.isEnabled())throw new IllegalStateException("Zapni Bluetooth na hodinkách");
  BluetoothLeScanner scanner=adapter.getBluetoothLeScanner();if(scanner==null)throw new IllegalStateException("BLE scanner nedostupný");
  CompletableFuture<BluetoothDevice> found=new CompletableFuture<>();String name=beacon(vin);
  ScanCallback scan=new ScanCallback(){@Override public void onScanResult(int t,ScanResult r){ScanRecord rec=r.getScanRecord();if(rec!=null&&name.equals(rec.getDeviceName()))found.complete(r.getDevice());}@Override public void onScanFailed(int code){found.completeExceptionally(new IllegalStateException("BLE scan: "+code));}};
  try{scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setDeviceName(name).build()),new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scan);BluetoothDevice dev=found.get(15,TimeUnit.SECONDS);if(closed)throw new IllegalStateException("BLE closed");gatt=dev.connectGatt(context,false,callback,BluetoothDevice.TRANSPORT_LE);if(gatt==null)throw new IllegalStateException("connectGatt zlyhalo");} finally {scanner.stopScan(scan);}
  ready.get(15,TimeUnit.SECONDS);
 }
 void connectDevice(BluetoothDevice dev) throws Exception {
  if(!allowed.getAsBoolean())throw new IllegalStateException("Paused");
  gatt=dev.connectGatt(context,false,callback,BluetoothDevice.TRANSPORT_LE);
  if(gatt==null)throw new IllegalStateException("connectGatt failed");ready.get(12,TimeUnit.SECONDS);
 }
 int rssi() throws Exception {
  if(!isReady())throw new IllegalStateException("Not connected");
  CompletableFuture<Integer> f=new CompletableFuture<>();rssiResult=f;
  try{if(!gatt.readRemoteRssi())throw new IllegalStateException("RSSI unavailable");return f.get(3,TimeUnit.SECONDS);}finally{rssiResult=null;}
 }
 private void fail(String why){closed=true;ready.completeExceptionally(new IllegalStateException(why));CompletableFuture<Integer> w=writeResult;if(w!=null)w.completeExceptionally(new IllegalStateException(why));CompletableFuture<Integer> r=rssiResult;if(r!=null)r.completeExceptionally(new IllegalStateException(why));}
 private void receive(byte[] value){if(closed||value==null)return;try{frames.append(value,b->{Client c=client;if(c!=null)c.feed(b);java.util.function.Consumer<byte[]> o=observer;if(o!=null)o.accept(b);});}catch(RuntimeException e){fail("Chybný BLE rámec");}}
 private final BluetoothGattCallback callback=new BluetoothGattCallback(){
  @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){if(closed)return;if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED){fail("BLE odpojené: "+status);return;}if(state==BluetoothProfile.STATE_CONNECTED&&!g.discoverServices())fail("Objavenie GATT služieb zlyhalo");}
  @Override public void onServicesDiscovered(BluetoothGatt g,int status){if(closed)return;if(status!=BluetoothGatt.GATT_SUCCESS){fail("GATT služby: "+status);return;}BluetoothGattService svc=g.getService(SERVICE);if(svc==null){fail("Tesla BLE služba nenájdená");return;}writer=svc.getCharacteristic(WRITE);BluetoothGattCharacteristic reader=svc.getCharacteristic(READ);if(writer==null||reader==null){fail("Tesla GATT charakteristiky nenájdené");return;}BluetoothGattDescriptor d=reader.getDescriptor(CCC);if(d==null||!g.setCharacteristicNotification(reader,true)){fail("BLE notifikácie nedostupné");return;}byte[] v=(reader.getProperties()&BluetoothGattCharacteristic.PROPERTY_NOTIFY)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;if(android.os.Build.VERSION.SDK_INT>=33){if(g.writeDescriptor(d,v)!=BluetoothStatusCodes.SUCCESS)fail("CCCD zápis zlyhal");}else{d.setValue(v);if(!g.writeDescriptor(d))fail("CCCD zápis zlyhal");}}
  @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){if(closed||!CCC.equals(d.getUuid()))return;if(status==BluetoothGatt.GATT_SUCCESS)ready.complete(null);else fail("CCCD status: "+status);}
  @Override public void onReadRemoteRssi(BluetoothGatt g,int rssi,int status){CompletableFuture<Integer> f=rssiResult;if(f!=null){if(status==BluetoothGatt.GATT_SUCCESS)f.complete(rssi);else f.completeExceptionally(new IllegalStateException("RSSI failed"));}}
  @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){if(!WRITE.equals(c.getUuid()))return;CompletableFuture<Integer> w=writeResult;if(w!=null)w.complete(status);}
  @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v){if(READ.equals(c.getUuid()))receive(v);}
  @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){if(android.os.Build.VERSION.SDK_INT<33&&READ.equals(c.getUuid()))receive(c.getValue());}
 };
 @Override public synchronized void write(byte[] datagram) throws Exception {
  if(!isReady()||!allowed.getAsBoolean())throw new IllegalStateException("BLE not connected or paused");byte[] framed=Frames.encode(datagram);
  try{for(int pos=0;pos<framed.length;pos+=20){if(closed||!allowed.getAsBoolean())throw new IllegalStateException("BLE disconnected or paused");byte[] part=Arrays.copyOfRange(framed,pos,Math.min(pos+20,framed.length));CompletableFuture<Integer> result=new CompletableFuture<>();writeResult=result;
   if(android.os.Build.VERSION.SDK_INT>=33){if(gatt.writeCharacteristic(writer,part,BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)!=BluetoothStatusCodes.SUCCESS)throw new IllegalStateException("GATT write rejected");}else{writer.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);writer.setValue(part);if(!gatt.writeCharacteristic(writer))throw new IllegalStateException("GATT write rejected");}
   if(result.get(2,TimeUnit.SECONDS)!=BluetoothGatt.GATT_SUCCESS)throw new IllegalStateException("GATT write failed");writeResult=null;
  }}catch(Exception e){fail("BLE write failed; outcome uncertain");throw e;}finally{writeResult=null;}
 }
 @Override public void close(){fail("BLE closed");BluetoothGatt g=gatt;gatt=null;if(g!=null){try{g.disconnect();}finally{g.close();}}client=null;observer=null;}
}
