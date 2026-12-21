package com.clouddocs.document;

import com.clouddocs.auth.*;
import com.clouddocs.permission.DocumentPermissionService;
import com.clouddocs.storage.*;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentFingerprintService {
    private final DocumentRepository documents;
    private final UserRepository users;
    private final DocumentPermissionService permissions;
    private final S3StorageService storage;
    private final LocalFileStorageService local;
    private final String bucket;
    public DocumentFingerprintService(DocumentRepository documents, UserRepository users,
            DocumentPermissionService permissions, S3StorageService storage, LocalFileStorageService local,
            @Value("${aws.s3.bucket}") String bucket) {
        this.documents=documents;this.users=users;this.permissions=permissions;this.storage=storage;this.local=local;this.bucket=bucket;
    }
    // One transaction/lock per object, not one long transaction for the entire library.
    @Transactional
    public boolean scan(Long id, String expectedKey, String username) {
        User actor=users.findByUsernameIgnoreCase(username).filter(u->"ACTIVE".equalsIgnoreCase(u.getStatus()))
                .orElseThrow(()->new AccessDeniedException("Tài khoản không hoạt động"));
        Document d=documents.findForUpdate(id).orElseThrow(()->new DocumentNotFoundException(id));
        documents.refreshState(d);
        boolean admin="ADMIN".equalsIgnoreCase(actor.getRole());
        if(!d.isAvailable() || !permissions.inLibrary(d,actor) || !permissions.canView(d,username,admin))
            throw new AccessDeniedException("Không có quyền kiểm tra tài liệu này");
        if(!Objects.equals(d.getS3Key(),expectedKey) || d.getContentHash()!=null)return false;
        try {
            String hash;
            try { hash=storage.contentHash(bucket,d.getS3Key()); }
            catch(software.amazon.awssdk.services.s3.model.S3Exception ex) {
                if(ex.statusCode()!=404)throw ex;
                var resource=local.load(d.getS3Key());
                if(resource==null || !resource.exists())throw ex;
                try(var input=resource.getInputStream()){hash=FileFingerprint.sha256(input);}
            }
            // Technical cache writes must not change the user's updated_at/date filters.
            return documents.cacheContentHash(id,expectedKey,hash)==1;
        } catch(java.io.IOException ex){throw new IllegalStateException("Không đọc được nội dung tài liệu",ex);}
    }
}
