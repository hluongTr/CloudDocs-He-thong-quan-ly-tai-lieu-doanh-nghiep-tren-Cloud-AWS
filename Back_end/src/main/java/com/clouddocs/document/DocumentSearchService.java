package com.clouddocs.document;

import com.clouddocs.auth.*;
import com.clouddocs.permission.DocumentPermissionService;
import java.time.*;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DocumentSearchService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final DocumentService service;
    private final DocumentRepository documents;
    private final UserRepository users;
    public DocumentSearchService(DocumentService service, DocumentRepository documents, UserRepository users) {
        this.service=service; this.documents=documents; this.users=users;
    }
    public List<DocumentDtos.DocumentResponse> search(String q, String type, String department,
            LocalDate from, LocalDate to, String dateField, String scope, String username) {
        if (from != null && to != null && from.isAfter(to)) throw new IllegalArgumentException("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
        if (!List.of("created", "updated").contains(dateField)) throw new IllegalArgumentException("Loại ngày không hợp lệ");
        if (!List.of("library", "department").contains(scope)) throw new IllegalArgumentException("Phạm vi tài liệu không hợp lệ");
        User actor=users.findByUsernameIgnoreCase(username).filter(u->"ACTIVE".equalsIgnoreCase(u.getStatus()))
                .orElseThrow(()->new AccessDeniedException("Tài khoản không hoạt động"));
        boolean admin="ADMIN".equalsIgnoreCase(actor.getRole());
        if (scope.equals("department") && !admin && !(DepartmentScope.manager(actor) && DepartmentScope.assigned(actor)))
            throw new AccessDeniedException("Chỉ ADMIN hoặc trưởng phòng đã có phòng ban được xem dữ liệu phòng ban");
        if (scope.equals("department") && !admin && department!=null && !department.isBlank()
                && !department.trim().equalsIgnoreCase(actor.getDepartment().trim()))
            throw new AccessDeniedException("Bạn chỉ được xem dữ liệu phòng ban của mình");
        var visible=service.findAll(q,type,null,username);
        var entities=documents.findAllById(visible.stream().map(DocumentDtos.DocumentResponse::id).toList());
        Map<Long,Document> byId=new HashMap<>(); entities.forEach(d->byId.put(d.getId(),d));
        Map<Long,User> owners=new HashMap<>();
        users.findAllById(entities.stream().map(Document::getOwnerId).filter(Objects::nonNull).distinct().toList()).forEach(u->owners.put(u.getId(),u));
        return visible.stream().filter(r->{
            Document d=byId.get(r.id()); if(d==null)return false;
            User owner=owners.get(d.getOwnerId());
            String ownerDepartment=owner==null?"Chưa cập nhật":Objects.toString(owner.getDepartment(),"Chưa cập nhật");
            if (scope.equals("department")) {
                if (owner==null || "DELETED".equalsIgnoreCase(owner.getStatus())) return false;
                if (!admin && !DepartmentScope.same(actor,owner)) return false;
                if (department!=null && !department.isBlank() && !ownerDepartment.trim().equalsIgnoreCase(department.trim())) return false;
            } else if (department!=null && !department.isBlank() && !department.trim().equalsIgnoreCase(r.department())) return false;
            return within(dateField.equals("created")?d.getCreatedAt():d.getUpdatedAt(),from,to);
        }).map(r->{
            Document d=byId.get(r.id()); User owner=owners.get(d.getOwnerId());
            return new DocumentDtos.DocumentResponse(r.id(),r.title(),r.description(),r.fileName(),r.fileType(),r.fileSize(),r.owner(),r.department(),r.status(),r.updatedAt(),r.access(),r.inLibrary(),r.folderId(),r.canOrganize(),r.createdAt(),r.contentHash(),owner==null?"Chưa cập nhật":owner.getDepartment());
        }).toList();
    }
    public static boolean within(Instant value, LocalDate from, LocalDate to) {
        if(from==null && to==null)return true;
        if(value==null)return false;
        LocalDate day=value.atZone(ZONE).toLocalDate();
        return (from==null || !day.isBefore(from)) && (to==null || !day.isAfter(to));
    }
}
