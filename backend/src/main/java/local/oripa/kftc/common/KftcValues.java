package local.oripa.kftc.common;

import java.net.URI;
import java.time.*;
import java.time.format.*;

public final class KftcValues {
    private KftcValues() {}
    public static String text(String value, int max) {
        if(value==null||value.isBlank()||value.length()>max||value.chars().anyMatch(c->c<32||c==127)) throw KftcFailure.invalidRequest();
        return value;
    }
    public static String pattern(String value, String regex) {
        if(value==null||!value.matches(regex)) throw KftcFailure.invalidRequest();return value;
    }
    public static String fintech(String value) { return pattern(value,"[0-9]{24}"); }
    public static String maskName(String value){text(value,40);int[] chars=value.strip().codePoints().toArray();if(chars.length==0)throw KftcFailure.invalidResponse();if(chars.length==1)return "*";return new String(chars,0,1)+"*".repeat(Math.max(1,chars.length-2))+(chars.length>2?new String(chars,chars.length-1,1):"");}
    public static String transactionId(String value) { return pattern(value,"[A-Za-z0-9]{20}"); }
    public static String dateTime(String value) {
        pattern(value,"[0-9]{14}");
        try { LocalDateTime.parse(value,DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT)); }
        catch(DateTimeException e) { throw KftcFailure.invalidRequest(); }return value;
    }
    public static String date(LocalDate value) { if(value==null)throw KftcFailure.invalidRequest();return pattern(value.format(DateTimeFormatter.BASIC_ISO_DATE),"[0-9]{8}"); }
    public static String time(LocalTime value) { if(value==null)throw KftcFailure.invalidRequest();return value.format(DateTimeFormatter.ofPattern("HHmmss")); }
    public static String positiveAmount(String value) { pattern(value,"[0-9]{1,12}");if(Long.parseLong(value)==0)throw KftcFailure.invalidRequest();return value; }
    public static String callback(URI uri) {
        if(uri==null||uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||uri.getPath().isEmpty())throw KftcFailure.invalidRequest();
        boolean secure="https".equals(uri.getScheme())&&(uri.getPort()==-1||uri.getPort()==443);
        boolean local="http".equals(uri.getScheme())&&"127.0.0.1".equals(uri.getHost());
        if(!secure&&!local)throw KftcFailure.invalidRequest();return uri.toASCIIString();
    }
    /** Hide surplus digits in place. Visible prefix/middle digits must never become a suffix. */
    public static String mask(String providerMask) {
        text(providerMask,100);if(!providerMask.contains("*"))throw KftcFailure.invalidResponse();
        if(!providerMask.matches("[0-9* -]{1,40}"))throw KftcFailure.invalidResponse();
        char[] result=providerMask.toCharArray();int visible=0;
        for(int i=result.length-1;i>=0;i--)if(result[i]>='0'&&result[i]<='9'&&++visible>4)result[i]='*';
        return new String(result);
    }
}
