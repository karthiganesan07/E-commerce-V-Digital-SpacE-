package in.pandac.ecommerce.ai;

import in.pandac.ecommerce.ai.AiDtos.AiAdminSummaryResponse;
import in.pandac.ecommerce.ai.AiDtos.AiAssistantRequest;
import in.pandac.ecommerce.ai.AiDtos.AiAssistantResponse;
import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionRequest;
import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionResponse;
import in.pandac.ecommerce.ai.AiDtos.AiRecommendationsResponse;
import in.pandac.ecommerce.ai.AiDtos.AiSearchRequest;
import in.pandac.ecommerce.ai.AiDtos.AiSearchResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiService service;

    @PostMapping("/search")
    public ResponseEntity<AiSearchResponse> search(@RequestBody @Valid AiSearchRequest request) {
        return ResponseEntity.ok(service.search(request));
    }

    @PostMapping("/assistant")
    public ResponseEntity<AiAssistantResponse> assistant(
            @RequestBody @Valid AiAssistantRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        return ResponseEntity.ok(service.assistant(request, userId));
    }

    @GetMapping("/recommendations")
    public ResponseEntity<AiRecommendationsResponse> recommendations(
            @RequestParam(required = false) Integer productId,
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        return ResponseEntity.ok(service.recommendations(productId, userId));
    }

    @GetMapping("/admin/summary")
    public ResponseEntity<AiAdminSummaryResponse> adminSummary(
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        return ResponseEntity.ok(service.adminSummary(userRole));
    }

    @PostMapping("/admin/generate-description")
    public ResponseEntity<AiGenerateDescriptionResponse> generateDescription(
            @RequestBody @Valid AiGenerateDescriptionRequest request,
            @RequestHeader(value = "X-User-Role", required = false) String userRole
    ) {
        return ResponseEntity.ok(service.generateDescription(request, userRole));
    }
}
