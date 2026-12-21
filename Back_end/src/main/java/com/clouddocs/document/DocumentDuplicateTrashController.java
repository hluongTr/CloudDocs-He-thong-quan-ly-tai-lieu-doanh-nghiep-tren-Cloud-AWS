package com.clouddocs.document;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController
public class DocumentDuplicateTrashController {
    private final DocumentDuplicateTrashService service;
    public DocumentDuplicateTrashController(DocumentDuplicateTrashService service){this.service=service;}
    @PostMapping("/api/document-data/duplicates/trash")
    public DocumentDuplicateTrashService.Result trash(@Valid @RequestBody DocumentDuplicateTrashService.Request request,Authentication authentication){return service.trash(request,authentication.getName());}
}
