package local.oripa.kftc.withdraw;

import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;
import local.oripa.kftc.transfer.TransferFields.*;

public final class KftcWithdrawalApi {
    private final KftcTransport transport;
    public KftcWithdrawalApi(KftcTransport transport) { this.transport=transport; }
    public record Withdrawal(ContractAccount contract,String depositDescription,String transactionId,
        SecretValue source,String amountKrw,String requestedAt,Customer customer) {
        public Withdrawal {
            if(contract==null||source==null||customer==null)throw KftcFailure.invalidRequest();
            KftcValues.text(depositDescription,20);KftcValues.transactionId(transactionId);KftcValues.fintech(source.reveal());
            KftcValues.positiveAmount(amountKrw);KftcValues.dateTime(requestedAt);
        }
        @Override public String toString() { return "KftcWithdrawal[REDACTED]"; }
    }
    public KftcRequest prepare(SecretValue token,Withdrawal withdrawal) {
        var fields=new LinkedHashMap<String,Object>();fields.put("bank_tran_id",withdrawal.transactionId());
        fields.put("cntr_account_type",withdrawal.contract().type());fields.put("cntr_account_num",withdrawal.contract().number().reveal());
        fields.put("dps_print_content",withdrawal.depositDescription());fields.put("fintech_use_num",withdrawal.source().reveal());
        fields.put("tran_amt",withdrawal.amountKrw());fields.put("tran_dtime",withdrawal.requestedAt());
        fields.put("req_client_name",withdrawal.customer().name());fields.put("req_client_num",withdrawal.customer().memberNumber());
        fields.put("transfer_purpose",withdrawal.customer().purpose());
        if(withdrawal.customer().fintech()!=null)fields.put("req_client_fintech_use_num",withdrawal.customer().fintech().reveal());
        return KftcRequest.json(KftcOperation.WITHDRAW,fields,token);
    }
    public JsonNode execute(SecretValue token,Withdrawal withdrawal) {
        return transport.send(prepare(token,withdrawal));
    }
    public Receipt decode(JsonNode body,Withdrawal request) {
        KftcResponses.bankSuccess(body);KftcResponses.matches(body,"bank_tran_id",request.transactionId());
        KftcResponses.matches(body,"fintech_use_num",request.source().reveal());
        long amount=KftcResponses.amount(body,"tran_amt");if(amount!=Long.parseLong(request.amountKrw()))throw KftcFailure.invalidResponse();
        return new Receipt(amount,KftcValues.mask(KftcResponses.text(body,"account_num_masked",40)));
    }
    public record Receipt(long amountKrw,String accountMask) { @Override public String toString() { return "KftcWithdrawalReceipt[REDACTED]"; } }
}
