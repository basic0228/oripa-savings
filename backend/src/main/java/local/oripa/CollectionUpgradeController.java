package local.oripa;
import java.util.*;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.web.bind.annotation.*;import static local.oripa.Api.*;
@RestController @RequestMapping("/api/v1/me/collection/cards/{card}") class CollectionUpgradeController {
 record Upgrade(@NotNull UUID clientRequestId,@NotNull @Min(1) @Max(2) Integer targetLevel){}record Undo(@NotNull UUID clientRequestId){}
 final CollectionUpgradeService service;CollectionUpgradeController(CollectionUpgradeService service){this.service=service;}
 @GetMapping("/upgrade-preview") Map<String,Object> preview(@PathVariable UUID card){return ok(service.preview(card));}
 @PostMapping("/upgrade") Map<String,Object> upgrade(@PathVariable UUID card,@Valid @RequestBody Upgrade body){return ok(service.upgrade(card,body.clientRequestId(),body.targetLevel()));}
 @PostMapping("/upgrades/{action}/undo") Map<String,Object> undo(@PathVariable UUID card,@PathVariable UUID action,@Valid @RequestBody Undo body){return ok(service.undo(card,action,body.clientRequestId()));}
}
