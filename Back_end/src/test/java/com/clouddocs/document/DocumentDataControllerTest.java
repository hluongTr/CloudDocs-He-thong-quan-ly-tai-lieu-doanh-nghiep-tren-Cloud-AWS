package com.clouddocs.document;

import com.clouddocs.common.ApiExceptionHandler;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DocumentDataControllerTest {
    final DocumentSearchService search=mock(DocumentSearchService.class);
    final DocumentDuplicateService duplicates=mock(DocumentDuplicateService.class);
    final org.springframework.test.web.servlet.MockMvc mvc=MockMvcBuilders.standaloneSetup(new DocumentDataController(search,duplicates)).setControllerAdvice(new ApiExceptionHandler()).build();
    final UsernamePasswordAuthenticationToken actor=new UsernamePasswordAuthenticationToken("user",null);
    @Test void parsesIsoDatesAndScopeWithoutLosingAuthenticatedUser()throws Exception{
        mvc.perform(get("/api/document-data").principal(actor).param("from","2026-12-01").param("to","2026-12-14").param("scope","department").param("department","IT")).andExpect(status().isOk());
        verify(search).search(null,null,"IT",LocalDate.of(2026,12,1),LocalDate.of(2026,12,14),"created","department","user");
    }
    @Test void malformedDateIsBadRequestBeforeService()throws Exception{mvc.perform(get("/api/document-data").principal(actor).param("from","2026-02-31")).andExpect(status().isBadRequest());verifyNoInteractions(search);}
    @Test void scanRouteIsExplicitMutationNotAnAutomaticRead()throws Exception{
        when(duplicates.list("user")).thenReturn(new DocumentDuplicateService.Result(List.of(),0,0,0));
        when(duplicates.scan("user")).thenReturn(new DocumentDuplicateService.Result(List.of(),0,0,0));
        mvc.perform(get("/api/document-data/duplicates").principal(actor)).andExpect(status().isOk());verify(duplicates,never()).scan(anyString());
        mvc.perform(post("/api/document-data/duplicates/scan").principal(actor)).andExpect(status().isOk());verify(duplicates).scan("user");
    }
}
