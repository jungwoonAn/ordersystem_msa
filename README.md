# ordersystem_msa

Spring Cloud로 주문 시스템의 MSA(Microservice Architecture) 환경을 단계별로 구축하는 학습 프로젝트입니다.

회원(member), 상품(product), 주문(ordering) 서비스를 분리하고, 서비스 간 통신 방식을 단계적으로 발전시켜 나갑니다.

## 로드맵

| Step | 주제 | 핵심 내용 | 상태 |
|---|---|---|---|
| 1 | MSA 기본 구성 | Eureka, API Gateway, 서비스 분리, `RestTemplate` 동기 요청 | ✅ 완료 |
| 2 | 선언적 HTTP 클라이언트 | `RestTemplate` → `FeignClient` 동기 요청 | ✅ 완료 |
| 3 | 이벤트 기반 통신 | Kafka를 활용한 재고 비동기 처리 | ⬜ 예정 |
| 4 | 설정 중앙화 | Config Server, Spring Cloud Bus를 통한 yml 실시간 갱신 | ⬜ 예정 |
| 5 | 장애 대응 | Circuit Breaker 적용 | ⬜ 예정 |

## 기술 스택

- Java 17
- Spring Boot 3.4.2
- Spring Cloud 2024.0.1 (Netflix Eureka, Spring Cloud Gateway, OpenFeign)
- Spring Data JPA, MySQL
- Redis (Refresh Token 저장)
- JWT (jjwt 0.11.5)
- Gradle

---

## Step 1. Eureka + API Gateway + RestTemplate

