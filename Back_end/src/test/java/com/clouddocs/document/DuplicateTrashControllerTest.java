package com.clouddocs.document;
import org.junit.jupiter.api.Test;import com.clouddocs.common.ApiExceptionHandler;import org.springframework.test.web.servlet.setup.MockMvcBuilders;import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.mockito.Mockito.*;import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class DuplicateTrashControllerTest {
 final DocumentDuplicateTrashService service=mock(DocumentDuplicateTrashService.class);
 final org.springframework.test.web.servlet.MockMvc mvc=MockMvcBuilders.standaloneSetup(new DocumentDuplicateTrashController(service)).setControllerAdvice(new ApiExceptionHandler()).build();
 @Test void rejectsEmptyListInvalidHashAndRepeatedPayloadBeforeMutations()throws Exception{for(String json:new String[]{"{\"items\":[]}","{\"items\":[{\"id\":1,\"hash\":\"wrong\"}]}","{\"items\":[null]}"})mvc.perform(post("/api/document-data/duplicates/trash").principal(new UsernamePasswordAuthenticationToken("u",null)).contentType("application/json").content(json)).andExpect(status().isBadRequest());verifyNoInteractions(service);}
 @Test void passesAuthenticatedActorAndValidatedHash()throws Exception{mvc.perform(post("/api/document-data/duplicates/trash").principal(new UsernamePasswordAuthenticationToken("u",null)).contentType("application/json").content("{\"items\":[{\"id\":1,\"hash\":\""+"a".repeat(64)+"\"}]}" )).andExpect(status().isOk());verify(service).trash(any(),eq("u"));}
}
