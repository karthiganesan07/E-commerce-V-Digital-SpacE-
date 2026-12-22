package in.pandac.ecommerce.customer;

import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class CustomerMapper {

    public Customer toCustomer(CustomerRequest request) {
        if (request == null) {
            return null;
        }
        String normalizedEmail = request.email() != null ? request.email().trim().toLowerCase() : null;
        Instant now = Instant.now();
        return Customer.builder()
                .id(request.id())
                .firstname(request.firstname() != null ? request.firstname().trim() : null)
                .lastname(request.lastname() != null ? request.lastname().trim() : null)
                .email(normalizedEmail)
                .address(request.address())
                .role(Role.CUSTOMER)
                .createdDate(now)
                .lastModifiedDate(now)
                .build();
    }

    public CustomerResponse fromCustomer(Customer customer) {
        if (customer == null) {
            return null;
        }
        return new CustomerResponse(
                customer.getId(),
                customer.getFirstname(),
                customer.getLastname(),
                customer.getEmail(),
                customer.getAddress(),
                customer.getRole() != null ? customer.getRole() : Role.CUSTOMER
        );
    }
}
