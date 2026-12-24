package in.pandac.ecommerce.returns;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ReturnDtos {

    private ReturnDtos() {}

    public record CreateReturnRequest(
            @NotNull(message = "Order ID is required")
            Integer orderId,
            @NotNull(message = "Order line ID is required")
            Integer orderLineId,
            @Positive(message = "Return quantity must be greater than zero")
            double quantity,
            @NotNull(message = "Resolution type is required (REFUND, REPLACEMENT, or EXCHANGE)")
            ReturnResolution resolutionType,
            @NotNull(message = "Return reason code is required")
            ReturnReason reasonCode,
            @Size(max = 1000, message = "Reason details must not exceed 1000 characters")
            String reasonDetails,
            @Size(max = 512, message = "Evidence reference is too long")
            String evidenceUrl,
            String idempotencyKey
    ) {}

    public record AdminDecisionRequest(
            @Size(max = 1000, message = "Admin notes must not exceed 1000 characters")
            String adminNotes
    ) {}

    public record SchedulePickupRequest(
            @Size(max = 100, message = "Carrier name must not exceed 100 characters")
            String carrier,
            LocalDateTime scheduledAt,
            @Size(max = 500, message = "Notes must not exceed 500 characters")
            String notes
    ) {}

    public record QcInspectionRequest(
            @NotNull(message = "QC passed flag is required")
            Boolean passed,
            @Size(max = 500, message = "QC notes must not exceed 500 characters")
            String qcNotes
    ) {}

    public record ReturnHistoryEntry(
            Long id,
            String fromStatus,
            ReturnStatus toStatus,
            String actorId,
            String actorRole,
            String notes,
            LocalDateTime createdAt
    ) {}

    public record ReturnResponse(
            Long id,
            String rmaNumber,
            Integer orderId,
            String orderReference,
            Integer orderLineId,
            Integer productId,
            String productName,
            String customerId,
            String customerEmail,
            double quantity,
            BigDecimal refundAmount,
            ReturnResolution resolutionType,
            ReturnReason reasonCode,
            String reasonDetails,
            String evidenceUrl,
            ReturnStatus status,
            ReturnQcResult qcResult,
            String qcNotes,
            String pickupLabel,
            String pickupCarrier,
            LocalDateTime pickupScheduledAt,
            String refundReferenceId,
            String creditNoteNumber,
            Integer replacementOrderId,
            boolean stockRestored,
            String reviewedBy,
            LocalDateTime reviewedAt,
            String adminNotes,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<ReturnHistoryEntry> timeline
    ) {}

    public record EvidenceUploadResponse(
            String filename,
            String url,
            long sizeBytes
    ) {}
}
