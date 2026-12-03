package sk.teswear.ble;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import bridge.Bridge;
final class KeyVault {
 private final SharedPreferences prefs;
 KeyVault(Context c){prefs=c.getSharedPreferences("keys",Context.MODE_PRIVATE);}
 synchronized byte[] loadOrCreate(String vin) throws Exception {
  String alias="teswear.wrap."+vin; KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  String stored=prefs.getString(vin,null);
  if(stored!=null){if(!ks.containsAlias(alias))throw new IllegalStateException("Missing wrapping key; revoke old key in car");byte[] b=Base64.decode(stored,Base64.NO_WRAP); Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,(SecretKey)ks.getKey(alias,null),new GCMParameterSpec(128,b,0,12));cipher.updateAAD(vin.getBytes(java.nio.charset.StandardCharsets.US_ASCII));return cipher.doFinal(b,12,b.length-12);}
  if(!ks.containsAlias(alias)){KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).setUnlockedDeviceRequired(true).build());kg.generateKey();}
  byte[] key=Bridge.generateKey();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,(SecretKey)ks.getKey(alias,null));cipher.updateAAD(vin.getBytes(java.nio.charset.StandardCharsets.US_ASCII));byte[] enc=cipher.doFinal(key);byte[] iv=cipher.getIV();if(iv.length!=12)throw new IllegalStateException("Invalid IV");byte[] out=new byte[iv.length+enc.length];System.arraycopy(iv,0,out,0,iv.length);System.arraycopy(enc,0,out,iv.length,enc.length);if(!prefs.edit().putString(vin,Base64.encodeToString(out,Base64.NO_WRAP)).commit())throw new IllegalStateException("Cannot store key");return key;
 }
}
