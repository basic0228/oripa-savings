package local.oripa;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.Banner;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.logging.LogLevel;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Import;
import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import static local.oripa.Api.obj;

/** Explicit private command only. Never imported by the normal application's component scan. */
public final class ApplicationRarityAdminCli {
 static final long MAX_MANIFEST_BYTES=8*1024*1024;
 enum Operation { DRY_RUN, APPLY, ROLLBACK, DRAIN }
 record Command(Operation operation,Path path,ApplicationRarityActivationService.Manifest manifest) {}
 interface Gateway {
  ApplicationRarityActivationService.Manifest dryRun();
  Map<String,Object> apply(ApplicationRarityActivationService.Manifest manifest);
  Map<String,Object> rollback(ApplicationRarityActivationService.Manifest manifest);
  Map<String,Object> drain(ApplicationRarityActivationService.Manifest manifest);
 }
 static Gateway gateway(ApplicationRarityActivationService service){return new Gateway(){
  public ApplicationRarityActivationService.Manifest dryRun(){return service.dryRun();}
  public Map<String,Object> apply(ApplicationRarityActivationService.Manifest m){return service.apply(m);}
  public Map<String,Object> rollback(ApplicationRarityActivationService.Manifest m){return service.rollback(m);}
  public Map<String,Object> drain(ApplicationRarityActivationService.Manifest m){return service.drainStatus(m);}
 };}
 static final class InputError extends IllegalArgumentException {InputError(){super("INVALID_CLI_INPUT");}}
 /** No Spring context or database connection exists while validating command/file/hash. */
 static Command parse(String... args){
  try{
   if(args.length<2||args.length>3)throw new InputError();
   Operation op=switch(args[0]){case "dry-run"->Operation.DRY_RUN;case "apply"->Operation.APPLY;case "rollback"->Operation.ROLLBACK;case "drain"->Operation.DRAIN;default->throw new InputError();};
   Map<String,String> options=new HashMap<>();for(int i=1;i<args.length;i++){int split=args[i].indexOf('=');if(split<0)throw new InputError();String key=args[i].substring(0,split),value=args[i].substring(split+1);if(!Set.of("--manifest","--expected-hash").contains(key)||value.isBlank()||options.put(key,value)!=null)throw new InputError();}
   if(!options.containsKey("--manifest"))throw new InputError();Path p=Path.of(options.get("--manifest"));if(!p.isAbsolute()||!p.normalize().equals(p))throw new InputError();
   Path parent=p.getParent();if(parent==null||!Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS)||!parent.toRealPath().equals(parent))throw new InputError();
   if(op==Operation.DRY_RUN){if(options.size()!=1||Files.exists(p,LinkOption.NOFOLLOW_LINKS)||!Files.isWritable(parent))throw new InputError();return new Command(op,p,null);}
   String hash=options.get("--expected-hash");if(options.size()!=2||hash==null||!hash.matches("[a-f0-9]{64}")||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||!Files.isReadable(p)||Files.size(p)<1||Files.size(p)>MAX_MANIFEST_BYTES)throw new InputError();
   var n=InactiveRarityPolicy.parse(Files.readString(p,StandardCharsets.UTF_8));Set<String> fields=new HashSet<>();n.fieldNames().forEachRemaining(fields::add);if(!n.isObject()||!fields.equals(Set.of("id","hash","canonical"))||!n.path("id").isTextual()||!n.path("hash").isTextual()||!n.path("canonical").isTextual()||!hash.equals(n.path("hash").asText()))throw new InputError();
   var m=new ApplicationRarityActivationService.Manifest(UUID.fromString(n.path("id").asText()),n.path("hash").asText(),n.path("canonical").asText());ApplicationRarityActivationService.validate(m);return new Command(op,p,m);
  }catch(Exception e){throw new InputError();}
 }
 static Map<String,Object> execute(Command command,Gateway gateway)throws IOException{
  return switch(command.operation()){
   case DRY_RUN->{var m=gateway.dryRun();ApplicationRarityActivationService.validate(m);String envelope=InactiveRarityPolicy.canonical(obj("id",m.id(),"hash",m.hash(),"canonical",m.canonical()));if(envelope.getBytes(StandardCharsets.UTF_8).length>MAX_MANIFEST_BYTES)throw new IOException("MANIFEST_TOO_LARGE");Files.writeString(command.path(),envelope,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);yield obj("operation","dry-run","state","REVIEW_REQUIRED","activationId",m.id(),"manifestHash",m.hash());}
   case APPLY->gateway.apply(command.manifest());
   case ROLLBACK->gateway.rollback(command.manifest());
   case DRAIN->gateway.drain(command.manifest());
  };
 }
 // @Import alone is lite configuration, NOT a @Component/@Configuration scan candidate.
 // Explicit auto-config imports intentionally omit Flyway, SQL initialization, web, security and workers.
 @Import({DataSourceAutoConfiguration.class,DataSourceTransactionManagerAutoConfiguration.class,
   TransactionAutoConfiguration.class,MybatisAutoConfiguration.class,LedgerMyBatisConfiguration.class,Db.class,
   InactiveRarityPolicyService.class,ApplicationRarityPolicyService.class,ApplicationRarityActivationService.class})
 static final class Bootstrap {}
 static SpringApplication application(){
  var app=new SpringApplication(Bootstrap.class);app.setWebApplicationType(WebApplicationType.NONE);
  app.setApplicationContextFactory(ignored->new AnnotationConfigApplicationContext());
  app.setBannerMode(Banner.Mode.OFF);app.setLogStartupInfo(false);app.setRegisterShutdownHook(false);
  app.addInitializers(context->{LoggingSystem.get(ApplicationRarityAdminCli.class.getClassLoader()).setLogLevel(null,LogLevel.OFF);Application.guard(context.getEnvironment());});
  return app;
 }
 public static void main(String[] args){
  final Command command;try{command=parse(args);}catch(InputError e){System.err.println("{\"ok\":false,\"code\":\"INVALID_CLI_INPUT\"}");System.exit(2);return;}
  // No command-line Spring overrides. Use only the host's separately approved configuration.
  try(var context=application().run()){
   var result=execute(command,gateway(context.getBean(ApplicationRarityActivationService.class)));
   System.out.println(InactiveRarityPolicy.canonical(obj("ok",true,"result",result)));
  }catch(Exception e){System.err.println("{\"ok\":false,\"code\":\"CLI_OPERATION_FAILED\"}");System.exit(1);}
 }
 private ApplicationRarityAdminCli(){}
}