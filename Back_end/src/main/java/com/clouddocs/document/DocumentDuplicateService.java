package com.clouddocs.document;

import com.clouddocs.auth.*;
import com.clouddocs.permission.DocumentPermissionService;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class DocumentDuplicateService {
    private final DocumentRepository documents;
    private final UserRepository users;
    private final DocumentPermissionService permissions;
    private final DocumentFingerprintService fingerprints;
    private final com.clouddocs.work.WorkTaskRepository workTasks;
    public DocumentDuplicateService(DocumentRepository documents,UserRepository users,
            DocumentPermissionService permissions,DocumentFingerprintService fingerprints,com.clouddocs.work.WorkTaskRepository workTasks){
        this.documents=documents;this.users=users;this.permissions=permissions;this.fingerprints=fingerprints;this.workTasks=workTasks;
    }
    public record Entry(Long id,String title,String fileName,String owner,String department,Long size,boolean canTrash,String blockedReason){}
    public record Group(String hash,List<Entry> documents){}
    public record Result(List<Group> groups,int unverified,int scanned,int failed){}
    private List<Document> visible(String username){
        User actor=users.findByUsernameIgnoreCase(username).filter(u->"ACTIVE".equalsIgnoreCase(u.getStatus()))
                .orElseThrow(()->new AccessDeniedException("Tài khoản không hoạt động"));
        boolean admin="ADMIN".equalsIgnoreCase(actor.getRole());
        List<Document> candidates=admin?documents.findAll():DepartmentScope.manager(actor)&&DepartmentScope.assigned(actor)
                ?documents.findAccessibleForManager(actor.getId(),actor.getDepartment()):documents.findByOwnerId(actor.getId());
        return candidates.stream().filter(Document::isAvailable).filter(d->permissions.inLibrary(d,actor))
                .filter(d->permissions.canView(d,username,admin)).toList();
    }
    public Result list(String username){return result(visible(username),0,0,username);}
    public Result scan(String username){
        int scanned=0,failed=0;
        for(Document d:visible(username).stream().filter(x->x.getContentHash()==null).limit(20).toList()){
            try{if(fingerprints.scan(d.getId(),d.getS3Key(),username))scanned++;}
            catch(RuntimeException ex){failed++;org.slf4j.LoggerFactory.getLogger(getClass()).warn("Không kiểm tra được dấu vân tay tài liệu {}",d.getId(),ex);}
        }
        return result(visible(username),scanned,failed,username);
    }
    private Result result(List<Document> scope,int scanned,int failed,String username){
        User actor=users.findByUsernameIgnoreCase(username).orElseThrow(()->new AccessDeniedException("Tài khoản không hoạt động"));
        Set<Long> reports=scope.isEmpty()?Set.of():new HashSet<>(workTasks.findReportDocumentIds(scope.stream().map(Document::getId).toList()));
        Map<String,List<Document>> byHash=new LinkedHashMap<>();
        scope.stream().filter(d->d.getContentHash()!=null).forEach(d->byHash.computeIfAbsent(d.getContentHash(),x->new ArrayList<>()).add(d));
        var names=DocumentOwnerNames.resolve(scope,users);
        List<Group> groups=byHash.entrySet().stream().filter(e->e.getValue().size()>1)
                .map(e->new Group(e.getKey(),e.getValue().stream().map(d->new Entry(d.getId(),d.getTitle(),d.getFileName(),DocumentOwnerNames.name(d,names),d.getDepartment(),d.getFileSize(),canTrash(d,actor,reports),blockedReason(d,actor,reports))).toList())).toList();
        return new Result(groups,(int)scope.stream().filter(d->d.getContentHash()==null).count(),scanned,failed);
    }
    private boolean canTrash(Document d,User actor,Set<Long> reports){return !reports.contains(d.getId()) && ("ADMIN".equalsIgnoreCase(actor.getRole())||Objects.equals(d.getOwnerId(),actor.getId()));}
    private String blockedReason(Document d,User actor,Set<Long> reports){
        if(reports.contains(d.getId()))return "Đang gắn với báo cáo công việc; không xóa trong kiểm tra trùng";
        if(!canTrash(d,actor,reports))return "Chỉ chủ sở hữu hoặc ADMIN được xóa tài liệu";
        return null;
    }
}
