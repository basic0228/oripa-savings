package local.oripa;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CatalogRulesTest {
 @Test void onlyKnownPublicImageHostsAndSafePathsAreReturned(){
  assertEquals("https://cards.image.pokemonkorea.co.kr/a.jpg",CatalogController.imageUrl("http://cards.image.pokemonkorea.co.kr/a.jpg?private=not-returned#x"));
  for(String url:new String[]{"javascript:alert(1)","https://127.0.0.1/a","http://localhost/a","https://user:secret@cards.image.pokemonkorea.co.kr/a","https://cards.image.pokemonkorea.co.kr.evil.invalid/a","https://cards.image.pokemonkorea.co.kr:444/a"})assertNull(CatalogController.imageUrl(url));
 }
}
