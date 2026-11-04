package local.oripa.kftc;
import org.junit.jupiter.api.Test;
import local.oripa.kftc.common.*;
import static org.junit.jupiter.api.Assertions.*;
class KftcMaskPositionTest {
 @Test void visiblePrefixMiddleAndSuffixDigitsKeepTheirActualPositions(){
  assertEquals("1234-****",KftcValues.mask("1234-****"));
  assertEquals("12**34",KftcValues.mask("12**34"));
  assertEquals("****1234",KftcValues.mask("****1234"));
  assertEquals("***-4567-****",KftcValues.mask("123-4567-****"));
  assertEquals("***-****-**7890",KftcValues.mask("123-****-567890"));
  assertEquals("********",KftcValues.mask("********"));
 }
 @Test void unsafeOrUnmaskedValuesAreRejected(){
  for(String mask:new String[]{"12345678901234","bank ****1234","****1234\n","****<script>","*".repeat(41)})assertThrows(KftcFailure.class,()->KftcValues.mask(mask));
 }
}
