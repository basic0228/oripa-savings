package local.oripa.kftc.unlink;

import java.util.*;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;

/** Official v3.3.6 section 2.2.8. Revokes one documented inquiry or transfer consent per call. */
public final class KftcUnlinkApi {
    private final KftcTransport transport;
    public KftcUnlinkApi(KftcTransport transport){this.transport=transport;}
    public void unlink(SecretValue accessToken,SecretValue accountReference,String transactionId) {
        unlink(accessToken,accountReference,transactionId,"inquiry");
    }
    public void unlink(SecretValue accessToken,SecretValue accountReference,String transactionId,String scope) {
        if(!Set.of("inquiry","transfer").contains(scope))throw KftcFailure.invalidRequest();
        KftcValues.fintech(accountReference.reveal());KftcValues.pattern(transactionId,"[A-Za-z0-9]{20}");
        var body=transport.send(KftcRequest.json(KftcOperation.ACCOUNT_UNLINK,Map.of("bank_tran_id",transactionId,"scope",scope,"fintech_use_num",accountReference.reveal()),accessToken));
        if(!"A0000".equals(KftcResponses.text(body,"rsp_code",5)))throw new KftcFailure(KftcFailure.Reason.API_REJECTED);
        KftcResponses.matches(body,"bank_tran_id",transactionId);
        if(!Set.of("000","551","555","556").contains(KftcResponses.text(body,"bank_rsp_code",3)))throw new KftcFailure(KftcFailure.Reason.BANK_REJECTED);
    }
}
