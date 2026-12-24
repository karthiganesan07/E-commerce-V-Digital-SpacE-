package in.pandac.ecommerce.customer;

import in.pandac.ecommerce.exception.UnauthorizedException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/customers/me/addresses")
@RequiredArgsConstructor
public class CustomerAddressController {

    private final CustomerService customerService;

    @GetMapping
    public ResponseEntity<List<SavedAddress>> listMyAddresses(
            @RequestHeader(value = "X-User-Id", required = false) String userId
    ) {
        return ResponseEntity.ok(customerService.listSavedAddresses(requireUserId(userId)));
    }

    @PostMapping
    public ResponseEntity<List<SavedAddress>> addMyAddress(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestBody @Valid SavedAddressRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerService.addSavedAddress(requireUserId(userId), request));
    }

    @PutMapping("/{addressId}")
    public ResponseEntity<List<SavedAddress>> updateMyAddress(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable String addressId,
            @RequestBody @Valid SavedAddressRequest request
    ) {
        return ResponseEntity.ok(customerService.updateSavedAddress(requireUserId(userId), addressId, request));
    }

    @DeleteMapping("/{addressId}")
    public ResponseEntity<List<SavedAddress>> deleteMyAddress(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable String addressId
    ) {
        return ResponseEntity.ok(customerService.deleteSavedAddress(requireUserId(userId), addressId));
    }

    @PatchMapping("/{addressId}/default")
    public ResponseEntity<List<SavedAddress>> setDefaultAddress(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable String addressId
    ) {
        return ResponseEntity.ok(customerService.setDefaultSavedAddress(requireUserId(userId), addressId));
    }

    private String requireUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Authentication required to manage shipping addresses.");
        }
        return userId.trim();
    }
}
