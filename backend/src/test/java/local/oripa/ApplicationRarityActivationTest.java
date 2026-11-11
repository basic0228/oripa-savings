package local.oripa;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.obj;
class ApplicationRarityActivationTest {
 @Test void reviewedScopeIsExactlyPrimary58And4139Candidates()throws Exception{
  var s=ApplicationRarityActivationService.loadScope();new ApplicationRarityActivationService(null,null,null,PackRarityMetadata.INSTANCE,s).validateScope();
  Map<String,com.fasterxml.jackson.databind.JsonNode> expected=new HashMap<>();for(var r:InactiveRarityPolicyTest.audited())expected.put(r.get(0).asText(),r);
  for(var t:s.path("targets")){var r=expected.remove(t.path("catalogPackId").asText());assertNotNull(r);assertEquals(r.get(3).asInt(),t.path("candidateCount").asInt());assertEquals(r.get(4).asText(),t.path("totalWeight").asText());}assertTrue(expected.isEmpty());
 }
 @Test void scopeRejectsSubsetsDifferentReferenceAndLanguage(){
  for(String k:List.of("referenceHash","snapshotId","language")){ObjectNode s=(ObjectNode)ApplicationRarityActivationService.loadScope();s.put(k,"changed");assertThrows(IllegalArgumentException.class,()->new ApplicationRarityActivationService(null,null,null,PackRarityMetadata.INSTANCE,s).validateScope());}
  ObjectNode s=(ObjectNode)ApplicationRarityActivationService.loadScope();((com.fasterxml.jackson.databind.node.ArrayNode)s.path("targets")).remove(0);assertThrows(IllegalArgumentException.class,()->new ApplicationRarityActivationService(null,null,null,PackRarityMetadata.INSTANCE,s).validateScope());
 }
 @Test void canonicalManifestRejectsChangedBytesHashOrIdentity(){
  var m=ApplicationRarityActivationService.manifest(obj("kind",ApplicationRarityActivationService.KIND,"targets",List.of()));assertEquals(m,ApplicationRarityActivationService.manifest(obj("targets",List.of(),"kind",ApplicationRarityActivationService.KIND)));ApplicationRarityActivationService.validate(m);
  assertThrows(IllegalArgumentException.class,()->ApplicationRarityActivationService.validate(new ApplicationRarityActivationService.Manifest(m.id(),m.hash(),m.canonical()+" ")));
  assertThrows(IllegalArgumentException.class,()->ApplicationRarityActivationService.validate(new ApplicationRarityActivationService.Manifest(UUID.randomUUID(),m.hash(),m.canonical())));
 }
}