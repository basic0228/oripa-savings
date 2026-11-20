package local.oripa;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.*;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

@Service
final class CollectorService {
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private static final int PAGE = 30;
  private final Db db;
  private final boolean isolatedQa, profileAvailable;

  CollectorService(Db db, RuntimePolicy policy, Environment env) {
    this.db=db;
    String testUrl=env.getProperty("ORIPA_TEST_DB_URL","");
    // No deployable/live data source is approved. Only throwaway loopback databases qualify.
    isolatedQa=!policy.publicMode && env.getProperty("oripa.collector-qa-enabled", Boolean.class, false)
        && testUrl.equals(env.getProperty("spring.datasource.url",""))
        && testUrl.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/oripa_mock_test_run_[a-f0-9]{32}");
    profileAvailable=policy.publicMode||isolatedQa;
  }

  record Choice(Boolean participating,String nickname) {}
  record Cursor(long points,String key) {}

  Map<String,Object> profile() {
    UUID member=user();
    if(!profileAvailable)return profileResult(false,null);
    Map<String,Object> row=db.one("collectorProfile",obj("user",member));
    return profileResult(true,row==null?null:(String)row.get("public_nickname"));
  }

  static Map<String,Object> profileResult(boolean available,String nickname){
    var result=obj("available",available,"participating",nickname!=null);
    result.put("nickname",nickname);
    return result;
  }

  Map<String,Object> setProfile(Choice choice) {
    UUID member=user();
    if(!profileAvailable)throw fault(503,"COLLECTOR_UNAVAILABLE","오늘의 콜렉터는 아직 준비 중이에요.","NONE");
    if(choice==null||choice.participating()==null)throw invalid();
    if(!choice.participating()) {
      db.write("deleteCollectorProfile",obj("user",member));
      return profile();
    }
    saveNickname(member,nickname(choice.nickname()));
    return profile();
  }

  String validateSignupChoice(String value){
    if(!profileAvailable)throw fault(503,"COLLECTOR_UNAVAILABLE","오늘의 콜렉터는 아직 준비 중이에요.","NONE");
    return nickname(value);
  }

  void saveNickname(UUID member,String name){
    String key=name.toLowerCase(Locale.ROOT);
    try { db.write("setCollectorProfile",obj("user",member,"name",name,"key",key)); }
    catch(DuplicateKeyException e){throw fault(409,"COLLECTOR_NICKNAME_TAKEN","이미 사용 중인 공개 별명이에요.","NONE");}
  }

  Map<String,Object> today(String raw) {
    user();
    // Production can opt in now. The existing ledger has no approved real receipt provenance.
    // Do not reuse mock, sandbox, or unknown receipt records for real participants.
    if(!isolatedQa)return obj("available",profileAvailable,"items",List.of());
    LocalDate day=LocalDate.now(KST);
    Cursor after=raw==null?null:readCursor(raw,day);
    var rows=db.list("visibleQaCollectorRanks",obj("start",day.atStartOfDay(KST).toInstant().toString(),
        "end", day.plusDays(1).atStartOfDay(KST).toInstant().toString(),
        "points",after==null?null:after.points(),"key",after==null?null:after.key(),"limit",PAGE+1));
    var items=rows.stream().limit(PAGE).map(row->obj("rank",row.get("rank"),"nickname",row.get("public_nickname"),"points",row.get("score"))).toList();
    var response=obj("available",true,"items",items);
    if(rows.size()>PAGE) {
      var last=rows.get(PAGE-1);
      response.put("nextCursor",encode(day+"\n"+last.get("score")+"\n"+last.get("nickname_key")));
    }
    return response;
  }

  static String nickname(String value) {
    if(value==null || value.length()>64)throw invalid();
    String name=Normalizer.normalize(value.strip(),Normalizer.Form.NFC);
    if(!name.matches("[A-Za-z가-힣0-9][A-Za-z가-힣0-9 _-]{1,15}")||!name.matches(".*[A-Za-z가-힣].*"))throw invalid();
    return name;
  }
  static String encode(String value){return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));}
  static Cursor readCursor(String raw,LocalDate day) {
    if(raw.length()>150)throw invalid();
    try {
      String[] parts=new String(Base64.getUrlDecoder().decode(raw),StandardCharsets.UTF_8).split("\n",-1);
      if(parts.length!=3||!day.toString().equals(parts[0]))throw invalid();
      long points=Long.parseLong(parts[1]);
      String key=nickname(parts[2]);
      if(points<1||!key.equals(key.toLowerCase(Locale.ROOT)))throw invalid();
      return new Cursor(points,key);
    } catch(IllegalArgumentException e){throw invalid();}
  }
  private static Fault invalid(){return fault(400,"COLLECTOR_INPUT_INVALID","공개 별명이나 목록 정보를 다시 확인해 주세요.","NONE");}
}
