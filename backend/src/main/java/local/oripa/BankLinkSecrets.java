package local.oripa;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Optional encryption-key rotation; legacy key remains the stable HMAC identity key.
 * No automatic database rewrite, key generation, environment change, or retirement.
 */
@Component
class BankLinkSecrets {
 private final byte[] key;
 private final Map<String,byte[]> encryptionKeys;
 private final String activeId;
 private final SecureRandom random=new SecureRandom();
 BankLinkSecrets(Environment env){
  try{
   String legacy=env.getProperty("ORIPA_BANK_LINK_KEY","");
   key=legacy.isBlank()?null:decodeKey(legacy);
   String entries=env.getProperty("ORIPA_BANK_LINK_ENCRYPTION_KEYS","");
   activeId=env.getProperty("ORIPA_BANK_LINK_ACTIVE_KEY_ID","");
   Map<String,byte[]> ring=new HashMap<>();
   if(!entries.isBlank())for(String entry:entries.split(",",-1)){
    String[] pair=entry.split("=",2);
    if(pair.length!=2||!validId(pair[0])||ring.containsKey(pair[0]))throw new IllegalArgumentException();
    byte[] candidate=decodeKey(pair[1]);
    if(key!=null&&MessageDigest.isEqual(candidate,key))throw new IllegalArgumentException();
    for(byte[] prior:ring.values())if(MessageDigest.isEqual(candidate,prior))throw new IllegalArgumentException();
    ring.put(pair[0],candidate);
   }
   if((!ring.isEmpty()||!activeId.isEmpty())&&(key==null||!validId(activeId)||!ring.containsKey(activeId)))throw new IllegalArgumentException();
   encryptionKeys=Map.copyOf(ring);
  }catch(IllegalArgumentException e){throw new IllegalStateException("Bank-link key configuration is invalid");}
 }
 private static boolean validId(String id){return id.matches("[A-Za-z0-9_-]{1,32}");}
 private static byte[] decodeKey(String value){byte[] decoded=Base64.getDecoder().decode(value);if(decoded.length!=32)throw new IllegalArgumentException();return decoded;}
 boolean configured(){return key!=null;}
 String nonce(){byte[] b=new byte[24];random.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
 static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
 String fingerprint(String value){require();try{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));return HexFormat.of().formatHex(m.doFinal(("bank-link-reference-v1:"+value).getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
 String encrypt(String value,UUID owner,UUID record,String purpose){
  require();try{
   byte[] iv=new byte[12];random.nextBytes(iv);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
   boolean version2=!activeId.isEmpty();
   c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(version2?encryptionKeys.get(activeId):key,"AES"),new GCMParameterSpec(128,iv));
   c.updateAAD(version2?aadV2(owner,record,purpose,activeId):aad(owner,record,purpose));
   return (version2?"v2."+activeId:"v1")+"."+Base64.getEncoder().encodeToString(iv)+"."+Base64.getEncoder().encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)));
  }catch(GeneralSecurityException e){throw new IllegalStateException("Bank-link encryption failed");}
 }
 String decrypt(String value,UUID owner,UUID record,String purpose){
  require();try{
   String[] p=value.split("\\.",-1);boolean version2=p.length==4&&p[0].equals("v2");
   if(!version2&&(p.length!=3||!p[0].equals("v1")))throw new IllegalArgumentException();
   byte[] encryptionKey=version2?encryptionKeys.get(p[1]):key;if(encryptionKey==null)throw new IllegalArgumentException();
   byte[] iv=Base64.getDecoder().decode(p[version2?2:1]);if(iv.length!=12)throw new IllegalArgumentException();
   Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(encryptionKey,"AES"),new GCMParameterSpec(128,iv));
   c.updateAAD(version2?aadV2(owner,record,purpose,p[1]):aad(owner,record,purpose));
   return new String(c.doFinal(Base64.getDecoder().decode(p[version2?3:2])),StandardCharsets.UTF_8);
  }catch(GeneralSecurityException|IllegalArgumentException e){throw new IllegalStateException("Bank-link secret cannot be read");}
 }
 /** Explicit caller-owned migration helper. Existing rows are never scanned or changed here. */
 String reencrypt(String value,UUID owner,UUID record,String purpose){
  String plaintext=decrypt(value,owner,record,purpose);
  if(activeId.isEmpty())return value;
  if(!activeId.isEmpty()&&value.startsWith("v2."+activeId+"."))return value;
  return encrypt(plaintext,owner,record,purpose);
 }
 private byte[] aad(UUID owner,UUID record,String purpose){return ("bank-link-v1:"+owner+":"+record+":"+purpose).getBytes(StandardCharsets.UTF_8);}
 private byte[] aadV2(UUID owner,UUID record,String purpose,String id){return ("bank-link-v2:"+id+":"+owner+":"+record+":"+purpose).getBytes(StandardCharsets.UTF_8);}
 private void require(){if(key==null)throw new IllegalStateException("Bank-link encryption key is not configured");}
}
