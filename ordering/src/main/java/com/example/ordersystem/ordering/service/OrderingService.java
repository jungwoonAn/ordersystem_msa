package com.example.ordersystem.ordering.service;

import com.example.ordersystem.ordering.domain.Ordering;
import com.example.ordersystem.ordering.dto.OrderCreateDto;
import com.example.ordersystem.ordering.dto.ProductDto;
import com.example.ordersystem.ordering.dto.ProductUpdateStockDto;
import com.example.ordersystem.ordering.repository.OrderingRepository;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;


@Service
@Transactional
public class OrderingService {
    private final OrderingRepository orderingRepository;
    private final RestTemplate restTemplate;
    private final ProductFeign productFeign;

    public OrderingService(OrderingRepository orderingRepository, RestTemplate restTemplate, ProductFeign productFeign) {
        this.orderingRepository = orderingRepository;
        this.restTemplate = restTemplate;
        this.productFeign = productFeign;
    }

    public Ordering orderCreate(OrderCreateDto orderDto, String userId){
        // product 조회 (get)요청
        String productGetUrl = "http://product-service/product/" + orderDto.getProductId();

        HttpHeaders httpHeaders = new HttpHeaders();
        httpHeaders.set("X-User-Id", userId);
        HttpEntity<String> httpEntity = new HttpEntity<>(httpHeaders);

        ResponseEntity<ProductDto> response = restTemplate.exchange(productGetUrl, HttpMethod.GET, httpEntity, ProductDto.class);
        ProductDto productDto = response.getBody();

        int quantity = orderDto.getProductCount();
        if(productDto.getStockQuantity() < quantity){
            throw new IllegalArgumentException("재고 부족");
        }else {
            // product 재고 감소 (put)요청
            String productPutUrl = "http://product-service/product/updatestock";

            // 요청 헤더에 전송할 Content-Type 지정
            httpHeaders.setContentType(MediaType.APPLICATION_JSON);

            // update할 객체 만들어서 요청
            HttpEntity<ProductUpdateStockDto> updateEntity = new HttpEntity(
                    ProductUpdateStockDto.builder()
                            .productId(orderDto.getProductId())
                            .productQnantity(orderDto.getProductCount())
                            .build()
                    , httpHeaders
            );

            restTemplate.exchange(productPutUrl, HttpMethod.PUT, updateEntity, Void.class);

        }
        Ordering ordering = Ordering.builder()
                .memberId(Long.parseLong(userId))
                .productId(orderDto.getProductId())
                .quantity(orderDto.getProductCount())
                .build();
        orderingRepository.save(ordering);
        return  ordering;
    }

    public Ordering orderFeignKafkaCreate(OrderCreateDto orderDto, String userId){
        // product 조회 (get)요청
        ProductDto productDto = productFeign.getProductById(orderDto.getProductId(), userId);

        int quantity = orderDto.getProductCount();
        if(productDto.getStockQuantity() < quantity){
            throw new IllegalArgumentException("재고 부족");
        }else {
            // product 재고 감소 (put)요청
            productFeign.updateProductStock(ProductUpdateStockDto.builder()
                    .productId(orderDto.getProductId())
                    .productQnantity(orderDto.getProductCount())
                    .build());
        }
        Ordering ordering = Ordering.builder()
                .memberId(Long.parseLong(userId))
                .productId(orderDto.getProductId())
                .quantity(orderDto.getProductCount())
                .build();
        orderingRepository.save(ordering);
        return  ordering;
    }
}
