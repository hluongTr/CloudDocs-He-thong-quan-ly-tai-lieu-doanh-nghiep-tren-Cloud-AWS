package com.clouddocs.document;

import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/document-data")
public class DocumentDataController {
    private final DocumentSearchService search;
    private final DocumentDuplicateService duplicates;
    public DocumentDataController(DocumentSearchService search,DocumentDuplicateService duplicates){this.search=search;this.duplicates=duplicates;}
    @GetMapping
    public List<DocumentDtos.DocumentResponse> search(@RequestParam(required=false) String q,
            @RequestParam(required=false) String type,@RequestParam(required=false) String department,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="created") String dateField,@RequestParam(defaultValue="library") String scope,
            Authentication a){return search.search(q,type,department,from,to,dateField,scope,a.getName());}
    @GetMapping("/duplicates")
    public DocumentDuplicateService.Result duplicates(Authentication a){return duplicates.list(a.getName());}
    @PostMapping("/duplicates/scan")
    public DocumentDuplicateService.Result scan(Authentication a){return duplicates.scan(a.getName());}
}
