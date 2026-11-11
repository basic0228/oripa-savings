package local.oripa;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static local.oripa.Api.obj;
class ApplicationRarityAdminCliTest {
 @TempDir Path dir;
 ApplicationRarityActivationService.Manifest manifest(){return ApplicationRarityActivationService.manifest(obj("kind",ApplicationRarityActivationService.KIND,"targets",List.of()));}
 Path envelope(ApplicationRarityActivationService.Manifest m)throws Exception{Path p=dir.resolve(UUID.randomUUID()+".json");Files.writeString(p,InactiveRarityPolicy.canonical(obj("id",m.id(),"hash",m.hash(),"canonical",m.canonical())));return p;}
 @Test void rejectsUnknownMissingRelativeDuplicateAndExistingDryRunInputs()throws Exception{
  for(String[] args:List.of(new String[]{},new String[]{"bad","--manifest="+dir.resolve("x")},new String[]{"dry-run","--manifest=relative.json"},new String[]{"dry-run","--manifest="+dir.resolve("x"),"--manifest="+dir.resolve("y")},new String[]{"dry-run","--manifest="+dir.resolve("x"),"--spring.profiles.active=railway"},new String[]{"apply","--manifest="+dir.resolve("missing")},new String[]{"dry-run","--manifest="+dir.resolve("missing/child")}))assertThrows(ApplicationRarityAdminCli.InputError.class,()->ApplicationRarityAdminCli.parse(args));
  Path exists=envelope(manifest());assertThrows(ApplicationRarityAdminCli.InputError.class,()->ApplicationRarityAdminCli.parse("dry-run","--manifest="+exists));assertThrows(ApplicationRarityAdminCli.InputError.class,()->ApplicationRarityAdminCli.parse("dry-run","--manifest="+dir));
 }
 @Test void hashIdentityCanonicalAndUnexpectedEnvelopeFieldsFailBeforeGateway()throws Exception{
  var m=manifest();Path p=envelope(m);var gateway=mock(ApplicationRarityAdminCli.Gateway.class);
  assertThrows(ApplicationRarityAdminCli.InputError.class,()->ApplicationRarityAdminCli.parse("apply","--manifest="+p,"--expected-hash="+"0".repeat(64)));
  for(String bad:List.of(InactiveRarityPolicy.canonical(obj("id",UUID.randomUUID(),"hash",m.hash(),"canonical",m.canonical())),InactiveRarityPolicy.canonical(obj("id",m.id(),"hash",m.hash(),"canonical",m.canonical()+" ")),InactiveRarityPolicy.canonical(obj("id",m.id(),"hash",m.hash(),"canonical",m.canonical(),"extra","rejected")),"{}","[]","not-json")){Files.writeString(p,bad);assertThrows(ApplicationRarityAdminCli.InputError.class,()->ApplicationRarityAdminCli.parse("apply","--manifest="+p,"--expected-hash="+m.hash()));}
  verifyNoInteractions(gateway);
 }
 @Test void dryRunWritesOnlyNewEnvelopeAndCanBeReviewedForExplicitApply()throws Exception{
  var gateway=mock(ApplicationRarityAdminCli.Gateway.class);var m=manifest();when(gateway.dryRun()).thenReturn(m);Path p=dir.resolve("review.json");var command=ApplicationRarityAdminCli.parse("dry-run","--manifest="+p);assertFalse(Files.exists(p));
  var result=ApplicationRarityAdminCli.execute(command,gateway);assertEquals("REVIEW_REQUIRED",result.get("state"));assertEquals(m.hash(),result.get("manifestHash"));assertEquals(m,ApplicationRarityAdminCli.parse("apply","--manifest="+p,"--expected-hash="+m.hash()).manifest());verify(gateway).dryRun();verifyNoMoreInteractions(gateway);
  assertThrows(FileAlreadyExistsException.class,()->ApplicationRarityAdminCli.execute(command,gateway));assertEquals(m,ApplicationRarityAdminCli.parse("drain","--manifest="+p,"--expected-hash="+m.hash()).manifest());
 }
 @Test void reviewedCommandsDispatchOnlyTheirSelectedOperation()throws Exception{
  var m=manifest();Path p=envelope(m);var gateway=mock(ApplicationRarityAdminCli.Gateway.class);when(gateway.apply(m)).thenReturn(obj("state","APPLIED"));when(gateway.rollback(m)).thenReturn(obj("state","ROLLED_BACK"));when(gateway.drain(m)).thenReturn(obj("global_nonterminal_openings",0));
  assertEquals("APPLIED",ApplicationRarityAdminCli.execute(ApplicationRarityAdminCli.parse("apply","--manifest="+p,"--expected-hash="+m.hash()),gateway).get("state"));
  assertEquals("ROLLED_BACK",ApplicationRarityAdminCli.execute(ApplicationRarityAdminCli.parse("rollback","--manifest="+p,"--expected-hash="+m.hash()),gateway).get("state"));
  assertEquals(0,ApplicationRarityAdminCli.execute(ApplicationRarityAdminCli.parse("drain","--manifest="+p,"--expected-hash="+m.hash()),gateway).get("global_nonterminal_openings"));verify(gateway).apply(m);verify(gateway).rollback(m);verify(gateway).drain(m);verifyNoMoreInteractions(gateway);
 }
 @Test void bootstrapCannotBeComponentScannedAndExplicitImportsHaveNoWebWorkerOrFlyway(){
  assertNull(org.springframework.core.annotation.AnnotationUtils.findAnnotation(ApplicationRarityAdminCli.Bootstrap.class,org.springframework.stereotype.Component.class));
  var imports=ApplicationRarityAdminCli.Bootstrap.class.getAnnotation(org.springframework.context.annotation.Import.class).value();assertEquals(9,imports.length);
  for(Class<?> type:imports)assertFalse(type.getName().matches(".*(Flyway|Web|Worker|Security).*"),type.getName());
  assertFalse(Arrays.asList(imports).contains(Application.class));
  assertTrue(Arrays.asList(imports).contains(LedgerMyBatisConfiguration.class));
  var configuration=new org.apache.ibatis.session.Configuration();
  new LedgerMyBatisConfiguration().ledgerValueBinding().customize(configuration);
  assertInstanceOf(LedgerLanguageDriver.class,configuration.getDefaultScriptingLanguageInstance());
 }
}