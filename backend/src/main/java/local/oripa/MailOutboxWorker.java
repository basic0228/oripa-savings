package local.oripa;

import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component class MailOutboxWorker {
  final MailOutbox outbox;final ResendMailSender sender;final boolean enabled,cleanupEnabled;
  MailOutboxWorker(MailOutbox outbox,ResendMailSender sender,MemberMailDelivery delivery,Environment env,RuntimePolicy policy){this.outbox=outbox;this.sender=sender;boolean scheduled=env.getProperty("oripa.mail-worker-enabled",Boolean.class,true);enabled=delivery.asynchronous&&scheduled;cleanupEnabled=scheduled&&outbox.schemaReady&&policy.publicMode;}
  @Scheduled(fixedDelay=60000) void cleanup(){
    if(!cleanupEnabled)return;
    try{outbox.expire();}catch(Exception ignored){org.slf4j.LoggerFactory.getLogger(MailOutboxWorker.class).warn("member_mail_cleanup_retry code=DATABASE_UNAVAILABLE");}
  }
  @Scheduled(fixedDelayString="${oripa.mail-worker-delay-ms:1000}") void tick(){
    if(!enabled)return;
    try{
      outbox.expire();
      for(int i=0;i<4;i++){
        var job=outbox.claim();if(job==null)return;
        var result=sender.send(job);outbox.finish(job,result);
        if(!result.sent())org.slf4j.LoggerFactory.getLogger(MailOutboxWorker.class).warn("member_mail_attempt outboxId={} code={}",job.id(),result.code());
      }
    }catch(Exception ignored){org.slf4j.LoggerFactory.getLogger(MailOutboxWorker.class).warn("member_mail_worker_retry code=DATABASE_OR_WORKER_UNAVAILABLE");}
  }
}
