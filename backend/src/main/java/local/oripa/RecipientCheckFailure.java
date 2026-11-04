package local.oripa;

import local.oripa.kftc.common.KftcFailure;
import static local.oripa.Api.*;

/** Logs only fixed stages, reason enums and validated response codes; never the bank response. */
final class RecipientCheckFailure {
 enum Stage { ACCOUNT_INFORMATION,INSTITUTION_AUTH,RECIPIENT_QUERY }
 private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(RecipientCheckFailure.class);
 static Fault map(Stage stage,RuntimeException error){
  var k=error instanceof KftcFailure f?f:null;
  LOG.warn("Recipient check failed stage={} reason={} providerCode={} bankCode={}",stage,k==null?"UNEXPECTED":k.reason(),k==null?null:k.providerCode(),k==null?null:k.bankCode());
  if(stage==Stage.INSTITUTION_AUTH)return fault(503,"BANK_RECIPIENT_SERVICE_AUTH_FAILED","금융결제원 테스트 서비스 인증에 실패했어요. 서비스 설정을 확인해야 해요.","RETRY_QUERY");
  if(k!=null&&(k.reason()==KftcFailure.Reason.TIMEOUT||k.reason()==KftcFailure.Reason.NETWORK))return fault(503,"BANK_RECIPIENT_CONNECTION_FAILED","계좌 확인 중 금융결제원 연결이 지연됐어요. 잠시 후 다시 확인해 주세요.","RETRY_QUERY");
  if(stage==Stage.ACCOUNT_INFORMATION)return fault(503,"BANK_RECIPIENT_ACCOUNT_LOOKUP_FAILED","연결된 계좌 정보를 확인하지 못했어요. 계좌 등록 정보와 인증 상태를 확인해 주세요.","RETRY_QUERY");
  if(k!=null&&k.reason()==KftcFailure.Reason.BANK_REJECTED)return fault(503,"BANK_RECIPIENT_BANK_REJECTED","은행 테스트 API가 수취 확인을 거절했어요. 테스트 등록 정보와 계좌 상태를 확인해야 해요.","RETRY_QUERY");
  if(k!=null&&k.reason()==KftcFailure.Reason.API_REJECTED)return fault(503,"BANK_RECIPIENT_API_REJECTED","금융결제원 테스트 API가 수취 확인 요청을 거절했어요. 서비스 권한과 테스트 설정을 확인해야 해요.","RETRY_QUERY");
  if(k!=null&&k.reason()==KftcFailure.Reason.INVALID_RESPONSE)return fault(503,"BANK_RECIPIENT_RESPONSE_INVALID","수취 확인 응답이 요청한 계좌·금액 또는 응답 형식과 맞지 않아 확인을 중단했어요.","RETRY_QUERY");
  return fault(503,"BANK_RECIPIENT_QUERY_FAILED","받을 계좌를 확인하지 못했어요. 잠시 후 다시 확인해 주세요.","RETRY_QUERY");
 }
}
