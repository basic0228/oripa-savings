package local.oripa;

import com.fasterxml.jackson.databind.*;
import java.math.*;
import java.util.*;
import java.util.regex.*;
import static local.oripa.Api.obj;

/** Read-only reference overlay. Never participates in granting or the frozen sampler. */
final class PackRarityMetadata {
  static final PackRarityMetadata INSTANCE = load();
  final JsonNode reference;final String referenceHash;
  PackRarityMetadata(JsonNode reference) { this(reference,hash(reference.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
  PackRarityMetadata(JsonNode reference,String referenceHash) { this.reference=reference;this.referenceHash=referenceHash;validate(); }
  static String hash(byte[] bytes){try{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
  void validate() {
    if(!"PACK_RARITY_REFERENCE_V1".equals(reference.path("version").asText()) || reference.path("sourceSnapshotId").asText().isBlank() || reference.path("provisionalPreviewRatio").asInt()!=2 || !"PREVIEW_ONLY".equals(reference.path("activation").asText()))throw new IllegalArgumentException("rarity reference header");
    for(String section:List.of("printedCorrections","identityReview","unmarkedSelectors","packRules"))if(!reference.path(section).isArray())throw new IllegalArgumentException("rarity reference array");
    Set<String> ids=new HashSet<>();
    for(String section:List.of("printedCorrections","identityReview")) for(var r:reference.path(section)) {
      if(r.path("sourceCardId").asText().isBlank()||!ids.add(r.path("sourceCardId").asText())||r.path("cardNumber").asText().isBlank()||CatalogController.imageUrl(r.path("imageUrl").asText())==null)throw new IllegalArgumentException("rarity correction identity");
      if(section.equals("printedCorrections")&&r.path("code").asText().isBlank())throw new IllegalArgumentException("rarity correction label");
    }
    for(var r:reference.path("unmarkedSelectors")) {
      if(r.path("expectedCount").asInt()<=0||r.path("sourceCardIds").size()!=r.path("expectedCount").asInt()||r.path("prefix").asText().isBlank()||r.path("numberDenominator").asInt()<=0||r.path("collectorNumbers").isEmpty())throw new IllegalArgumentException("rarity selector count");
      for(var id:r.path("sourceCardIds"))if(id.asText().isBlank()||!ids.add(id.asText()))throw new IllegalArgumentException("rarity duplicate identity");
    }
    if(reference.has("identityResolutions")&&!reference.path("identityResolutions").isArray())throw new IllegalArgumentException("identity resolution array");
    Set<String> resolvedIds=new HashSet<>();for(var r:reference.path("identityResolutions")) {
      String id=r.path("sourceCardId").asText();boolean guarded=false;
      for(var held:reference.path("identityReview"))if(matches(held,id,r.path("cardNumber").asText(),r.path("imageUrl").asText()))guarded=true;
      if(!guarded||!resolvedIds.add(id)||!"NO_PRINTED_RARITY".equals(r.path("rarity").asText())||!Set.of("VERIFIED_MATCH","CATALOG_IMAGE_NUMBER_DISAGREEMENT").contains(r.path("resolution").asText()))throw new IllegalArgumentException("identity resolution guard");
      for(String key:List.of("sourceName","printedCardNumber","printedName","verificationMethod"))if(r.path(key).asText().isBlank())throw new IllegalArgumentException("identity resolution evidence");
      if(!r.path("sourceUrls").isArray()||r.path("sourceUrls").isEmpty())throw new IllegalArgumentException("identity resolution sources");
      for(var url:r.path("sourceUrls"))if(!officialEvidenceUrl(url.asText()))throw new IllegalArgumentException("identity resolution source host");
    }
    Set<String> packs=new HashSet<>();for(var r:reference.path("packRules")) {
      if(r.path("catalogPackId").asText().isBlank()||!packs.add(r.path("catalogPackId").asText())||!Set.of("PRIMARY_SOURCE","CONVENTIONAL","UNRESOLVED").contains(r.path("referenceStatus").asText()))throw new IllegalArgumentException("rarity pack identity");
      Set<String> labels=new HashSet<>();for(var label:r.path("orderedLabels"))if(label.asText().isBlank()||!labels.add(label.asText()))throw new IllegalArgumentException("rarity duplicate label");
      for(var label:r.path("unplacedLabels"))if(label.asText().isBlank()||!labels.add(label.asText()))throw new IllegalArgumentException("rarity ambiguous label");
    }
  }
  static PackRarityMetadata load() {
    try(var in=PackRarityMetadata.class.getResourceAsStream("/rarity/pack-rarity-v1.json")) {
      if(in==null) throw new IllegalStateException("Missing pack rarity reference");
      byte[] bytes=in.readAllBytes();return new PackRarityMetadata(new ObjectMapper().readTree(bytes),hash(bytes));
    } catch(Exception e) { throw new IllegalStateException("Invalid pack rarity reference",e); }
  }
  static boolean officialEvidenceUrl(String value) {
    try {var url=java.net.URI.create(value);return Set.of("http","https").contains(url.getScheme())&&url.getUserInfo()==null&&url.getPort()==-1&&Set.of("pokemoncard.co.kr","pokemonkorea.co.kr","www.pokemonkorea.co.kr").contains(url.getHost());}catch(Exception e){return false;}
  }
  static String text(Object o) { return Objects.toString(o,""); }
  static String field(Map<String,Object> c,String a,String b) { return text(c.get(c.containsKey(a)?a:b)); }
  Map<String,Object> resolve(Map<String,Object> c) {
    String raw=text(c.get("original_rarity")), label=raw.isBlank()?"UNKNOWN":raw.trim(), status=raw.isBlank()?"UNRESOLVED":"SOURCE_LABEL";
    String snapshot=field(c,"source_snapshot_id","snapshot_id"), id=field(c,"source_card_id","id"), number=text(c.get("card_number")), image=text(c.get("image_url"));
    JsonNode identityResolution=null;
    if("".equals(c.get("original_rarity")) && !id.isEmpty() && snapshot.equals(reference.path("sourceSnapshotId").asText()) && CatalogController.imageUrl(image)!=null) {
      boolean held=false;
      for(String section:List.of("identityReview","printedCorrections")) for(var r:reference.path(section)) if(id.equals(r.path("sourceCardId").asText())&&!matches(r,id,number,image)) {label="IDENTITY_REVIEW";status="IDENTITY_REVIEW";held=true;}
      for(var r:reference.path("identityReview")) if(matches(r,id,number,image)) { label="IDENTITY_REVIEW";status="IDENTITY_REVIEW";held=true;break; }
      if(held)for(var r:reference.path("identityResolutions"))if(matches(r,id,number,image)&&text(c.get("name")).equals(r.path("sourceName").asText())) {
        identityResolution=r;label="NO_PRINTED_RARITY";status="UNMARKED_VERIFIED";break;
      }
      if(!held) {
        for(var r:reference.path("printedCorrections")) if(matches(r,id,number,image)) { label=r.path("code").asText();status="PRINTED_VERIFIED";break; }
        if(status.equals("UNRESOLVED")) {
          Matcher m=Pattern.compile("^(.+?)\\s+(\\d{1,3})/(\\d{1,3})$").matcher(number.trim());
          if(m.matches()) for(var r:reference.path("unmarkedSelectors")) {
            if(containsId(r.path("sourceCardIds"),id) && m.group(1).equals(r.path("prefix").asText()) && Integer.parseInt(m.group(3))==r.path("numberDenominator").asInt(-1))
              for(var n:r.path("collectorNumbers")) if(n.asInt()==Integer.parseInt(m.group(2))) {label="NO_PRINTED_RARITY";status="UNMARKED_VERIFIED";}
          }
        }
      }
    }
    var result=obj("resolvedRarity",label,"sourceRarityRaw",raw,"rarityResolutionStatus",status,"sourceCardNumberRaw",number,"cardIdentityStatus",status.equals("IDENTITY_REVIEW")?"IDENTITY_REVIEW":"UNREVIEWED");
    if(identityResolution!=null){List<String> urls=new ArrayList<>();for(var url:identityResolution.path("sourceUrls"))urls.add(url.asText());result.putAll(obj("printedCardNumber",identityResolution.path("printedCardNumber").asText(),"printedName",identityResolution.path("printedName").asText(),"cardIdentityStatus",identityResolution.path("resolution").asText(),"identitySourceUrls",urls,"identityVerificationMethod",identityResolution.path("verificationMethod").asText()));}
    return result;
  }
  static boolean containsId(JsonNode ids,String id) {for(var value:ids)if(id.equals(value.asText()))return true;return false;}
  // Match the same approved host/path as the public image API, including HTTP-to-HTTPS normalization.
  static boolean matches(JsonNode r,String id,String number,String image) {return id.equals(r.path("sourceCardId").asText())&&number.equals(r.path("cardNumber").asText())&&CatalogController.imageUrl(image)!=null&&CatalogController.imageUrl(image).equals(CatalogController.imageUrl(r.path("imageUrl").asText()));}
  Map<String,Object> pack(Object packId,Object snapshot,List<Map<String,Object>> cards) {
    JsonNode rule=null;
    if(text(snapshot).equals(reference.path("sourceSnapshotId").asText())) for(var r:reference.path("packRules")) if(text(packId).equals(r.path("catalogPackId").asText())) {rule=r;break;}
    String basis=rule==null?"UNRESOLVED":rule.path("referenceStatus").asText("UNRESOLVED");
    List<String> ordered=new ArrayList<>();
    if(rule!=null) for(var l:rule.path("orderedLabels")) ordered.add(l.asText());
    Map<String,Integer> counts=new LinkedHashMap<>();List<Map<String,Object>> resolved=new ArrayList<>();
    boolean identitiesMatch=cards.stream().allMatch(c->text(snapshot).equals(field(c,"source_snapshot_id","snapshot_id")));
    for(var c:cards){var d=resolve(c);resolved.add(d);counts.merge(text(d.get("resolvedRarity")),1,Integer::sum);}
    List<Map<String,Object>> levels=new ArrayList<>(),observed=new ArrayList<>(),unplaced=new ArrayList<>();
    for(var e:counts.entrySet()){var v=obj("label",e.getKey(),"cardCount",e.getValue());observed.add(v);if(!ordered.contains(e.getKey()))unplaced.add(v);}
    ordered.removeIf(label->!counts.containsKey(label));
    for(int i=0;i<ordered.size();i++) levels.add(obj("label",ordered.get(i),"rank",i,"cardCount",counts.get(ordered.get(i))));
    List<String> urls=new ArrayList<>();if(rule!=null)for(var u:rule.path("sourceUrls"))urls.add(u.asText());
    boolean complete=identitiesMatch && !cards.isEmpty() && !levels.isEmpty() && unplaced.isEmpty() && "PRIMARY_SOURCE".equals(basis);
    var taxonomy=obj("status",complete?"READY":"INCOMPLETE","referenceStatus",basis,"levels",levels,"observed",observed,"unplaced",unplaced,"sourceUrls",urls);
    if(rule!=null){for(String key:List.of("referenceScope","referenceCaveat"))if(rule.hasNonNull(key))taxonomy.put(key,rule.path(key).asText());if(rule.hasNonNull("sourcePage"))taxonomy.put("sourcePage",rule.path("sourcePage").isNumber()?rule.path("sourcePage").numberValue():rule.path("sourcePage").asText());}
    var preview=obj("status",complete?"PREVIEW_ONLY":"BLOCKED","eligible",complete,"provisional",true,"ratio",2,"policy","PROVISIONAL_PER_CARD_RATIO_2","weights",List.of());
    if(complete) {
      BigInteger total=BigInteger.ZERO;List<BigInteger> numerators=new ArrayList<>();
      for(var c:resolved){int rank=ordered.indexOf(text(c.get("resolvedRarity")));BigInteger n=BigInteger.ONE.shiftLeft(ordered.size()-1-rank);numerators.add(n);total=total.add(n);}
      List<Map<String,Object>> weights=new ArrayList<>();
      for(int i=0;i<cards.size();i++){String label=text(resolved.get(i).get("resolvedRarity"));BigInteger n=numerators.get(i);weights.add(obj("cardId",cards.get(i).get("id"),"rarity",label,"rank",ordered.indexOf(label),"numerator",n.toString(),"denominator",total.toString(),"probability",new BigDecimal(n).divide(new BigDecimal(total),MathContext.DECIMAL128)));}
      preview.put("weights",weights);
    } else preview.put("reason","PRIMARY_SOURCE_ORDER_AND_ALL_CARD_IDENTITIES_REQUIRED");
    return obj("rarityTaxonomy",taxonomy,"rarityProbabilityPreview",preview);
  }
}
