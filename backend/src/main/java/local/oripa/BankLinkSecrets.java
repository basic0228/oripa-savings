package local.oripa;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
class BankLinkSecrets {
 private final byte[] key;
 private final SecureRandom random=new SecureRandom();
 BankLinkSecrets(Environment env){String value=env.getProperty("ORIPA_BANK_LINK_KEY","");try{key=value.isBlank()?null:Base64.getDecoder().decode(value);if(key!=null&&key.length!=32)throw new IllegalArgumentException();}catch(IllegalArgumentException e){throw new IllegalStateException("ORIPA_BANK_LINK_KEY must encode 32 random bytes");}}
 boolean configured(){return key!=null;}
 String nonce(){byte[] b=new byte[32];random.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
 static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
 String fingerprint(String value){require();try{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));return HexFormat.of().formatHex(m.doFinal(("bank-link-reference-v1:"+value).getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
 String encrypt(String value,UUID owner,UUID record,String purpose){require();try{byte[] iv=new byte[12];random.nextBytes(iv);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));c.updateAAD(aad(owner,record,purpose));return "v1."+Base64.getEncoder().encodeToString(iv)+"."+Base64.getEncoder().encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException e){throw new IllegalStateException("Bank-link encryption failed");}}
 String decrypt(String value,UUID owner,UUID record,String purpose){require();try{String[] p=value.split("\\.");if(p.length!=3||!p[0].equals("v1"))throw new IllegalArgumentException();byte[] iv=Base64.getDecoder().decode(p[1]);if(iv.length!=12)throw new IllegalArgumentException();Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));c.updateAAD(aad(owner,record,purpose));return new String(c.doFinal(Base64.getDecoder().decode(p[2])),StandardCharsets.UTF_8);}catch(GeneralSecurityException|IllegalArgumentException e){throw new IllegalStateException("Bank-link secret cannot be read");}}
 private byte[] aad(UUID owner,UUID record,String purpose){return ("bank-link-v1:"+owner+":"+record+":"+purpose).getBytes(StandardCharsets.UTF_8);}
 private void require(){if(key==null)throw new IllegalStateException("Bank-link encryption key is not configured");}
}
