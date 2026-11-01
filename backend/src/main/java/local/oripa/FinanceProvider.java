package local.oripa;

import java.util.*;

/** Provider-neutral port. This project intentionally contains no banking HTTP adapter. */
interface FinanceProvider {
  record Verification(boolean ownerVerified,String accountType,String depositCapability,String validUntil,String reasonCode){}
  record TransferInput(UUID transferId,String providerIdempotencyKey,String sourceRef,String targetRef,long amountKrw,String mockScenario){}
  record Result(String providerTransferRef,String normalizedStatus,String receiptConfirmedAt,String eventDedupKey,String failureCode){}
  Verification verifyAccount(Map<String,Object> sample);
  Result submitTransfer(TransferInput input);
  Result lookupTransfer(String fixedKey);
  Result normalizeEvent(String fixedKey,String fixtureCode);
}
