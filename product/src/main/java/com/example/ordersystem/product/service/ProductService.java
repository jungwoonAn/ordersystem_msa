package com.example.ordersystem.product.service;

import com.example.ordersystem.product.domain.Product;
import com.example.ordersystem.product.dto.ProductRegisterDto;
import com.example.ordersystem.product.dto.ProductResDto;
import com.example.ordersystem.product.dto.ProductUpdateStockDto;
import com.example.ordersystem.product.repository.ProductRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.expression.ExpressionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProductService {
    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public Product productCreate(ProductRegisterDto dto, String userId){

        Product product = productRepository.save(dto.toEntity(Long.parseLong(userId)));
        return product;
    }

    public ProductResDto productDetail(Long id) {
        Product product = productRepository.findById(id).orElseThrow(
                ()-> new EntityNotFoundException("없는 상품입니다..."));
        ProductResDto productResDto = ProductResDto.builder()
                .id(product.getId())
                .name(product.getName())
                .price(product.getPrice())
                .stockQuantity((product.getStockQuantity()))
                .build();

        return productResDto;
    }

    public Product updateStockQuantity(ProductUpdateStockDto productUpdateStockDto) {
        Product product = productRepository.findById(productUpdateStockDto.getProductId())
                .orElseThrow(()-> new EntityNotFoundException("없는 상품입니다..."));
        product.updateStockQuantity(productUpdateStockDto.getProductQnantity());
        return product;
    }
}
