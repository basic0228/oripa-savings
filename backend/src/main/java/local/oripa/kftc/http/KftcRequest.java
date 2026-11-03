package local.oripa.kftc.http;

import java.util.*;
import com.fasterxml.jackson.annotation.JsonIgnoreType;
import local.oripa.kftc.common.*;

@JsonIgnoreType
public final class KftcRequest {
    public enum Encoding { QUERY, FORM, JSON }
    private final KftcOperation operation;
    private final Encoding encoding;
    private final Map<String,Object> fields;
    private final SecretValue token;
    private KftcRequest(KftcOperation operation,Encoding encoding,Map<String,?> fields,SecretValue token) {
        if(operation==null||fields==null)throw KftcFailure.invalidRequest();
        this.operation=operation;this.encoding=encoding;this.fields=freeze(fields);this.token=token;
    }
    public static KftcRequest query(KftcOperation op,Map<String,?> fields,SecretValue token) { return new KftcRequest(op,Encoding.QUERY,fields,Objects.requireNonNull(token)); }
    public static KftcRequest form(KftcOperation op,Map<String,?> fields) { return new KftcRequest(op,Encoding.FORM,fields,null); }
    public static KftcRequest json(KftcOperation op,Map<String,?> fields,SecretValue token) { return new KftcRequest(op,Encoding.JSON,fields,Objects.requireNonNull(token)); }
    public KftcOperation operation() { return operation; }
    public Encoding encoding() { return encoding; }
    public Map<String,Object> fields() { return fields; }
    public SecretValue token() { return token; }
    private static Map<String,Object> freeze(Map<String,?> source) {
        var result=new LinkedHashMap<String,Object>();source.forEach((key,value)->result.put(key,freezeValue(value)));return Collections.unmodifiableMap(result);
    }
    private static Object freezeValue(Object value) {
        if(value instanceof String)return value;
        if(value instanceof Map<?,?> map) { var result=new LinkedHashMap<String,Object>();map.forEach((k,v)->{if(!(k instanceof String))throw KftcFailure.invalidRequest();result.put((String)k,freezeValue(v));});return Collections.unmodifiableMap(result); }
        if(value instanceof List<?> list)return list.stream().map(KftcRequest::freezeValue).toList();
        throw KftcFailure.invalidRequest();
    }
    @Override public String toString() { return "KftcRequest[operation="+operation+", payload=REDACTED]"; }
}
