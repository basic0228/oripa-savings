package local.oripa.kftc.receive;

import java.util.*;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;
import local.oripa.kftc.transfer.TransferFields.*;

/** Official v3.3.6 section 2.4.3. A read only, amount-specific recipient inquiry. */
public final class KftcRecipientApi {
 private final KftcTransport transport;
 public KftcRecipientApi(KftcTransport transport){this.transport=transport;}
 public record Request(ContractAccount contract,String transactionId,SecretValue destination,String bankCode,String amountKrw,String requestedAt,Customer customer){
  public Request{Objects.requireNonNull(contract);Objects.requireNonNull(customer);KftcValues.transactionId(transactionId);KftcValues.fintech(destination.reveal());KftcValues.pattern(bankCode,"[0-9]{3}");KftcValues.positiveAmount(amountKrw);KftcValues.dateTime(requestedAt);}
  @Override public String toString(){return "RecipientRequest[REDACTED]";}
 }
 public Receipt read(SecretValue institution,Request request){
  var fields=new LinkedHashMap<String,Object>();fields.put("bank_tran_id",request.transactionId());fields.put("cntr_account_type",request.contract().type());fields.put("cntr_account_num",request.contract().number().reveal());fields.put("fintech_use_num",request.destination().reveal());fields.put("print_content","ORIPA TEST");fields.put("tran_amt",request.amountKrw());fields.put("tran_dtime",request.requestedAt());fields.put("req_client_name",request.customer().name());fields.put("req_client_num",request.customer().memberNumber());fields.put("transfer_purpose",request.customer().purpose());
  if(request.customer().fintech()!=null)fields.put("req_client_fintech_use_num",request.customer().fintech().reveal());
  var body=transport.send(KftcRequest.json(KftcOperation.RECIPIENT,fields,institution));
  try{KftcResponses.bankSuccess(body);}catch(KftcFailure failure){throw new KftcFailure(failure.reason(),body==null?null:body.path("rsp_code").asText(),body==null?null:body.path("bank_rsp_code").asText());}
  KftcResponses.matches(body,"bank_tran_id",request.transactionId());KftcResponses.matches(body,"bank_code_std",request.bankCode());
  if(KftcResponses.amount(body,"tran_amt")!=Long.parseLong(request.amountKrw()))throw KftcFailure.invalidResponse();
  return new Receipt(request.transactionId(),KftcResponses.text(body,"bank_name",80),KftcValues.mask(KftcResponses.text(body,"account_num_masked",40)),KftcValues.maskName(KftcResponses.text(body,"account_holder_name",40)),Long.parseLong(request.amountKrw()));
 }
 public record Receipt(String transactionId,String bankName,String mask,String holderMasked,long amountKrw){@Override public String toString(){return "RecipientReceipt[REDACTED]";}}
}