> Step 1 시점의 코드: [`61ada51`](https://github.com/jungwoonAn/ordersystem_msa/tree/61ada51). 실행 방법과 API는 이후 Step에도 동일하게 적용됩니다.

### 아키텍처

```mermaid
flowchart LR
    C[Client] -->|HTTP| G[API Gateway :8080<br/>JWT 검증]
    G -->|/member-service/**| M[member-service]
    G -->|/product-service/**| P[product-service]
    G -->|/ordering-service/**| O[ordering-service]
    O -->|RestTemplate 동기 요청<br/>재고 조회 / 차감| P
    M --> R[(Redis)]
    M --> DB[(MySQL)]
    P --> DB
    O --> DB
    E[Eureka Server :8761]
    G -.서비스 조회.-> E
    M -.등록.-> E
    P -.등록.-> E
    O -.등록·조회.-> E
```

### 모듈 구성

| 디렉터리 | 서비스명 | 포트 | 역할 |
|---|---|---|---|
| `eureka/` | `eureka-server` | 8761 | 서비스 등록 및 조회 (Service Discovery) |
| `apigateway/` | `api-gateway` | 8080 | 라우팅, JWT 검증, CORS 처리 |
| `member/` | `member-service` | 임의 할당 | 회원가입, 로그인, 토큰 재발급 |
| `product/` | `product-service` | 임의 할당 | 상품 등록, 조회, 재고 차감 |
| `ordering/` | `ordering-service` | 임의 할당 | 주문 생성 |
| `configserver/` | - | - | Step 4용 디렉터리. 현재는 모놀리식 버전 코드가 들어 있으며 Step 1에서는 실행하지 않음 |

각 디렉터리는 독립된 Gradle 프로젝트입니다.

### 핵심 동작

**API Gateway 라우팅**

- `lb://{서비스명}`으로 Eureka에 등록된 인스턴스를 찾아 전달합니다.
- `StripPrefix=1`로 첫 번째 경로를 제거합니다.
  - `/member-service/member/create` → member-service의 `/member/create`

**인증 흐름**

1. member-service가 로그인 시 Access Token과 Refresh Token을 발급합니다. Refresh Token은 Redis에 저장합니다.
2. API Gateway의 `JwtAuthFilter`가 Access Token을 검증합니다.
3. 검증에 성공하면 `X-User-Id`, `X-User-Role` 헤더를 추가해 각 서비스로 전달합니다.

인증 없이 접근할 수 있는 경로: `/member/create`, `/member/doLogin`, `/member/refresh-token`, `/product/list`(API는 아직 없음)

**주문 생성 (서비스 간 동기 요청)**

`ordering-service`는 `@LoadBalanced RestTemplate`을 사용해 IP·포트 대신 서비스명으로 `product-service`를 호출합니다.

1. `GET http://product-service/product/{id}` : 재고 조회
2. 재고가 부족하면 예외 발생
3. `PUT http://product-service/product/updatestock` : 재고 차감
4. 주문 저장

### 실행 방법

**1. 사전 준비**

- JDK 17
- MySQL (`localhost:3306`)
- Redis (`localhost:6379`)

```sql
CREATE DATABASE ordermsa;
```

DB 계정 정보는 `member`, `product`, `ordering`의 `application.yml`에서 환경에 맞게 수정합니다.

> `ddl-auto: create` 설정이므로 서비스를 재시작하면 해당 서비스의 테이블 데이터가 초기화됩니다.

**2. 서비스 실행**

Eureka를 먼저 실행한 뒤, 나머지를 각각 별도 터미널에서 실행합니다.

```bash
cd eureka     && ./gradlew bootRun
cd apigateway && ./gradlew bootRun
cd member     && ./gradlew bootRun
cd product    && ./gradlew bootRun
cd ordering   && ./gradlew bootRun
```

Windows에서는 `./gradlew` 대신 `gradlew.bat`을 사용합니다.

**3. 등록 확인**

<http://localhost:8761> 에서 `API-GATEWAY`, `MEMBER-SERVICE`, `PRODUCT-SERVICE`, `ORDERING-SERVICE`가 등록됐는지 확인합니다.

### API

모든 요청은 API Gateway(`http://localhost:8080`)를 통합니다.

| Method | 경로 | 인증 | 설명 |
|---|---|---|---|
| POST | `/member-service/member/create` | X | 회원가입 (JSON) |
| POST | `/member-service/member/doLogin` | X | 로그인 (JSON) |
| POST | `/member-service/member/refresh-token` | X | Access Token 재발급 (JSON) |
| POST | `/product-service/product/create` | O | 상품 등록 (form data) |
| GET | `/product-service/product/{id}` | O | 상품 상세 조회 |
| PUT | `/product-service/product/updatestock` | O | 재고 차감 (JSON) |
| POST | `/ordering-service/ordering/create` | O | 주문 생성 (JSON) |

### 호출 예시

```bash
# 1. 회원가입
curl -X POST http://localhost:8080/member-service/member/create \
  -H "Content-Type: application/json" \
  -d '{"name":"user1","email":"user1@example.com","password":"12341234"}'

# 2. 로그인 (응답의 token 값을 복사)
curl -X POST http://localhost:8080/member-service/member/doLogin \
  -H "Content-Type: application/json" \
  -d '{"email":"user1@example.com","password":"12341234"}'

TOKEN=<발급받은 token>

# 3. 상품 등록
curl -X POST http://localhost:8080/product-service/product/create \
  -H "Authorization: Bearer $TOKEN" \
  -d "name=apple&price=1000&stockQuantity=100"

# 4. 주문 생성
curl -X POST http://localhost:8080/ordering-service/ordering/create \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"productId":1,"productCount":2}'

# 5. 재고 확인 (100 → 98)
curl http://localhost:8080/product-service/product/1 \
  -H "Authorization: Bearer $TOKEN"
```

### Step 1의 한계와 다음 과제

- URL, 헤더, 요청 객체를 직접 조립해야 해서 호출 코드가 장황합니다. → **Step 2 FeignClient**
- 주문 요청이 `product-service`의 응답에 직접 의존합니다. → **Step 3 Kafka**
- 재고 차감 후 주문 저장에 실패해도 차감된 재고는 복구되지 않습니다. → **Step 3에서 보상 처리 검토**
- 설정 값이 서비스마다 중복되고, 변경하려면 재시작해야 합니다. → **Step 4 Config Server**
- `product-service` 장애가 주문 서비스로 전파됩니다. → **Step 5 Circuit Breaker**

---

## Step 2. FeignClient

`ordering-service`에서 `product-service`를 호출하는 방식을 `RestTemplate`에서 OpenFeign으로 바꿨습니다. 호출은 여전히 **동기 방식**이며, 아키텍처·실행 방법·외부 API는 Step 1과 같습니다.

### 변경 사항

| 파일 | 변경 내용 |
|---|---|
| `ordering/build.gradle` | `spring-cloud-starter-openfeign` 의존성 추가 |
| `OrderingApplication.java` | `@EnableFeignClients` 추가 |
| `ProductFeign.java` (신규) | `product-service` 호출용 인터페이스 |
| `OrderingService.java` | `orderFeignKafkaCreate()` 추가 |
| `OrderingController.java` | 주문 생성 시 `orderFeignKafkaCreate()` 호출 |
| `ProductController.java` | 상품 상세 조회에 `X-User-Id` 헤더 필수 |

> `orderFeignKafkaCreate()`는 Step 3의 Kafka 적용을 염두에 둔 이름이며, 현재는 Kafka를 사용하지 않습니다.
> 기존 `RestTemplate` 방식의 `orderCreate()`는 비교용으로 남아 있습니다.

### FeignClient 선언

```java
// name: eureka에 등록된 호출할 서비스의 이름
@FeignClient(name = "product-service")
public interface ProductFeign {

    @GetMapping("/product/{productId}")
    ProductDto getProductById(@PathVariable Long productId,
                              @RequestHeader("X-User-Id") String userId);

    @PutMapping("/product/updatestock")
    void updateProductStock(@RequestBody ProductUpdateStockDto productUpdateStockDto);
}
```

### RestTemplate과 비교

| 구분 | RestTemplate (Step 1) | FeignClient (Step 2) |
|---|---|---|
| 호출 방식 | URL 문자열을 조립해 `exchange()` 호출 | 인터페이스 메서드 호출 |
| 헤더·본문 | `HttpHeaders`, `HttpEntity` 직접 생성 | 어노테이션으로 선언 |
| 응답 처리 | `ResponseEntity`에서 본문 추출 | 반환 타입으로 바로 매핑 |
| 로드밸런싱 | `@LoadBalanced` 필요 | 서비스명(`name`) 지정으로 자동 적용 |

```java
// 재고 조회: Step 1
HttpHeaders httpHeaders = new HttpHeaders();
httpHeaders.set("X-User-Id", userId);
HttpEntity<String> httpEntity = new HttpEntity<>(httpHeaders);
ProductDto productDto = restTemplate.exchange(
        "http://product-service/product/" + orderDto.getProductId(),
        HttpMethod.GET, httpEntity, ProductDto.class).getBody();

// 재고 조회: Step 2
ProductDto productDto = productFeign.getProductById(orderDto.getProductId(), userId);
```

### Step 2의 한계와 다음 과제

- 주문 요청이 여전히 `product-service`의 응답을 기다립니다. → **Step 3 Kafka**
- 재고 차감 후 주문 저장에 실패해도 차감된 재고는 복구되지 않습니다. → **Step 3에서 보상 처리 검토**
- `product-service`의 오류나 지연이 주문 서비스로 전파됩니다. `FeignException`을 따로 처리하지 않아 호출이 실패하면 500 응답이 반환됩니다. → **Step 5 Circuit Breaker**

---

## Step 3 ~ 5 (예정)

### Step 3. Kafka 비동기 재고 처리

- 주문 생성 시 재고 차감 이벤트를 발행하고 `product-service`가 소비
- 로컬 Kafka 실행용 파일: `ordering/docker-compose.yml`

### Step 4. Config Server + Spring Cloud Bus

- 서비스별 `application.yml`을 중앙에서 관리
- 재시작 없이 변경된 설정을 각 서비스에 반영

### Step 5. Circuit Breaker

- 서비스 간 호출에 Circuit Breaker와 fallback 적용
- 장애 전파 차단
