package com.clouddocs.document;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;

@Service
public class DocumentDuplicateTrashService {
    private final DocumentDuplicateService duplicates;private final DuplicateTrashItemService items;
    public DocumentDuplicateTrashService(DocumentDuplicateService duplicates,DuplicateTrashItemService items){this.duplicates=duplicates;this.items=items;}
    public record Selection(@NotNull @Positive Long id,@NotNull @Pattern(regexp="[a-f0-9]{64}") String hash){}
    public record Request(@NotEmpty @Size(max=200) List<@NotNull @Valid Selection> items){}
    public record Failure(Long id,String message){}
    public record Result(List<Long> trashedIds,List<Failure> failures,DocumentDuplicateService.Result duplicates){}
    // Each item commits/rolls back separately; one protected report must not hide successful deletions.
    public Result trash(Request request,String username){
        if(request.items()==null||request.items().isEmpty()||request.items().size()>200)throw new IllegalArgumentException("Chọn từ 1 đến 200 tài liệu");
        if(request.items().stream().anyMatch(Objects::isNull)||request.items().stream().map(Selection::id).distinct().count()!=request.items().size())throw new IllegalArgumentException("Danh sách chọn không hợp lệ hoặc bị lặp");
        Map<Long,DocumentDuplicateService.Entry> available=new HashMap<>();Map<Long,String> hashes=new HashMap<>();
        for(var group:duplicates.list(username).groups())for(var entry:group.documents()){available.put(entry.id(),entry);hashes.put(entry.id(),group.hash());}
        List<Long> deleted=new ArrayList<>();List<Failure> failed=new ArrayList<>();
        for(var selection:request.items()){
            var entry=available.get(selection.id());
            if(entry==null||!Objects.equals(hashes.get(selection.id()),selection.hash())){failed.add(new Failure(selection.id(),"Tài liệu không còn trong nhóm trùng; hãy kiểm tra lại"));continue;}
            if(!entry.canTrash()){failed.add(new Failure(selection.id(),entry.blockedReason()));continue;}
            try{items.trash(selection.id(),selection.hash(),username);deleted.add(selection.id());}
            catch(AccessDeniedException|IllegalArgumentException|IllegalStateException ex){failed.add(new Failure(selection.id(),ex.getMessage()));}
            catch(RuntimeException ex){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Không chuyển được tài liệu trùng {} vào thùng rác",selection.id(),ex);failed.add(new Failure(selection.id(),"Không xóa được tài liệu; hãy tải lại danh sách"));}
        }
        return new Result(deleted,failed,duplicates.list(username));
    }
}
