package local.oripa;

import java.util.*;import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Current application reachability checks, not a claim that Spring itself is patched. */
class WebRenderingBoundaryTest {
 Set<Class<?>> controllers()throws Exception{var scan=new ClassPathScanningCandidateComponentProvider(false);scan.addIncludeFilter(new AnnotationTypeFilter(Controller.class));Set<Class<?>> found=new HashSet<>();for(var bean:scan.findCandidateComponents("local.oripa")){if(!bean.getBeanClassName().contains("$"))found.add(Class.forName(bean.getBeanClassName(),false,getClass().getClassLoader()));}assertFalse(found.isEmpty());return found;}
 MockMvc mvc(){var ledger=mock(LedgerService.class);when(ledger.packs()).thenReturn(List.of(Map.of("id",UUID.randomUUID(),"amountKrw",1000)));return MockMvcBuilders.standaloneSetup(new local.oripa.Controller(ledger,mock(OutboxWorker.class),new RuntimePolicy(new MockEnvironment()))).setViewResolvers((name,locale)->{throw new AssertionError("JSON API must never select an XSLT/view resolver");}).build();}
 @Test void currentMappedControllersUseResponseBodiesRatherThanImplicitViews()throws Exception{for(var type:controllers())assertTrue(AnnotatedElementUtils.hasAnnotation(type,RestController.class),type.getName());}
 @Test void noCurrentMappedEndpointDeclaresSseOrFragments()throws Exception{for(var type:controllers())for(var method:type.getDeclaredMethods()){var mapping=AnnotatedElementUtils.findMergedAnnotation(method,RequestMapping.class);if(mapping==null)continue;assertFalse(ResponseBodyEmitter.class.isAssignableFrom(method.getReturnType()),method.toString());assertFalse(method.getReturnType().getName().contains("FragmentsRendering"));assertFalse(Arrays.stream(mapping.produces()).anyMatch(v->v.contains("text/event-stream")));}}
 @Test void publicPackJsonDoesNotInvokeAnyViewResolver()throws Exception{mvc().perform(get("/api/v1/packs").accept(MediaType.APPLICATION_JSON)).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andExpect(jsonPath("$.data.items[0].amountKrw").value(1000));}
 @Test void sseAndXmlAcceptHeadersCannotTurnPackJsonIntoViewRendering()throws Exception{var mvc=mvc();for(String accept:List.of("text/event-stream","application/xml","text/html"))mvc.perform(get("/api/v1/packs").accept(accept)).andExpect(status().isNotAcceptable());}
}
