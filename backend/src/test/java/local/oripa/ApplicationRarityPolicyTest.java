package local.oripa;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static local.oripa.Api.obj;
class ApplicationRarityPolicyTest {
 @Test void disabledServiceCannotBindOrSelectExistingApplicationBinding(){
  var db=mock(Db.class);var drafts=mock(InactiveRarityPolicyService.class);var service=new ApplicationRarityPolicyService(db,drafts,false);UUID version=UUID.randomUUID(),catalog=UUID.randomUUID();
  assertThrows(Api.Fault.class,()->service.bindDraft(version,catalog,UUID.randomUUID()));verifyNoInteractions(drafts);verify(db,never()).write(anyString(),any());
  when(db.one(eq("applicationRarityBinding"),any())).thenReturn(obj("catalog_pack_id",catalog));assertThrows(Api.Fault.class,()->service.available(version,catalog));
 }
 @Test void legacyWithoutBindingHasNoNewPolicyAndNewVersionCannotFallbackAcrossCatalogs(){
  var db=mock(Db.class);var service=new ApplicationRarityPolicyService(db,mock(InactiveRarityPolicyService.class),true);UUID version=UUID.randomUUID(),catalog=UUID.randomUUID();
  when(db.one(eq("applicationRarityBinding"),any())).thenReturn(null);assertNull(service.available(version,catalog));when(db.one(eq("applicationRarityBinding"),any())).thenReturn(obj("catalog_pack_id",catalog));assertThrows(IllegalArgumentException.class,()->service.available(version,UUID.randomUUID()));verify(db,never()).write(anyString(),any());
 }
 @Test void fixedSummaryUsesBoundSnapshotInsteadOfLegacyGroupedColumns(){
  var db=mock(Db.class);UUID version=UUID.randomUUID(),catalog=UUID.randomUUID(),id=UUID.randomUUID();var service=spy(new ApplicationRarityPolicyService(db,mock(InactiveRarityPolicyService.class),true));
  var binding=obj("binding_id",id,"canonical_snapshot","{\"candidates\":[{},{}]}","catalog_pack_id",catalog);
  doReturn(binding).when(service).available(version,catalog);
  var ledger=new LedgerService(db,mock(CollectionUpgradeService.class),mock(OriginalRewards.class),mock(DailyRewardQuota.class),service);
  var raw=obj("pack_version_id",version,"fixed_catalog_pack_id",catalog,"fixed_card_count",0,"fixed_policy_mode",null,"fixed_policy_id",null);
  var summary=ledger.fixedSummary(raw);assertEquals(2,summary.get("cardCount"));assertEquals(id,summary.get("probabilityVersionId"));assertEquals(InactiveRarityPolicy.MODE,summary.get("probabilityPolicy"));assertEquals(true,summary.get("applicationPoolBound"));
  doReturn(null).when(service).available(version,catalog);assertEquals(0,ledger.fixedSummary(raw).get("cardCount"));assertNull(ledger.fixedSummary(raw).get("probabilityVersionId"));
 }
}
