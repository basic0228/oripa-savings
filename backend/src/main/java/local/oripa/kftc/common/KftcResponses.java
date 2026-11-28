package local.oripa.kftc.common;

import com.fasterxml.jackson.databind.JsonNode;

public final class KftcResponses {
    private KftcResponses() {}
    public static String text(JsonNode body,String key,int max) {
        JsonNode value=body.get(key);
        if(value==null||!value.isTextual()||value.textValue().length()>max)throw KftcFailure.invalidResponse();return value.textValue();
    }
    public static String optionalText(JsonNode body,String key,int max) { return body.hasNonNull(key)?text(body,key,max):""; }
    public static long amount(JsonNode body,String key) {
        String value=text(body,key,14);if(!value.matches("-?[0-9]{1,13}"))throw KftcFailure.invalidResponse();return Long.parseLong(value);
    }
    public static void bankSuccess(JsonNode body) {
        if(body==null||!body.isObject())throw KftcFailure.invalidResponse();
        String providerCode=text(body,"rsp_code",5);
        if(!"A0000".equals(providerCode)) {
            JsonNode bankCode=body.get("bank_rsp_code");
            throw new KftcFailure(KftcFailure.Reason.API_REJECTED,providerCode,
                bankCode!=null&&bankCode.isTextual()?bankCode.textValue():null);
        }
        String bankCode=text(body,"bank_rsp_code",3);
        if(!"000".equals(bankCode))throw new KftcFailure(KftcFailure.Reason.BANK_REJECTED,providerCode,bankCode);
    }
    public static void matches(JsonNode body,String key,String expected) {
        if(!expected.equals(text(body,key,100)))throw KftcFailure.invalidResponse();
    }
}
