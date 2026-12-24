package in.pandac.ecommerce.customer;

import in.pandac.ecommerce.auth.AuthDtos.ProfileUpdateRequest;
import in.pandac.ecommerce.exception.CustomerNotFoundException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang.StringUtils;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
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

    public List<SavedAddress> listSavedAddresses(String userId) {
        Customer customer = requireCustomer(userId);
        List<SavedAddress> list = materializeLegacyAddressIfNeeded(customer);
        return List.copyOf(list);
    }

    public List<SavedAddress> addSavedAddress(String userId, SavedAddressRequest req) {
        Customer customer = requireCustomer(userId);
        List<SavedAddress> list = materializeLegacyAddressIfNeeded(customer);
        boolean makeDefault = Boolean.TRUE.equals(req.isDefault()) || list.isEmpty();
        if (makeDefault) {
            list.forEach(a -> a.setDefault(false));
        }

        SavedAddress created = SavedAddress.builder()
                .id(UUID.randomUUID().toString())
                .label(normalizeLabel(req.label()))
                .recipientName(req.recipientName().trim())
                .phone(normalizePhone(req.phone()))
                .street(req.street().trim())
                .addressLine2(trimOrNull(req.addressLine2()))
                .houseNumber(trimOrNull(req.houseNumber()))
                .city(req.city().trim())
                .state(req.state().trim())
                .stateCode(req.stateCode().trim())
                .zipCode(req.zipCode().trim())
                .country(StringUtils.isNotBlank(req.country()) ? req.country().trim() : "India")
                .isDefault(makeDefault)
                .build();
        list.add(created);
        ensureSingleDefaultAndSyncLegacy(customer, list);
        return List.copyOf(repository.save(customer).getAddresses());
    }

    public List<SavedAddress> updateSavedAddress(String userId, String addressId, SavedAddressRequest req) {
        Customer customer = requireCustomer(userId);
        List<SavedAddress> list = materializeLegacyAddressIfNeeded(customer);
        SavedAddress target = list.stream()
                .filter(a -> a.getId() != null && a.getId().equals(addressId))
                .findFirst()
                .orElseThrow(() -> new CustomerNotFoundException("Saved address not found with ID: " + addressId));

        boolean wantDefault = Boolean.TRUE.equals(req.isDefault()) || list.size() == 1;
        if (wantDefault) {
            list.forEach(a -> a.setDefault(false));
        }

        target.setLabel(normalizeLabel(req.label()));
        target.setRecipientName(req.recipientName().trim());
        target.setPhone(normalizePhone(req.phone()));
        target.setStreet(req.street().trim());
        target.setAddressLine2(trimOrNull(req.addressLine2()));
        target.setHouseNumber(trimOrNull(req.houseNumber()));
        target.setCity(req.city().trim());
        target.setState(req.state().trim());
        target.setStateCode(req.stateCode().trim());
        target.setZipCode(req.zipCode().trim());
        target.setCountry(StringUtils.isNotBlank(req.country()) ? req.country().trim() : "India");
        if (wantDefault) {
            target.setDefault(true);
        }

        ensureSingleDefaultAndSyncLegacy(customer, list);
        return List.copyOf(repository.save(customer).getAddresses());
    }

    public List<SavedAddress> deleteSavedAddress(String userId, String addressId) {
        Customer customer = requireCustomer(userId);
        List<SavedAddress> list = materializeLegacyAddressIfNeeded(customer);
        SavedAddress target = list.stream()
                .filter(a -> a.getId() != null && a.getId().equals(addressId))
                .findFirst()
                .orElseThrow(() -> new CustomerNotFoundException("Saved address not found with ID: " + addressId));

        boolean wasDefault = target.isDefault();
        list.remove(target);
        if (wasDefault && !list.isEmpty()) {
            list.forEach(a -> a.setDefault(false));
            list.get(0).setDefault(true);
        }
        ensureSingleDefaultAndSyncLegacy(customer, list);
        return List.copyOf(repository.save(customer).getAddresses());
    }

    public List<SavedAddress> setDefaultSavedAddress(String userId, String addressId) {
        Customer customer = requireCustomer(userId);
        List<SavedAddress> list = materializeLegacyAddressIfNeeded(customer);
        SavedAddress target = list.stream()
                .filter(a -> a.getId() != null && a.getId().equals(addressId))
                .findFirst()
                .orElseThrow(() -> new CustomerNotFoundException("Saved address not found with ID: " + addressId));

        list.forEach(a -> a.setDefault(false));
        target.setDefault(true);
        ensureSingleDefaultAndSyncLegacy(customer, list);
        return List.copyOf(repository.save(customer).getAddresses());
    }

    private Customer requireCustomer(String userId) {
        return repository.findById(userId)
                .orElseThrow(() -> new CustomerNotFoundException("No customer found with the provided ID: " + userId));
    }

    private List<SavedAddress> materializeLegacyAddressIfNeeded(Customer customer) {
        List<SavedAddress> current = customer.getAddresses() != null
                ? new ArrayList<>(customer.getAddresses())
                : new ArrayList<>();
        if (current.isEmpty() && CustomerMapper.hasAnyAddressField(customer.getAddress())) {
            String fullName = ((customer.getFirstname() != null ? customer.getFirstname().trim() : "")
                    + " " + (customer.getLastname() != null ? customer.getLastname().trim() : "")).trim();
            current.add(SavedAddress.builder()
                    .id(UUID.randomUUID().toString())
                    .label("HOME")
                    .recipientName(fullName.isEmpty() ? "Customer" : fullName)
                    .street(customer.getAddress().getStreet())
                    .houseNumber(customer.getAddress().getHouseNumber())
                    .zipCode(customer.getAddress().getZipCode())
                    .country("India")
                    .isDefault(true)
                    .build());
        }
        return current;
    }

    private void ensureSingleDefaultAndSyncLegacy(Customer customer, List<SavedAddress> list) {
        if (!list.isEmpty()) {
            long defaultCount = list.stream().filter(SavedAddress::isDefault).count();
            if (defaultCount == 0) {
                list.get(0).setDefault(true);
            } else if (defaultCount > 1) {
                boolean keptFirst = false;
                for (SavedAddress item : list) {
                    if (item.isDefault()) {
                        if (!keptFirst) {
                            keptFirst = true;
                        } else {
                            item.setDefault(false);
                        }
                    }
                }
            }
            SavedAddress def = list.stream().filter(SavedAddress::isDefault).findFirst().orElse(list.get(0));
            customer.setAddress(Address.builder()
                    .street(def.getStreet())
                    .houseNumber(def.getHouseNumber())
                    .zipCode(def.getZipCode())
                    .build());
        }
        customer.setAddresses(list);
        customer.setLastModifiedDate(Instant.now());
    }

    private String normalizeLabel(String rawLabel) {
        if (rawLabel == null || rawLabel.isBlank()) {
            return "HOME";
        }
        String norm = rawLabel.trim().toUpperCase(Locale.ENGLISH);
        return switch (norm) {
            case "HOME", "WORK", "OTHER" -> norm;
            default -> norm.length() > 20 ? norm.substring(0, 20) : norm;
        };
    }

    private String normalizePhone(String rawPhone) {
        String digits = rawPhone.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            return digits.substring(2);
        }
        return digits.length() == 10 ? digits : rawPhone.trim();
    }

    private String trimOrNull(String v) {
        return (v == null || v.isBlank()) ? null : v.trim();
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
