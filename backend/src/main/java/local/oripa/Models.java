package local.oripa;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import jakarta.validation.constraints.NotNull;

final class Models {
  record Create(@NotNull UUID packId,@NotNull UUID packVersionId,@NotNull UUID sourceAccountId,@NotNull UUID targetAccountId,@NotNull UUID clientRequestId,UUID catalogPackId,UUID probabilityVersionId) {
    Create(UUID packId,UUID packVersionId,UUID sourceAccountId,UUID targetAccountId,UUID clientRequestId,UUID catalogPackId){this(packId,packVersionId,sourceAccountId,targetAccountId,clientRequestId,catalogPackId,null);}
    Create(UUID packId,UUID packVersionId,UUID sourceAccountId,UUID targetAccountId,UUID clientRequestId){this(packId,packVersionId,sourceAccountId,targetAccountId,clientRequestId,null);}
    byte[] hash(){
      String s="{\"packId\":\""+packId+"\",\"packVersionId\":\""+packVersionId+"\",\"sourceAccountId\":\""+sourceAccountId+"\",\"targetAccountId\":\""+targetAccountId+"\"}";
      if(catalogPackId!=null)s=s.substring(0,s.length()-1)+",\"catalogPackId\":\""+catalogPackId+"\"}";
      if(probabilityVersionId!=null)s=s.substring(0,s.length()-1)+",\"probabilityVersionId\":\""+probabilityVersionId+"\"}";
      try{return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));}catch(Exception e){throw new IllegalStateException(e);}
    }
    Map<String,Object> json(){Map<String,Object> m=Api.obj("packId",packId,"packVersionId",packVersionId,"sourceAccountId",sourceAccountId,"targetAccountId",targetAccountId,"clientRequestId",clientRequestId);if(catalogPackId!=null)m.put("catalogPackId",catalogPackId);if(probabilityVersionId!=null)m.put("probabilityVersionId",probabilityVersionId);return m;}
  }
  record Fixture(@NotNull String fixtureEventCode){}
  record Link(@NotNull UUID fixtureAccountId,@NotNull String role){}
  static Instant instant(Object o){
    if(o==null)return null;
    if(o instanceof java.sql.Timestamp t)return t.toInstant();
    if(o instanceof OffsetDateTime t)return t.toInstant();
    if(o instanceof Instant t)return t;
    return Instant.parse(o.toString());
  }
  static String timestamp(Map<String,Object> r,String k){Instant i=instant(r.get(k));return i==null?null:i.toString();}
  static String[] monthBounds(String month){
    YearMonth m=month==null?YearMonth.now(ZoneId.of("Asia/Seoul")):YearMonth.parse(month);
    ZoneId kst=ZoneId.of("Asia/Seoul");
    return new String[]{m.atDay(1).atStartOfDay(kst).toInstant().toString(),m.plusMonths(1).atDay(1).atStartOfDay(kst).toInstant().toString()};
  }
  static boolean allows(String old,String next){
    if(old.equals(next))return true;
    return switch(old){
      case "READY"->Set.of("REQUESTED","FAILED").contains(next);
      case "REQUESTED","PROCESSING"->Set.of("PROCESSING","UNKNOWN","DEBIT_ONLY","FAILED","SUCCEEDED","REVERSED").contains(next);
      case "UNKNOWN"->Set.of("DEBIT_ONLY","FAILED","SUCCEEDED","REVERSED").contains(next);
      case "DEBIT_ONLY"->Set.of("SUCCEEDED","REVERSED").contains(next);
      case "SUCCEEDED"->next.equals("REVERSED");
      default->false;
    };
  }
}
