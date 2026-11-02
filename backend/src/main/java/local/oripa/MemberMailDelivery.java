package local.oripa;

import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

@Service class MemberMailDelivery {
  record Message(String purpose,String to,String link){public String toString(){return "MemberMailMessage[REDACTED]";}}
  final String mode,apiKey,from;
  final boolean enabled,asynchronous;
  final List<Message> messages=new ArrayList<>();
  boolean failNext;

  MemberMailDelivery(Environment env,RuntimePolicy policy){
    mode=env.getProperty("oripa.mail-delivery","DISABLED");
    if(!Set.of("DISABLED","LOCAL_STUB","RESEND").contains(mode))throw new IllegalStateException("Unsupported mail delivery");
    enabled=!mode.equals("DISABLED");asynchronous=mode.equals("RESEND");
    boolean testDb=env.getProperty("spring.datasource.url","").matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test");
    if(mode.equals("LOCAL_STUB")&&(policy.publicMode||!testDb))throw new IllegalStateException("Mail stub requires the isolated local test database");
    apiKey=env.getProperty("oripa.resend-api-key","");from=env.getProperty("oripa.mail-from","");
    if(asynchronous){
      if(!policy.publicMode&&!testDb)throw new IllegalStateException("External mail requires the public runtime or dedicated test database");
      if(!apiKey.matches("re_[A-Za-z0-9_-]{8,}"))throw new IllegalStateException("Resend sending API key required");
      if(!from.matches("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")||from.length()>254||from.toLowerCase(Locale.ROOT).endsWith("@resend.dev"))throw new IllegalStateException("Verified sender domain address required");
    }
  }

  synchronized void send(Message message){
    if(!mode.equals("LOCAL_STUB"))throw fault(503,"MAIL_UNAVAILABLE","이메일 기능을 준비하고 있어요. 잠시 후 다시 확인해 주세요.","TRY_LATER");
    if(failNext){failNext=false;throw fault(503,"MAIL_UNAVAILABLE","이메일 요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.","TRY_LATER");}
    while(messages.size()>=100)messages.remove(0);messages.add(message);
  }
  synchronized List<Message> testMessages(){return List.copyOf(messages);}
  synchronized void clearTestMessages(){messages.clear();}
}
