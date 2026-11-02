package local.oripa;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component class MailOutboxCipher {
  private final byte[] key;
  private final SecureRandom random=new SecureRandom();
  MailOutboxCipher(Environment env,MemberMailDelivery delivery){
    if(!delivery.asynchronous){key=null;return;}
    byte[] decoded;
    try{decoded=Base64.getDecoder().decode(env.getProperty("oripa.mail-outbox-key",""));}
    catch(Exception ignored){throw new IllegalStateException("Mail outbox requires a 32-byte Base64 encryption key");}
    if(decoded.length!=32)throw new IllegalStateException("Mail outbox requires a 32-byte Base64 encryption key");
    key=decoded;
  }
  byte[] encrypt(UUID id,String purpose,byte[] plain){
    byte[] nonce=new byte[12];random.nextBytes(nonce);
    byte[] cipher=apply(Cipher.ENCRYPT_MODE,id,purpose,nonce,plain);
    return ByteBuffer.allocate(1+nonce.length+cipher.length).put((byte)1).put(nonce).put(cipher).array();
  }
  byte[] decrypt(UUID id,String purpose,byte[] envelope){
    if(envelope==null||envelope.length<30||envelope[0]!=1)throw new IllegalStateException("MAIL_PAYLOAD_INVALID");
    return apply(Cipher.DECRYPT_MODE,id,purpose,Arrays.copyOfRange(envelope,1,13),Arrays.copyOfRange(envelope,13,envelope.length));
  }
  private byte[] apply(int mode,UUID id,String purpose,byte[] nonce,byte[] value){
    try{
      Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
      cipher.updateAAD(("ORIPA_MEMBER_MAIL_V1:"+id+":"+purpose).getBytes(StandardCharsets.UTF_8));
      return cipher.doFinal(value);
    }catch(Exception ignored){throw new IllegalStateException("MAIL_PAYLOAD_INVALID");}
  }
}
