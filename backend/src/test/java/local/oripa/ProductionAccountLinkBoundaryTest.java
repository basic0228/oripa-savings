package local.oripa;

import org.junit.jupiter.api.Test;
import java.net.URI;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import static local.oripa.ProductionAccountLinkBoundary.*;
import static org.junit.jupiter.api.Assertions.*;

class ProductionAccountLinkBoundaryTest {
  final UUID owner=UUID.randomUUID(),session=UUID.randomUUID(),client=UUID.randomUUID(),
      intentId=UUID.randomUUID(),subject=UUID.randomUUID(),account=UUID.randomUUID();
  final URI callback=URI.create("https://fixture.example.invalid/api/v1/bank/callback");
  final Instant now=Instant.parse("2026-11-20T15:00:00Z");
  final ApprovedRegistration approved=new ApprovedRegistration(client,callback,now.plusSeconds(600));
  final Intent intent=new Intent(intentId,owner,session,client,callback,now.plusSeconds(60));
  final Set<String> accountScopes=Set.of("login","inquiry");
  Evidence proof(Environment env, UUID providerClient, UUID providerSubject, UUID accountOwner, Set<String> scopes,
                 Ownership ownership, Instant end){
    return new Evidence(intentId,env,providerClient,providerSubject,accountOwner,account,scopes,ownership,end);
  }
  Evidence correct(){return proof(Environment.PRODUCTION,client,subject,subject,accountScopes,Ownership.VERIFIED_SAME_PERSON,now.plusSeconds(60));}
  boolean accept(Evidence proof){return accepts(approved,intent,proof,owner,session,callback,now);}
  @Test void noVerifiedProviderApprovalIsNotReady(){
    assertFalse(ready(null,now));assertFalse(ready(approved,now.plusSeconds(600)));
    assertFalse(ready(new ApprovedRegistration(client,URI.create("http://fixture.example.invalid/callback"),now.plusSeconds(60)),now));
    assertFalse(accepts(null,intent,correct(),owner,session,callback,now));
  }
  @Test void exactServerBoundOwnerAndCallbackOnly(){
    assertTrue(accept(correct()));
    assertFalse(accepts(approved,intent,correct(),UUID.randomUUID(),session,callback,now));
    assertFalse(accepts(approved,intent,correct(),owner,UUID.randomUUID(),callback,now));
    assertFalse(accepts(approved,intent,correct(),owner,session,URI.create(callback+"?override=1"),now));
    assertFalse(accepts(approved,intent,correct(),owner,session,callback,now.plusSeconds(60)));
    assertFalse(accepts(approved,new Intent(UUID.randomUUID(),owner,session,client,callback,now.plusSeconds(60)),correct(),owner,session,callback,now));
  }
  @Test void sandboxForeignOrUnknownOwnershipAndTransferScopeAreRejected(){
    assertFalse(accept(proof(Environment.SANDBOX,client,subject,subject,accountScopes,Ownership.VERIFIED_SAME_PERSON,now.plusSeconds(60))));
    assertFalse(accept(proof(Environment.PRODUCTION,UUID.randomUUID(),subject,subject,accountScopes,Ownership.VERIFIED_SAME_PERSON,now.plusSeconds(60))));
    assertFalse(accept(proof(Environment.PRODUCTION,client,subject,UUID.randomUUID(),accountScopes,Ownership.VERIFIED_SAME_PERSON,now.plusSeconds(60))));
    assertFalse(accept(proof(Environment.PRODUCTION,client,subject,subject,accountScopes,Ownership.UNKNOWN,now.plusSeconds(60))));
    assertFalse(accept(proof(Environment.PRODUCTION,client,subject,subject,Set.of("login","inquiry","transfer"),Ownership.VERIFIED_SAME_PERSON,now.plusSeconds(60))));
    assertFalse(accept(proof(Environment.PRODUCTION,client,subject,subject,accountScopes,Ownership.VERIFIED_SAME_PERSON,now)));
    assertFalse(correct().toString().contains(subject.toString()));
  }
}

