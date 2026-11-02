package local.oripa;

import java.time.*;
import java.sql.Timestamp;
import java.security.MessageDigest;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

@Service class MailOutbox {
  record Payload(String from,String purpose,String to,String link){public String toString(){return "MailPayload[REDACTED]";}}
  record Lease(UUID id,UUID leaseId,String purpose,Payload payload,Instant expires,int attempts,Instant firstAttempt){public String toString(){return "MailLease["+id+"]";}}
  final Db db;final JdbcTemplate sql;final MemberMailDelivery delivery;final MailOutboxCipher cipher;final ObjectMapper json;final Clock clock;final boolean schemaReady;
  MailOutbox(Db db,JdbcTemplate sql,MemberMailDelivery delivery,MailOutboxCipher cipher,ObjectMapper json,Clock clock){this.db=db;this.sql=sql;this.delivery=delivery;this.cipher=cipher;this.json=json;this.clock=clock;schemaReady=Boolean.TRUE.equals(sql.queryForObject("SELECT to_regclass('member_mail_outbox') IS NOT NULL",Boolean.class));if(delivery.asynchronous&&!schemaReady)throw new IllegalStateException("Mail outbox migration required before enabling delivery");}

  void enqueue(UUID token,UUID user,MemberMailDelivery.Message message,Instant now,Instant expires){
    now=now.truncatedTo(java.time.temporal.ChronoUnit.MICROS);expires=expires.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    UUID id=UUID.randomUUID();
    byte[] encrypted;
    try{encrypted=cipher.encrypt(id,message.purpose(),json.writeValueAsBytes(new Payload(delivery.from,message.purpose(),message.to(),message.link())));}
    catch(Exception ignored){throw new IllegalStateException("MAIL_PAYLOAD_ENCRYPTION_FAILED");}
    sql.update("INSERT INTO member_mail_outbox(outbox_id,token_id,user_id,purpose,encrypted_payload,created_at,expires_at,next_attempt_at) VALUES(?,?,?,?,?,?,?,?)",id,token,user,message.purpose(),encrypted,Timestamp.from(now),Timestamp.from(expires),Timestamp.from(now));
  }

  int useLimit(byte[] scope,Instant now){
    return sql.queryForObject("""
      INSERT INTO member_mail_rate_limit(scope_hash,hits,expires_at) VALUES(?,1,?)
      ON CONFLICT(scope_hash) DO UPDATE SET
      hits=CASE WHEN member_mail_rate_limit.expires_at<=? THEN 1 ELSE member_mail_rate_limit.hits+1 END,
      expires_at=CASE WHEN member_mail_rate_limit.expires_at<=? THEN EXCLUDED.expires_at ELSE member_mail_rate_limit.expires_at END RETURNING hits
      """,Integer.class,scope,Timestamp.from(now.plusSeconds(900)),Timestamp.from(now),Timestamp.from(now));
  }

  void expire(){
    Instant now=clock.instant();
    sql.update("UPDATE member_mail_outbox SET state='CANCELLED',encrypted_payload=NULL,lease_id=NULL,lease_until=NULL,completed_at=?,last_error_code='TOKEN_EXPIRED' WHERE state IN('PENDING','SENDING') AND expires_at<=?",Timestamp.from(now),Timestamp.from(now));
    sql.update("DELETE FROM member_mail_rate_limit WHERE expires_at<=?",Timestamp.from(now));
  }

  Lease claim(){
    Instant now=clock.instant();
    List<Map<String,Object>> candidates=sql.queryForList("SELECT outbox_id,user_id FROM member_mail_outbox WHERE (state='PENDING' AND next_attempt_at<=?) OR (state='SENDING' AND lease_until<=?) ORDER BY next_attempt_at LIMIT 16",Timestamp.from(now),Timestamp.from(now));
    for(var candidate:candidates){
      Lease lease=db.tx(()->claimLocked((UUID)candidate.get("outbox_id"),(UUID)candidate.get("user_id"),now));
      if(lease!=null)return lease;
    }
    return null;
  }

