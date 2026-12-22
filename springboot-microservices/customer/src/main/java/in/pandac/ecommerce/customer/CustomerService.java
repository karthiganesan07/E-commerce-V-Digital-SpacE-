package in.pandac.ecommerce.customer;

import in.pandac.ecommerce.auth.AuthDtos.ProfileUpdateRequest;
import in.pandac.ecommerce.exception.CustomerNotFoundException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang.StringUtils;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository repository;
    private final CustomerMapper mapper;

    public String createCustomer(CustomerRequest request) {
        var customer = this.repository.save(mapper.toCustomer(request));
        return customer.getId();
    }

    public void updateCustomer(CustomerRequest request) {
        var customer = this.repository.findById(request.id())
                .orElseThrow(() -> new CustomerNotFoundException(
                        String.format("Cannot update customer:: No customer found with the provided ID: %s", request.id())
                ));
        mergeCustomer(customer, request);
        customer.setLastModifiedDate(Instant.now());
        this.repository.save(customer);
    }

    public CustomerResponse updateProfile(String userId, ProfileUpdateRequest request) {
        var customer = this.repository.findById(userId)
                .orElseThrow(() -> new CustomerNotFoundException(
                        String.format("No customer found with the provided ID: %s", userId)
                ));
        if (StringUtils.isNotBlank(request.firstname())) {
            customer.setFirstname(request.firstname().trim());
        }
        if (StringUtils.isNotBlank(request.lastname())) {
            customer.setLastname(request.lastname().trim());
        }
        if (request.address() != null) {
            customer.setAddress(request.address());
        }
        customer.setLastModifiedDate(Instant.now());
        return mapper.fromCustomer(this.repository.save(customer));
    }

    private void mergeCustomer(Customer customer, CustomerRequest request) {
        if (StringUtils.isNotBlank(request.firstname())) {
            customer.setFirstname(request.firstname().trim());
        }
        if (StringUtils.isNotBlank(request.lastname())) {
            customer.setLastname(request.lastname().trim());
        }
        if (StringUtils.isNotBlank(request.email())) {
            customer.setEmail(request.email().trim().toLowerCase());
        }
        if (request.address() != null) {
            customer.setAddress(request.address());
        }
    }

    public List<CustomerResponse> findAllCustomers() {
        return this.repository.findAll()
                .stream()
                .map(this.mapper::fromCustomer)
                .collect(Collectors.toList());
    }

    public CustomerResponse findById(String id) {
        return this.repository.findById(id)
                .map(mapper::fromCustomer)
                .orElseThrow(() -> new CustomerNotFoundException(String.format("No customer found with the provided ID: %s", id)));
    }

    public boolean existsById(String id) {
        return this.repository.findById(id)
                .isPresent();
    }

    public void deleteCustomer(String id) {
        this.repository.deleteById(id);
    }
}
