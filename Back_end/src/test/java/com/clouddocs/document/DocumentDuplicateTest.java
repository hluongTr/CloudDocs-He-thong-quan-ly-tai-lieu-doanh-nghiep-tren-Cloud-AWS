package com.clouddocs.document;

import com.clouddocs.auth.*;
import com.clouddocs.permission.DocumentPermissionService;
import com.clouddocs.storage.*;
import java.io.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DocumentDuplicateTest {
    final DocumentRepository docs=mock(DocumentRepository.class);
    final UserRepository users=mock(UserRepository.class);
    final DocumentPermissionService permissions=mock(DocumentPermissionService.class);
    final DocumentFingerprintService scanner=mock(DocumentFingerprintService.class);
    final com.clouddocs.work.WorkTaskRepository workTasks=mock(com.clouddocs.work.WorkTaskRepository.class);
    final DocumentDuplicateService service=new DocumentDuplicateService(docs,users,permissions,scanner,workTasks);
    User actor;Document a,b,c;
    Document document(long id,String name,String hash){Document d=new Document();ReflectionTestUtils.setField(d,"id",id);d.setOwnerId(1L);d.setTitle(name);d.setFileName(name);d.setS3Key("documents/"+id);d.setContentHash(hash);return d;}
    @BeforeEach void setup(){actor=new User();ReflectionTestUtils.setField(actor,"id",1L);actor.setRole("USER");actor.setUsername("u");actor.setStatus("ACTIVE");actor.setDepartment("IT");a=document(1,"A.pdf","aaa");b=document(2,"Different-name.docx","aaa");c=document(3,"A.pdf","bbb");when(users.findByUsernameIgnoreCase("u")).thenReturn(Optional.of(actor));when(users.findAllById(any())).thenReturn(List.of(actor));when(docs.findByOwnerId(1L)).thenReturn(List.of(a,b,c));when(permissions.inLibrary(any(),eq(actor))).thenReturn(true);when(permissions.canView(any(),eq("u"),anyBoolean())).thenReturn(true);}
    @Test void duplicateMeansSameBytesNotSameFilename(){var result=service.list("u");assertEquals(1,result.groups().size());assertEquals(List.of(1L,2L),result.groups().getFirst().documents().stream().map(DocumentDuplicateService.Entry::id).toList());}
    @Test void inaccessibleAndTrashFilesAreExcludedBeforeGrouping(){when(permissions.canView(b,"u",false)).thenReturn(false);assertTrue(service.list("u").groups().isEmpty());when(permissions.canView(b,"u",false)).thenReturn(true);b.setStatus("TRASHED");assertTrue(service.list("u").groups().isEmpty());}
    @Test void ordinaryUserNeverQueriesGlobalDocumentInventory(){service.list("u");verify(docs).findByOwnerId(1L);verify(docs,never()).findAll();}
    @Test void managerStartsFromScopedRepositoryThenAppliesPermissions(){actor.setRole("MANAGER");when(docs.findAccessibleForManager(1L,"IT")).thenReturn(List.of(a,b));when(permissions.inLibrary(b,actor)).thenReturn(false);assertTrue(service.list("u").groups().isEmpty());verify(docs).findAccessibleForManager(1L,"IT");verify(docs,never()).findAll();}
    @Test void scanIsBoundedAndDoesNotReadKnownHashes(){var all=new ArrayList<Document>();for(long id=1;id<=25;id++)all.add(document(id,"File "+id,null));all.add(c);when(docs.findByOwnerId(1L)).thenReturn(all);when(scanner.scan(any(),anyString(),eq("u"))).thenReturn(true);var result=service.scan("u");assertEquals(20,result.scanned());verify(scanner,times(20)).scan(any(),anyString(),eq("u"));}
    @Test void scanFailureIsReportedWithoutPretendingFileIsVerified(){a.setContentHash(null);when(scanner.scan(1L,a.getS3Key(),"u")).thenThrow(new IllegalStateException("S3 unavailable"));var result=service.scan("u");assertEquals(1,result.failed());assertEquals(1,result.unverified());}
    @Test void knownSha256VectorAndChangedContent()throws Exception{assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",FileFingerprint.sha256(new ByteArrayInputStream("abc".getBytes(java.nio.charset.StandardCharsets.UTF_8))));assertNotEquals(FileFingerprint.sha256(new ByteArrayInputStream(new byte[]{1,2})),FileFingerprint.sha256(new ByteArrayInputStream(new byte[]{1,3})));}
    @Test void cacheDoesNotChangeBusinessTimestampOrReadReplacementUnderOldKey(){
        var storage=mock(S3StorageService.class);var local=mock(LocalFileStorageService.class);
        var fingerprint=new DocumentFingerprintService(docs,users,permissions,storage,local,"bucket");
        a.setContentHash(null);when(docs.findForUpdate(1L)).thenReturn(Optional.of(a));when(storage.contentHash("bucket",a.getS3Key())).thenReturn("sha");when(docs.cacheContentHash(1L,a.getS3Key(),"sha")).thenReturn(1);
        assertTrue(fingerprint.scan(1L,a.getS3Key(),"u"));verify(docs,never()).save(any());assertNull(a.getContentHash());
        clearInvocations(storage);assertFalse(fingerprint.scan(1L,"old-key","u"));verifyNoInteractions(storage);
    }
    @Test void linkedReportIsShownButCannotBeSelectedForDuplicateDeletion(){when(workTasks.findReportDocumentIds(any())).thenReturn(List.of(1L));var entries=service.list("u").groups().getFirst().documents();assertFalse(entries.getFirst().canTrash());assertNotNull(entries.getFirst().blockedReason());assertTrue(entries.get(1).canTrash());}
    @Test void managerCanInspectButCannotSelectForeignOwnedCopies(){actor.setRole("MANAGER");when(docs.findAccessibleForManager(1L,"IT")).thenReturn(List.of(a,b));a.setOwnerId(2L);b.setOwnerId(2L);assertTrue(service.list("u").groups().getFirst().documents().stream().noneMatch(DocumentDuplicateService.Entry::canTrash));}
}
