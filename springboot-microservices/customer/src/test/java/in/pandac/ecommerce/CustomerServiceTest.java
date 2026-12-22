package in.pandac.ecommerce;

import in.pandac.ecommerce.customer.Address;
import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.CustomerMapper;
import in.pandac.ecommerce.customer.CustomerRepository;
import in.pandac.ecommerce.customer.CustomerRequest;
import in.pandac.ecommerce.customer.CustomerService;
import in.pandac.ecommerce.exception.CustomerNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository repository;

    @Mock
    private CustomerMapper mapper;

    @InjectMocks
    private CustomerService service;

    @Test
    void updateCustomer_updatesLastnameAndOtherNonBlankFields() {
        var existing = Customer.builder()
                .id("cust-1")
                .firstname("OldFirst")
                .lastname("OldLast")
                .email("old@example.com")
                .address(Address.builder().street("Old St").houseNumber("1").zipCode("10001").build())
                .build();
        when(repository.findById("cust-1")).thenReturn(Optional.of(existing));

        var request = new CustomerRequest(
                "cust-1",
                "NewFirst",
                "NewLast",
                "new@example.com",
                Address.builder().street("New St").houseNumber("42").zipCode("600001").build()
        );

        service.updateCustomer(request);

        var captor = ArgumentCaptor.forClass(Customer.class);
        verify(repository).save(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getFirstname()).isEqualTo("NewFirst");
        assertThat(saved.getLastname()).isEqualTo("NewLast");
        assertThat(saved.getEmail()).isEqualTo("new@example.com");
        assertThat(saved.getAddress().getStreet()).isEqualTo("New St");
    }

    @Test
    void updateCustomer_throwsNotFoundWhenMissing() {
        when(repository.findById("missing")).thenReturn(Optional.empty());
        var request = new CustomerRequest("missing", "A", "B", "a@b.com", null);

        assertThatThrownBy(() -> service.updateCustomer(request))
                .isInstanceOf(CustomerNotFoundException.class);
    }
}
