package in.pandac.ecommerce.returns;

import in.pandac.ecommerce.returns.ReturnDtos.AdminDecisionRequest;
import in.pandac.ecommerce.returns.ReturnDtos.CreateReturnRequest;
import in.pandac.ecommerce.returns.ReturnDtos.EvidenceUploadResponse;
import in.pandac.ecommerce.returns.ReturnDtos.QcInspectionRequest;
import in.pandac.ecommerce.returns.ReturnDtos.ReturnResponse;
import in.pandac.ecommerce.returns.ReturnDtos.SchedulePickupRequest;
import in.pandac.ecommerce.returns.ReturnEvidenceStorageService.LoadedEvidence;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/returns")
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService returnService;
    private final ReturnEvidenceStorageService evidenceStorageService;

    @PostMapping
    public ResponseEntity<ReturnResponse> createReturn(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody @Valid CreateReturnRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(returnService.createReturn(request, idempotencyKey, requesterId, requesterRole));
    }

    @GetMapping("/me")
    public ResponseEntity<List<ReturnResponse>> findMyReturns(
            @RequestHeader(value = "X-User-Id", required = false) String requesterId
    ) {
        return ResponseEntity.ok(returnService.findMyReturns(requesterId));
    }

    @PostMapping("/evidence")
    public ResponseEntity<EvidenceUploadResponse> uploadEvidence(
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(evidenceStorageService.store(file));
    }

    @GetMapping("/evidence/{filename}")
    public ResponseEntity<Resource> fetchEvidence(@PathVariable String filename) {
        LoadedEvidence loaded = evidenceStorageService.load(filename);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .contentType(loaded.mediaType())
                .body(loaded.resource());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReturnResponse> findById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String requesterId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(returnService.findById(id, requesterId, requesterRole));
    }

    @GetMapping
    public ResponseEntity<List<ReturnResponse>> findAllAdmin(
            @RequestParam(required = false) ReturnStatus status,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(returnService.findAllAdmin(status, requesterRole));
    }

    @PostMapping("/admin/{id}/approve")
    public ResponseEntity<ReturnResponse> approve(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) @Valid AdminDecisionRequest body
    ) {
        return ResponseEntity.ok(returnService.approve(id, body, adminId, requesterRole));
    }

    @PostMapping("/admin/{id}/reject")
    public ResponseEntity<ReturnResponse> reject(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) @Valid AdminDecisionRequest body
    ) {
        return ResponseEntity.ok(returnService.reject(id, body, adminId, requesterRole));
    }

    @PostMapping("/admin/{id}/schedule-pickup")
    public ResponseEntity<ReturnResponse> schedulePickup(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) @Valid SchedulePickupRequest body
    ) {
        return ResponseEntity.ok(returnService.schedulePickup(id, body, adminId, requesterRole));
    }

    @PostMapping("/admin/{id}/mark-received")
    public ResponseEntity<ReturnResponse> markReceived(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) @Valid AdminDecisionRequest body
    ) {
        return ResponseEntity.ok(returnService.markItemReceived(id, body, adminId, requesterRole));
    }

    @PostMapping("/admin/{id}/qc")
    public ResponseEntity<ReturnResponse> inspectQc(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody @Valid QcInspectionRequest body
    ) {
        return ResponseEntity.ok(returnService.inspectQc(id, body, adminId, requesterRole));
    }

    @PostMapping("/admin/{id}/complete-refund")
    public ResponseEntity<ReturnResponse> completeRefund(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole
    ) {
        return ResponseEntity.ok(returnService.completeRefund(id, adminId, requesterRole));
    }

    @PostMapping("/admin/{id}/complete-replacement")
    public ResponseEntity<ReturnResponse> completeReplacement(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) String adminId,
            @RequestHeader(value = "X-User-Role", required = false) String requesterRole,
            @RequestBody(required = false) @Valid AdminDecisionRequest body
    ) {
        return ResponseEntity.ok(returnService.completeReplacement(id, body, adminId, requesterRole));
    }
}
