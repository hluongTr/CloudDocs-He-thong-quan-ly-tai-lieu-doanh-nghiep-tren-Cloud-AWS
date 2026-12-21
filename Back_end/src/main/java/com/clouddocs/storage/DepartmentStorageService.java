package com.clouddocs.storage;

import com.clouddocs.auth.*;
import com.clouddocs.department.*;
import com.clouddocs.document.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;

@Service
@Transactional(readOnly=true)
public class DepartmentStorageService {
    private final UserRepository users;
    private final DocumentRepository documents;
    private final DepartmentRepository departments;
    public DepartmentStorageService(UserRepository users,DocumentRepository documents,DepartmentRepository departments){
        this.users=users;this.documents=documents;this.departments=departments;
    }
    public record Usage(String department,long usedBytes,long documentCount,long missingSizeCount){}
    private static String key(String value){return value==null?"":value.trim().toLowerCase(Locale.ROOT);}
    private static final class Total {String name;long bytes,count,missing;Total(String name){this.name=name;}}
    public List<Usage> usage(String username){
        User actor=users.findByUsernameIgnoreCase(username).filter(u->"ACTIVE".equalsIgnoreCase(u.getStatus()))
                .orElseThrow(()->new AccessDeniedException("Tài khoản không hoạt động"));
        boolean admin="ADMIN".equalsIgnoreCase(actor.getRole());
        if(!admin && !DepartmentScope.manager(actor))return List.of();
        if(!admin && !DepartmentScope.assigned(actor))return List.of();
        Map<String,Total> totals=new LinkedHashMap<>();
        if(admin)for(Department dept:departments.findAllByOrderByNameAsc())totals.put(key(dept.getName()),new Total(dept.getName()));
        else totals.put(key(actor.getDepartment()),new Total(actor.getDepartment().trim()));
        List<Document> stored=(admin?documents.findAll():documents.findStoredForDepartment(actor.getDepartment())).stream().filter(d->!d.isPurged()).toList();
        Map<Long,User> owners=new HashMap<>();
        users.findAllById(stored.stream().map(Document::getOwnerId).filter(Objects::nonNull).distinct().toList()).forEach(u->owners.put(u.getId(),u));
        for(Document doc:stored){
            User owner=owners.get(doc.getOwnerId());
            String name=owner!=null&&DepartmentScope.assigned(owner)?owner.getDepartment().trim():"Chưa phân phòng";
            String k=key(name);
            if(!admin && !k.equals(key(actor.getDepartment())))continue;
            Total total=totals.computeIfAbsent(k,ignored->new Total(name));total.count++;
            if(doc.getFileSize()==null||doc.getFileSize()<0)total.missing++;else total.bytes=Math.addExact(total.bytes,doc.getFileSize());
        }
        return totals.values().stream().map(t->new Usage(t.name,t.bytes,t.count,t.missing))
                .sorted(Comparator.comparingLong(Usage::usedBytes).reversed().thenComparing(Usage::department)).toList();
    }
}