  private Lease claimLocked(UUID id,UUID user,Instant now){
    // Match confirmation/issuance lock order. Never keep these locks during HTTP.
    Map<String,Object> member=db.one("mailMemberLock",obj("user",user));
    var found=sql.queryForList("SELECT * FROM member_mail_outbox WHERE outbox_id=? FOR UPDATE SKIP LOCKED",id);
    if(found.isEmpty())return null;
    var row=found.get(0);String state=(String)row.get("state");
    if(!Set.of("PENDING","SENDING").contains(state))return null;
    if(state.equals("SENDING")&&instant(row.get("lease_until")).isAfter(now))return null;
    if(state.equals("PENDING")&&instant(row.get("next_attempt_at")).isAfter(now))return null;
    var token=sql.queryForMap("SELECT * FROM member_mail_token WHERE token_id=?",row.get("token_id"));
    boolean valid=member!=null&&"ACTIVE".equals(member.get("status"))&&token.get("consumed_at")==null&&token.get("superseded_at")==null&&instant(token.get("expires_at")).isAfter(now)&&token.get("user_id").equals(user)&&token.get("purpose").equals(row.get("purpose"))&&((Number)token.get("credential_version")).longValue()==((Number)member.get("credential_version")).longValue()&&MessageDigest.isEqual((byte[])token.get("email_hash"),MemberMailService.hash(str(member,"email_normalized")));
    if(!valid||!instant(row.get("expires_at")).isAfter(now)){endLocked(id,"CANCELLED","TOKEN_NO_LONGER_VALID",now);return null;}
    Instant first=row.get("first_attempt_at")==null?now:instant(row.get("first_attempt_at"));
    int attempts=((Number)row.get("attempt_count")).intValue();
    if(attempts>=10||!first.plus(Duration.ofHours(23)).isAfter(now)){endLocked(id,"FAILED","RETRY_WINDOW_CLOSED",now);return null;}
    Payload payload;
    try{
      payload=json.readValue(cipher.decrypt(id,(String)row.get("purpose"),(byte[])row.get("encrypted_payload")),Payload.class);
      if(!payload.purpose().equals(row.get("purpose"))||!payload.to().equals(str(member,"email_normalized")))throw new IllegalStateException();
    }catch(Exception ignored){endLocked(id,"FAILED","PAYLOAD_UNREADABLE",now);return null;}
    UUID lease=UUID.randomUUID();
    sql.update("UPDATE member_mail_outbox SET state='SENDING',lease_id=?,lease_until=?,first_attempt_at=COALESCE(first_attempt_at,?),attempt_count=attempt_count+1 WHERE outbox_id=?",lease,Timestamp.from(now.plusSeconds(90)),Timestamp.from(now),id);
    return new Lease(id,lease,payload.purpose(),payload,instant(row.get("expires_at")),attempts+1,first);
  }

  private void endLocked(UUID id,String state,String code,Instant now){
    sql.update("UPDATE member_mail_outbox SET state=?,encrypted_payload=NULL,lease_id=NULL,lease_until=NULL,completed_at=?,last_error_code=? WHERE outbox_id=?",state,Timestamp.from(now),code,id);
  }

  void finish(Lease job,ResendMailSender.Result result){
    Instant now=clock.instant();
    if(result.sent()){
      sql.update("UPDATE member_mail_outbox SET state='SENT',encrypted_payload=NULL,lease_id=NULL,lease_until=NULL,completed_at=?,provider_message_id=?,last_error_code=NULL WHERE outbox_id=? AND state='SENDING' AND lease_id=?",Timestamp.from(now),result.messageId(),job.id(),job.leaseId());return;
    }
    long delay=Math.max(result.retryAfterSeconds(),Math.min(900,30L << Math.min(job.attempts()-1,5)));
    Instant next=now.plusSeconds(delay);
    boolean retry=result.retryable()&&job.attempts()<10&&next.isBefore(job.expires())&&next.isBefore(job.firstAttempt().plus(Duration.ofHours(23)));
    if(retry)sql.update("UPDATE member_mail_outbox SET state='PENDING',lease_id=NULL,lease_until=NULL,next_attempt_at=?,last_error_code=? WHERE outbox_id=? AND state='SENDING' AND lease_id=?",Timestamp.from(next),result.code(),job.id(),job.leaseId());
    else sql.update("UPDATE member_mail_outbox SET state='FAILED',encrypted_payload=NULL,lease_id=NULL,lease_until=NULL,completed_at=?,last_error_code=? WHERE outbox_id=? AND state='SENDING' AND lease_id=?",Timestamp.from(now),result.code(),job.id(),job.leaseId());
  }

  static Instant instant(Object value){return MemberMailService.instant(value);}
}
