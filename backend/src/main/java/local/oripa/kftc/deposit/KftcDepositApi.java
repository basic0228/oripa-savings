package local.oripa.kftc.deposit;

import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;
import local.oripa.kftc.transfer.TransferFields.*;

/** Fintech-number variant, one item per request; executable only by the gated sandbox transport. */
public final class KftcDepositApi {
    private final KftcTransport transport;
    public KftcDepositApi(KftcTransport transport) { this.transport=transport; }
    public record Deposit(ContractAccount contract,SecretValue passPhraseHash,String withdrawalDescription,
        boolean checkRecipientName,String transactionId,SecretValue destination,String depositDescription,
        String amountKrw,String requestedAt,Customer customer,String withdrawalTransactionId,String recipientTransactionId) {
        public Deposit(ContractAccount contract,SecretValue passPhraseHash,String withdrawalDescription,boolean checkRecipientName,String transactionId,SecretValue destination,String depositDescription,String amountKrw,String requestedAt,Customer customer,String withdrawalTransactionId){this(contract,passPhraseHash,withdrawalDescription,checkRecipientName,transactionId,destination,depositDescription,amountKrw,requestedAt,customer,withdrawalTransactionId,null);}
        public Deposit(ContractAccount contract,SecretValue passPhraseHash,String withdrawalDescription,boolean checkRecipientName,String transactionId,SecretValue destination,String depositDescription,String amountKrw,String requestedAt,Customer customer){this(contract,passPhraseHash,withdrawalDescription,checkRecipientName,transactionId,destination,depositDescription,amountKrw,requestedAt,customer,null);}
        public Deposit {
            if(contract==null||passPhraseHash==null||destination==null||customer==null)throw KftcFailure.invalidRequest();
            KftcValues.pattern(passPhraseHash.reveal(),"(?:NONE|[a-fA-F0-9]{128})");KftcValues.text(withdrawalDescription,20);
            KftcValues.transactionId(transactionId);KftcValues.fintech(destination.reveal());KftcValues.text(depositDescription,20);
            KftcValues.positiveAmount(amountKrw);KftcValues.dateTime(requestedAt);
            if(withdrawalTransactionId!=null)KftcValues.transactionId(withdrawalTransactionId);
            if(recipientTransactionId!=null)KftcValues.transactionId(recipientTransactionId);
        }
        @Override public String toString() { return "KftcDeposit[REDACTED]"; }
    }
    public KftcRequest prepare(SecretValue token,Deposit deposit) {
        Customer customer=deposit.customer();
        Map<String,Object> item=new LinkedHashMap<>(Map.of("tran_no","1","bank_tran_id",deposit.transactionId(),"fintech_use_num",deposit.destination().reveal(),
            "print_content",deposit.depositDescription(),"tran_amt",deposit.amountKrw(),"req_client_name",customer.name(),
            "req_client_num",customer.memberNumber(),"transfer_purpose",customer.purpose()));
        if(customer.fintech()!=null)item.put("req_client_fintech_use_num",customer.fintech().reveal());
        if(deposit.withdrawalTransactionId()!=null)item.put("withdraw_bank_tran_id",deposit.withdrawalTransactionId());
        if(deposit.recipientTransactionId()!=null)item.put("recv_bank_tran_id",deposit.recipientTransactionId());
        return KftcRequest.json(KftcOperation.DEPOSIT,Map.of("cntr_account_type",deposit.contract().type(),
            "cntr_account_num",deposit.contract().number().reveal(),"wd_pass_phrase",deposit.passPhraseHash().reveal(),
            "wd_print_content",deposit.withdrawalDescription(),"name_check_option",deposit.checkRecipientName()?"on":"off",
            "tran_dtime",deposit.requestedAt(),"req_cnt","1","req_list",List.of(item)),token);
    }
    public JsonNode execute(SecretValue token,Deposit deposit) {
        return transport.send(prepare(token,deposit));
    }
    /** Wire receipt validation only; this does not update a ledger or grant a reward. */
    public Receipt decode(JsonNode body,Deposit request) {
        if(body==null||!body.isObject())throw KftcFailure.invalidResponse();
        if(!"A0000".equals(KftcResponses.text(body,"rsp_code",5)))throw new KftcFailure(KftcFailure.Reason.API_REJECTED);
        if(!"1".equals(KftcResponses.text(body,"res_cnt",5))||!body.path("res_list").isArray()||body.path("res_list").size()!=1)throw KftcFailure.invalidResponse();
        JsonNode item=body.path("res_list").get(0);
        if(!"000".equals(KftcResponses.text(item,"bank_rsp_code",3)))throw new KftcFailure(KftcFailure.Reason.BANK_REJECTED);
        KftcResponses.matches(item,"tran_no","1");KftcResponses.matches(item,"bank_tran_id",request.transactionId());
        KftcResponses.matches(item,"fintech_use_num",request.destination().reveal());
        long amount=KftcResponses.amount(item,"tran_amt");if(amount!=Long.parseLong(request.amountKrw()))throw KftcFailure.invalidResponse();
        return new Receipt(amount,KftcValues.mask(KftcResponses.text(item,"account_num_masked",40)));
    }
    public record Receipt(long amountKrw,String accountMask) { @Override public String toString() { return "KftcDepositReceipt[REDACTED]"; } }
}
