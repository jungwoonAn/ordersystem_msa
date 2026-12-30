package com.example.ordersystem.ordering.service;

import com.example.ordersystem.ordering.dto.ProductDto;
import com.example.ordersystem.ordering.dto.ProductUpdateStockDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

// name: eureka에 등록된 호출할 서비스의 이름
@FeignClient(name = "product-service")
public interface ProductFeign {
    // product 조회 (get)요청
    @GetMapping("/product/{productId}")
    ProductDto getProductById(@PathVariable Long productId,
                              @RequestHeader("X-User-Id") String userId);

    // product 재고 감소 (put)요청
    @PutMapping("/product/updatestocks")
    void updateProductStock(@RequestBody ProductUpdateStockDto productUpdateStockDto);
}
