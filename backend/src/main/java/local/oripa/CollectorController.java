package local.oripa;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import static local.oripa.Api.ok;

@RestController
@RequestMapping("/api/v1")
final class CollectorController {
  private final CollectorService service;
  CollectorController(CollectorService service){this.service=service;}

  @GetMapping("/collectors/today")
  ResponseEntity<Map<String,Object>> today(@RequestParam(required=false)String cursor){return noStore(service.today(cursor));}
  @GetMapping("/me/collector-profile")
  ResponseEntity<Map<String,Object>> profile(){return noStore(service.profile());}
  @PostMapping("/me/collector-profile")
  ResponseEntity<Map<String,Object>> profile(@RequestBody CollectorService.Choice choice){return noStore(service.setProfile(choice));}
  private static ResponseEntity<Map<String,Object>> noStore(Map<String,Object> data){
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ok(data));
  }
}
