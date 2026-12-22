package in.pandac.ecommerce.wishlist;

import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.product.Product;
import in.pandac.ecommerce.product.ProductMapper;
import in.pandac.ecommerce.product.ProductRepository;
import in.pandac.ecommerce.product.ProductResponse;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final ProductRepository productRepository;
    private final ProductMapper productMapper;

    public List<ProductResponse> getWishlist(String customerId) {
        requireUser(customerId);
        return wishlistRepository.findAllByCustomerIdOrderByCreatedAtDesc(customerId)
                .stream()
                .map(WishlistItem::getProduct)
                .filter(Product::isActive)
                .map(productMapper::toProductResponse)
                .toList();
    }

    @Transactional
    public ProductResponse add(String customerId, Integer productId) {
        requireUser(customerId);
        Product product = productRepository.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> new EntityNotFoundException("Product not found with ID: " + productId));

        if (!wishlistRepository.existsByCustomerIdAndProductId(customerId, productId)) {
            wishlistRepository.save(WishlistItem.builder()
                    .customerId(customerId)
                    .product(product)
                    .createdAt(LocalDateTime.now())
                    .build());
        }
        return productMapper.toProductResponse(product);
    }

    @Transactional
    public void remove(String customerId, Integer productId) {
        requireUser(customerId);
        wishlistRepository.findByCustomerIdAndProductId(customerId, productId)
                .ifPresent(wishlistRepository::delete);
    }

    private void requireUser(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new UnauthorizedException("Authentication required.");
        }
    }
}
