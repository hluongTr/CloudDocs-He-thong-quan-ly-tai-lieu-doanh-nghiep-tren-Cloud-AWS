package com.clouddocs.document;

import com.clouddocs.auth.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DocumentDataTest {
    final DocumentService base=mock(DocumentService.class);
    final DocumentRepository docs=mock(DocumentRepository.class);
    final UserRepository users=mock(UserRepository.class);
    final DocumentSearchService service=new DocumentSearchService(base,docs,users);
    User actor,owner,other; Document it,hr;
    User user(long id,String name,String role,String department){User u=new User();ReflectionTestUtils.setField(u,"id",id);u.setUsername(name);u.setRole(role);u.setStatus("ACTIVE");u.setDepartment(department);return u;}
    Document document(long id,User owner,String label,String instant){Document d=new Document();ReflectionTestUtils.setField(d,"id",id);d.setOwnerId(owner.getId());d.setDepartment(label);d.setTitle("Report "+id);d.setFileName("report.pdf");ReflectionTestUtils.setField(d,"createdAt",Instant.parse(instant));ReflectionTestUtils.setField(d,"updatedAt",Instant.parse("2026-12-13T00:00:00Z"));return d;}
    DocumentDtos.DocumentResponse response(Document d){return new DocumentDtos.DocumentResponse(d.getId(),d.getTitle(),"",d.getFileName(),"PDF",5L,"Owner",d.getDepartment(),"ACTIVE",d.getUpdatedAt().toString(),"VIEW",true,null,false,d.getCreatedAt().toString(),null,d.getDepartment());}
    @BeforeEach void setup(){
        actor=user(1,"manager","MANAGER","IT");owner=user(2,"worker","USER","IT");other=user(3,"hr","USER","HR");
        it=document(10,owner,"Old label","2026-12-01T17:00:00Z");hr=document(11,other,"IT","2026-12-02T16:59:59Z");
        when(users.findByUsernameIgnoreCase("manager")).thenReturn(Optional.of(actor));
        when(users.findAllById(any())).thenReturn(List.of(owner,other));
        when(base.findAll(null,null,null,"manager")).thenReturn(List.of(response(it),response(hr)));
        when(docs.findAllById(any())).thenReturn(List.of(it,hr));
    }
    @Test void managerScopeUsesCurrentOwnerMembershipNotDocumentLabel(){
        var result=service.search(null,null,"IT",null,null,"created","department","manager");
        assertEquals(List.of(10L),result.stream().map(DocumentDtos.DocumentResponse::id).toList());assertEquals("IT",result.getFirst().ownerDepartment());
    }
    @Test void managerCannotRequestAnotherDepartmentEvenWhenShared(){assertThrows(AccessDeniedException.class,()->service.search(null,null,"HR",null,null,"created","department","manager"));verifyNoInteractions(base);}
    @Test void movingOwnerRemovesDepartmentVisibility(){owner.setDepartment("HR");assertTrue(service.search(null,null,null,null,null,"created","department","manager").isEmpty());}
    @Test void adminSeesAllDepartmentsAndCanFilterOne(){actor.setRole("ADMIN");assertEquals(2,service.search(null,null,null,null,null,"created","department","manager").size());assertEquals(11L,service.search(null,null,"HR",null,null,"created","department","manager").getFirst().id());}
    @Test void ordinaryAndUnassignedManagerCannotOpenDepartmentData(){actor.setRole("USER");assertThrows(AccessDeniedException.class,()->service.search(null,null,null,null,null,"created","department","manager"));actor.setRole("MANAGER");actor.setDepartment("Chưa cập nhật");assertThrows(AccessDeniedException.class,()->service.search(null,null,null,null,null,"created","department","manager"));}
    @Test void datesIncludeBothEndsInVietnamCalendar(){
        LocalDate day=LocalDate.of(2026,12,2);
        assertTrue(DocumentSearchService.within(Instant.parse("2026-12-01T17:00:00Z"),day,day));
        assertTrue(DocumentSearchService.within(Instant.parse("2026-12-02T16:59:59.999Z"),day,day));
        assertFalse(DocumentSearchService.within(Instant.parse("2026-12-01T16:59:59Z"),day,day));
        assertFalse(DocumentSearchService.within(Instant.parse("2026-12-02T17:00:00Z"),day,day));
    }
    @Test void reversedRangeAndUnknownFieldsAreRejected(){assertThrows(IllegalArgumentException.class,()->service.search(null,null,null,LocalDate.of(2026,12,3),LocalDate.of(2026,12,2),"created","library","manager"));assertThrows(IllegalArgumentException.class,()->service.search(null,null,null,null,null,"garbage","library","manager"));}
    @Test void createdAndUpdatedFiltersAreIndependent(){actor.setRole("ADMIN");LocalDate day=LocalDate.of(2026,12,2);assertEquals(2,service.search(null,null,null,day,day,"created","department","manager").size());assertTrue(service.search(null,null,null,day,day,"updated","department","manager").isEmpty());}
    @Test void inactiveAccountCannotSearch(){actor.setStatus("LOCKED");assertThrows(AccessDeniedException.class,()->service.search(null,null,null,null,null,"created","library","manager"));}
}
