package local.oripa.kftc.balance;

import java.util.Map;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;

public final class KftcBalanceApi {
    private final KftcTransport transport;
    public KftcBalanceApi(KftcTransport transport) { this.transport=transport; }
    public KftcRequest prepare(SecretValue token,SecretValue reference,String transactionId,String requestedAt) {
        return KftcRequest.query(KftcOperation.BALANCE,Map.of("fintech_use_num",KftcValues.fintech(reference.reveal()),
            "bank_tran_id",KftcValues.transactionId(transactionId),"tran_dtime",KftcValues.dateTime(requestedAt)),token);
    }
    public Balance read(SecretValue token,SecretValue reference,String transactionId,String requestedAt) {
        JsonNode body=transport.send(prepare(token,reference,transactionId,requestedAt));
        KftcResponses.bankSuccess(body);KftcResponses.matches(body,"bank_tran_id",transactionId);
        KftcResponses.matches(body,"fintech_use_num",reference.reveal());
        long available=KftcResponses.amount(body,"available_amt");if(available<0)throw KftcFailure.invalidResponse();
        return new Balance(KftcResponses.amount(body,"balance_amt"),available,
            KftcResponses.text(body,"bank_name",100),KftcResponses.text(body,"account_type",1),KftcResponses.text(body,"product_name",100));
    }
    public record Balance(long balanceKrw,long availableKrw,String bankName,String accountType,String productName) {
        @Override public String toString() { return "KftcBalance[REDACTED]"; }
    }
}
