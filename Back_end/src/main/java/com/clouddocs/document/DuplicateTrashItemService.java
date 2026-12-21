package com.clouddocs.document;

import com.clouddocs.auth.*;
import com.clouddocs.work.WorkTaskRepository;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.security.access.AccessDeniedException;

@Service
public class DuplicateTrashItemService {
    private final DocumentRepository documents;private final UserRepository users;private final WorkTaskRepository tasks;private final DocumentService service;
    public DuplicateTrashItemService(DocumentRepository documents,UserRepository users,WorkTaskRepository tasks,DocumentService service){this.documents=documents;this.users=users;this.tasks=tasks;this.service=service;}
    // Serialize with report submission/replacement on the same document lock. Read current task links after acquiring it.
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void trash(Long id,String expectedHash,String username){
        User actor=users.findByUsernameIgnoreCase(username).filter(u->"ACTIVE".equalsIgnoreCase(u.getStatus())).orElseThrow(()->new AccessDeniedException("Tài khoản không hoạt động"));
        Document d=documents.findForUpdate(id).orElseThrow(()->new DocumentNotFoundException(id));documents.refreshState(d);
        if(!"ADMIN".equalsIgnoreCase(actor.getRole())&&!Objects.equals(d.getOwnerId(),actor.getId()))throw new AccessDeniedException("Không có quyền xóa tài liệu này");
        if(!d.isAvailable() || expectedHash==null || !expectedHash.equals(d.getContentHash()))throw new IllegalStateException("Tài liệu đã thay đổi; hãy kiểm tra trùng lại");
        if(tasks.existsByReportDocumentId(id))throw new IllegalStateException("Tài liệu đang gắn với báo cáo công việc; không thể xóa bản trùng này");
        service.delete(id,username);
    }
}
