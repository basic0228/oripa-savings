package local.oripa;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.dao.DuplicateKeyException;
import static local.oripa.Api.*;

@Service
class AuthService {
  final Db db;final CollectorService collectors;final PasswordEncoder passwords;final String dummyHash;
  AuthService(Db db,PasswordEncoder passwords,CollectorService collectors){this.db=db;this.collectors=collectors;this.passwords=passwords;this.dummyHash=passwords.encode(UUID.randomUUID().toString());}
  String email(String input){String email=input==null?"":input.trim().toLowerCase(Locale.ROOT);if(email.length()>254||!email.matches("[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?\\.[a-z]{2,63}"))throw fault(400,"VALIDATION_ERROR","이메일 형식을 확인해 주세요.","CORRECT_INPUT");return email;}
  void password(String p){if(p==null||p.length()<12||p.length()>64||p.getBytes(StandardCharsets.UTF_8).length>72||p.codePoints().anyMatch(c->Character.isISOControl(c)))throw fault(400,"VALIDATION_ERROR","비밀번호는 12~64자, UTF-8 72바이트 이하여야 합니다.","CORRECT_INPUT");}
  Map<String,Object> register(String email,String password,String nickname){return register(email,password,nickname,false);}
  Map<String,Object> register(String email,String password,String nickname,boolean collectorParticipation){
    String canonical=email(email);password(password);String nick=nickname==null?"":nickname.trim();
    if(!nick.matches("[\\p{L}\\p{N} _.-]{2,24}"))throw fault(400,"VALIDATION_ERROR","닉네임은 2~24자의 글자·숫자·공백·._-를 사용해 주세요.","CORRECT_INPUT");
    String publicName=collectorParticipation?collectors.validateSignupChoice(nick):null;
    String hash=passwords.encode(password);UUID user=UUID.randomUUID();
    try{return db.tx(()->{
      db.write("insertMember",obj("user",user,"email",canonical,"nickname",nick,"hash",hash));
      if(publicName!=null)collectors.saveNickname(user,publicName);
      db.write("memberAccounts",obj("user",user,"source",UUID.randomUUID(),"target",UUID.randomUUID(),"unknown",UUID.randomUUID()));
      db.write("memberConsents",obj("user",user));db.write("memberTerms",obj("user",user,"consent",UUID.randomUUID()));db.write("memberControl",obj("user",user));
      return view(db.one("memberById",obj("user",user)));
    });}catch(DuplicateKeyException e){throw fault(409,"EMAIL_ALREADY_REGISTERED","이미 가입된 이메일입니다.","SIGN_IN");}
  }
  SecurityConfig.Member authenticate(String email,String password){
    String canonical;
    try{canonical=email(email);}catch(Fault e){passwords.matches(password==null?"":password,dummyHash);throw invalid();}
    Map<String,Object> row=db.one("memberByEmail",obj("email",canonical));
    String hash=row==null?dummyHash:str(row,"password_hash");
    boolean valid=password!=null&&password.getBytes(StandardCharsets.UTF_8).length<=72&&passwords.matches(password,hash);
    if(!valid||row==null||!"ACTIVE".equals(row.get("status")))throw invalid();
    return new SecurityConfig.Member(id(row,"user_id"),str(row,"email_normalized"),str(row,"nickname"),((Number)row.get("credential_version")).longValue());
  }
  Fault invalid(){return fault(401,"INVALID_CREDENTIALS","이메일 또는 비밀번호를 확인해 주세요.","SIGN_IN");}
  Map<String,Object> view(Map<String,Object> row){return obj("id",row.get("user_id"),"email",row.get("email_normalized"),"nickname",row.get("nickname"),"emailVerified",Boolean.TRUE.equals(row.get("email_verified")));}
  Map<String,Object> me(){Map<String,Object> row=db.one("memberById",obj("user",SecurityConfig.currentUser()));if(row==null||!"ACTIVE".equals(row.get("status")))throw fault(401,"AUTH_REQUIRED","다시 로그인해 주세요.","SIGN_IN");return view(row);}
}
