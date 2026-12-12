# 커머스 상담 데스크

## 백엔드 헥사고날 아키텍처

Spring Boot 단일 모듈에서 업무 규칙과 외부 연동을 분리합니다. [백엔드 소스](backend/src/main/java/com/toss/toy_project)에서 다음 흐름을 확인할 수 있습니다.

```mermaid
flowchart LR
  Web[REST 어댑터] --> In[주문 · 정책 · 문의 입력 포트]
  Services[애플리케이션 서비스] -. 구현 .-> In
  Services --> Domain[주문 전이 · 반품 판정 · 정책 선택]
  Services --> Out[저장소 · AI 출력 포트]
  JDBC[JDBC] -. 구현 .-> Out
  File[Markdown · JSON] -. 구현 .-> Out
  Ollama[로컬 Ollama] -. 구현 .-> Out
```

예를 들어 반품을 승인하면 웹 컨트롤러가 `OrderUseCase`를 호출합니다. `OrderService`는 승인 중 정책 버전이 바뀌지 않도록 게시와 승인을 동기화합니다. JDBC 어댑터가 주문 행을 잠근 후 `OrderTransition`이 상태·버전·기한을 검증하고, 어댑터가 주문과 반품 요청 및 이력을 한 트랜잭션에 저장합니다. 정책 게시 잠금과 문의 목록은 한 서버 프로세스 안에서만 유효합니다.

`config/DeskConfiguration`에서 서비스와 서울 시간 기준 시계를 연결합니다. `backend\gradlew.bat -p backend check bootJar`로 테스트와 패키징을 실행합니다. `check`는 도메인을 java.base만으로, 애플리케이션을 java.base와 도메인만으로 별도 컴파일해 외부 라이브러리나 어댑터를 직접 참조하는 변경을 차단합니다.

상담 화면은 **고객 문의 / 답변 작성 / 근거·가이드 / 주문 처리 / 접수 목록 / 정책 관리**의 6개 메뉴로 나뉩니다. 메뉴를 이동해도 입력 중인 문의·답변·정책 편집 내용은 유지됩니다. 문의 분석이 끝나면 답변 작성 화면으로 이동합니다.

화면 전체는 브라우저 높이에 맞춰 고정됩니다. 긴 원문·정책서·처리 이력은 실제 표시 영역 크기에 맞춰 페이지를 나누고, 접수 목록과 정책 변경 영향 사례는 이전·다음으로 이동합니다. 메시지·답변·정책을 수정하는 입력칸만 내부 스크롤을 사용합니다. 예시 문의는 드롭다운에서 선택한 뒤 접수하며, 정책 변경 영향 검토는 본문 편집과 별도 탭으로 표시합니다.

[커머스 정책서 목차와 원문](backend/src/main/resources/policies/README.md)은 주문·결제·취소·배송·배송 사고·변심 반품·하자·교환·회수·환급·혜택·특수상품의 12개 장으로 구성됩니다. 각 장에는 판단 기준, 확인 자료, 고객 안내 예시, 공식 출처와 조사 기준일이 있습니다. 법정 기준과 판매자별 운영 사례를 구분했습니다.

기본 정책은 Markdown 파일에서 불러오며 화면의 정책서와 AI 발췌에 함께 사용합니다. 기존에 화면에서 게시한 문서는 보존하므로, 편집 이력이 있는 장은 새 원문을 검토해 편집기에서 새 버전으로 게시하세요. 추가된 장은 자동으로 표시됩니다. 변경된 앱은 `docker compose up -d --build --wait`로 다시 빌드해 실행합니다.

고객 문의를 접수하면 주문 상태를 조회하고 적용할 상담 문서와 고객 답변 초안을 제공합니다. 기존 Spring Boot 서버가 React 화면과 API를 함께 제공합니다.

[프로젝트 한눈에 보기](project-overview.html)는 브라우저에서 바로 열 수 있는 독립 HTML입니다. 7일과 14일 정책을 눌러 모의 사례 결과를 비교할 수 있습니다.

## 실행

### Docker에서 Kubernetes로 실행

Windows x64에서 Docker Desktop을 Linux 컨테이너 모드로 시작하고 PowerShell 7과 `kubectl`이 설치된 상태에서 프로젝트 루트에서 실행합니다.

```powershell
pwsh -File .\k8s\local.ps1 up
```

[Kubernetes 상담 데스크](http://127.0.0.1:18080)를 엽니다. 처음에는 GitHub에서 k3d v5.9.0을 받아 SHA-256을 확인하고 Docker 안에 단일 노드 클러스터 `commerce-desk`를 만듭니다. 처음 빌드할 때는 인터넷 연결이 필요합니다. 코드 변경 후 같은 명령을 실행하면 새 이미지를 클러스터로 가져와 배포합니다. 기존 kubectl 기본 컨텍스트는 변경하지 않습니다.

```powershell
pwsh -File .\k8s\local.ps1 status
kubectl --kubeconfig .k3d/config.yaml -n desk logs deployment/backend --tail=50
pwsh -File .\k8s\local.ps1 stop
pwsh -File .\k8s\local.ps1 start
```

중지 후에는 `start`로 기존 배포를 시작하고 코드 변경 시에는 `up`으로 다시 빌드합니다. 주문과 정책은 클러스터 내부의 별도 PVC에 보관됩니다. Compose 데이터와 공유하지 않으며 클러스터 삭제 시 사라집니다. `.k3d/`에는 클러스터 관리용 인증 정보가 있어 Git에서 제외합니다.

웹 화면과 Kubernetes API는 각각 로컬 포트 18080과 16443을 사용합니다. Spring Boot와 PostgreSQL은 ClusterIP로 연결하고 앱 Pod의 외부 통신은 같은 네임스페이스와 클러스터 DNS로 제한합니다. 기본 배포는 키워드 검색과 예시 문의를 사용합니다. Ollama가 필요한 경우 아래 Compose AI 프로필을 사용하세요.

### Docker Compose

Docker Desktop을 실행한 다음 프로젝트 루트에서 실행합니다.

```powershell
docker compose up -d --build --wait
```

[상담 데스크](http://127.0.0.1:8080)를 열면 Nginx가 React 화면을 제공하고, 같은 주소의 `/api/` 요청을 내부 네트워크의 Spring Boot로 전달합니다. Compose가 PostgreSQL도 시작합니다. 8080 포트를 사용 중이라면 실행 전에 `$env:DESK_PORT = '8081'`을 설정할 수 있습니다.

PostgreSQL은 외부에 포트를 공개하지 않습니다. 주문 데이터는 `orders` 볼륨에, 게시된 정책은 `policies` 볼륨에 보관합니다. 처음 실행할 때 Spring Boot가 Flyway 마이그레이션으로 테이블과 모의 주문을 생성합니다. [Spring Boot의 Flyway 초기화](https://docs.spring.io/spring-boot/how-to/data-initialization.html#howto.data-initialization.migration-tool.flyway)

종료할 때는 `docker compose down`을 실행합니다. 기본 구성에서는 키워드 검색과 정책 안내 문안을 사용합니다.

#### Docker에서 로컬 AI 사용

준비된 Ollama 모델 저장소 경로와 모델 이름을 지정합니다. 예를 들어 Windows 기본 저장소에 모델이 이미 있는 경우 다음과 같이 실행합니다.

```powershell
$env:OLLAMA_MODELS_DIR = Join-Path $env:USERPROFILE '.ollama/models'
$env:DESK_AI_MODEL = 'qwen3.5:27b'
docker compose --profile ai up -d --build --wait
```

Ollama는 모델 저장소를 읽기 전용으로 연결하고 Spring Boot와 네트워크를 공유합니다. 추론 API는 공유 네트워크의 루프백에만 열리며, 백엔드와 Ollama는 인터넷 경로가 없는 Compose 내부 네트워크에서 실행됩니다. 모델은 사전에 준비해야 합니다. 이 프로필을 종료할 때는 `docker compose --profile ai down`을 실행합니다. [Docker Compose 내부 네트워크](https://docs.docker.com/reference/compose-file/networks/#internal)

### 로컬 개발

Java 25와 Node.js가 필요합니다. 로컬 개발에서는 `backend/data/`에 저장되는 H2 데이터베이스를 사용합니다. 프로젝트 루트에서 시작하세요.

- `frontend/`에는 React 소스와 npm 설정이 있습니다. 빌드 결과는 `frontend/dist/`에 생성됩니다.
- `backend/`에는 Spring Boot 소스와 Gradle 설정이 있습니다. Spring Boot는 프런트엔드 빌드 결과를 정적 리소스로 포함합니다.

```powershell
npm --prefix frontend ci
npm --prefix frontend run build
Set-Location backend
.\gradlew.bat bootRun
```

브라우저에서 [상담 데스크](http://localhost:8080)를 열고 결제 취소, 반품, 환불 조회 예시 중 하나를 선택하세요. 답변 초안은 화면에서 수정하고 복사할 수 있으며, `정책 확인`을 누르면 적용한 정책과 버전을 볼 수 있습니다. 프로그램 조작 가이드는 주문 선택부터 처리 이력 확인까지 안내합니다.

## 로컬 개발에서 사내 AI 켜기

고객 문의 화면에서 주문을 선택하고 **AI 고객 문의 만들기**를 누르면 주문 상태에 맞는 가상 고객 메시지가 입력됩니다. 다시 눌러 새 문장을 만들거나 직접 수정한 뒤 **문의 접수 및 분석**으로 접수하세요. 생성만으로는 문의나 주문 상태가 변경되지 않습니다.

`POST /api/inquiries/generate`에 `orderId`를 전달하면 기존 로컬 Ollama 모델이 메시지를 작성합니다. 모델에는 주문 상태와 가상 문의 소재만 전달하며 고객 이름·주문번호는 전달하지 않습니다. 모델이 꺼져 있거나 응답이 유효하지 않으면 **기본 예시 · AI 미사용**으로 표시합니다. 실제 AI 생성을 사용하려면 아래 설정 또는 Docker의 `ai` 프로필이 필요합니다.

권장 모델은 `qwen3.5:27b`입니다. 장비에서 27B 모델을 구동하기 어려우면 `qwen3.5:9b`로 사용할 수 있습니다. 모델은 상담 데이터 투입 전에 승인된 환경에서 준비하세요. [Ollama Qwen3.5 모델](https://ollama.com/library/qwen3.5)

실행 중인 Ollama 데스크톱 앱이나 서비스를 종료하고, `backend/`에서 이 스크립트로 서버를 시작합니다. Ollama 로그에서 `Ollama cloud disabled: true`를 확인할 수 있습니다. [Ollama 로컬 설정](https://docs.ollama.com/faq#how-do-i-disable-ollamas-cloud-features)

```powershell
.\start-local-model.ps1
```

다른 터미널에서 `backend/`로 이동한 뒤 준비한 모델을 선택해 Spring Boot를 시작합니다.

```powershell
$env:DESK_AI_MODEL = 'qwen3.5:27b'
.\gradlew.bat bootRun
```

모델이 문의 의도를 분류하면 서버가 주문 상태를 바탕으로 정책서를 선택합니다. 모델은 게시된 정책과 조작 가이드를 참고해 상담원용 대응 방안과 고객용 답변 초안을 작성합니다. `추천 근거 정책 확인`을 누르면 사용한 정책서와 버전을 볼 수 있습니다. 모델 호출을 사용할 수 없으면 키워드 검색과 기본 답변 문안으로 처리됩니다.

Spring Boot는 `127.0.0.1`의 Ollama에만 상담 정보를 전달합니다. 다른 로컬 포트는 `DESK_AI_URL`로 지정할 수 있습니다. 브라우저에서 불러오는 스크립트와 API 요청도 상담 데스크와 같은 출처로 제한합니다. 실제 사내 배포 시 Spring Boot와 Ollama를 같은 사내 호스트에서 실행하고, 해당 호스트의 인터넷 아웃바운드는 방화벽으로 차단하세요. 여러 상담원에게 제공할 때는 사내 인증을 적용한 게이트웨이를 통해 접근을 제공하세요.

외부의 모의 상담 채널은 `POST /api/inquiries`로 문의를 넣을 수 있습니다. 서버가 자동으로 분석하면 상담 데스크의 접수 목록에서 확인할 수 있습니다.

```powershell
$inquiry = @{ orderId = 'ORD-1025'; text = '받은 물건을 돌려보내고 싶어요.' } | ConvertTo-Json
Invoke-RestMethod http://localhost:8080/api/inquiries -Method Post -ContentType 'application/json; charset=utf-8' -Body $inquiry
```

## 정책 변경과 모의 처리

- **정책 문서 관리 → 정책서 열기**에서 목차로 장을 고르거나 이전·다음 장으로 이동합니다. 각 장의 **게시 버전**을 선택하면 해당 버전의 본문과 기한을 읽을 수 있습니다. 상담 화면의 **정책 확인**은 추천 근거로 사용한 버전부터 엽니다.
- **근거·가이드**에서 한 문의에 관련된 정책을 최대 3개까지 확인합니다. 문서별로 최대 두 개의 발췌 또는 기한을 표시합니다. 예를 들어 배송 완료 주문에 “하자가 있는데 교환이나 환불이 가능한가요?”를 입력하면 하자·교환·환급 근거를 함께 확인할 수 있습니다. 각 버튼에서 분석 당시 버전과 조작 방법을 확인하고 원문을 열 수 있습니다. 추천 문서가 개정되면 초안을 다시 검토합니다.
- 본문에서 빈 줄은 문단을 나눕니다. 줄 앞에 `##`를 쓰면 읽기 화면에서 소제목으로 표시됩니다.
- 정책 문서 관리에서 본문을 수정하고 게시하면 다음 문의 분석부터 새 버전을 참조합니다. 기존 문의는 목록에서 다시 열면 최신 정책으로 분석합니다. 게시 버전은 기본적으로 `backend/data/policies.json`에 저장됩니다.
- 결제 취소 및 반품 접수는 상담원 확인을 거칩니다. 서버가 주문 상태와 정책 버전을 다시 검증하며, 같은 조치를 반복 요청해도 이력을 중복 등록하지 않습니다.
- 변심 반품은 정책의 별도 기한 필드로 판단합니다. 한국 날짜 기준으로 배송 완료일을 0일로 계산하며, 기한 마지막 날을 포함합니다. 상품 하자와 오배송은 별도 정책 확인이 필요합니다.
- 변심 반품의 고객 안내 문구는 서버 판단으로 생성합니다. 접수가 가능한 사례에서 로컬 AI가 구체적인 대응 방안을 제안할 수 있습니다.
- 접수된 상담 목록은 현재 세션 메모리에 보관합니다. 고객 발송은 초안 복사로 시연하고, 결제 취소와 반품 접수는 모의 데이터를 변경합니다.

## 주문 데이터와 API

| 테이블 | 저장 내용 |
| --- | --- |
| `customers`, `products` | 고객과 상품 카탈로그 |
| `orders`, `order_items` | 주문 상태·버전과 주문 당시 상품명·단가·수량 |
| `payments` | 주문별 모의 전액 결제, 결제 금액·상태·취소 시각 |
| `return_requests`, `order_events` | 반품 접수와 적용 정책 버전, 주문 처리 이력 |

- `GET /api/products`에서 상품 목록을, `GET /api/orders`에서 주문 목록을 조회합니다.
- `GET /api/orders/{id}`에서 주문 상품, 결제 상태, 반품 접수 정보를 조회합니다.
- `POST /api/orders/{id}/cancel`은 주문, 결제 상태, 처리 이력을 한 트랜잭션에서 변경합니다. 같은 주문을 재요청해도 이력이 중복 저장되지 않습니다.
- `POST /api/orders/{id}/return`은 반품 접수를 저장합니다. 접수 시점에는 결제 상태가 유지됩니다.

## 제출 데모

1. **반품 · 10일** 예시를 선택해 현재 정책에서 기간 초과로 표시되는지 확인합니다. 고객 답변 초안에 문장을 추가합니다.
2. **정책 문서 관리**에서 반품 정책을 선택하고 기한을 14일로 입력합니다. **변경 영향 미리보기**를 눌러 모의 사례와 현재 세션에서 접수한 반품 문의를 비교합니다. 행을 열면 서버가 생성한 기존·예정 정책 답변을 나란히 확인할 수 있습니다.
3. 새 정책을 게시합니다. 상담 화면에 정책 변경 알림이 표시되면 새 초안을 요청합니다. 직접 수정한 문안은 새 초안을 적용할 때까지 보존됩니다.
4. 새 초안을 적용하고 반품을 승인합니다. **반품 · 완료일 누락** 예시에서는 추가 확인 안내가 표시됩니다.

아래는 초기 7일 정책을 14일로 변경하는 모의 사례입니다. 미리보기는 각 문의의 접수 당시 주문 상태와 판단 기준일을 고정해 두 규칙을 비교합니다.

| 검증 사례 | v1 · 7일 | v2 · 14일 |
| --- | --- | --- |
| 배송 완료 후 7일 | 접수 가능 | 접수 가능 |
| 배송 완료 후 8일 | 기간 초과 | 접수 가능 |
| 배송 완료 후 10일 | 기간 초과 | 접수 가능 |
| 배송 완료일 누락 | 확인 필요 | 확인 필요 |

## 확인

```powershell
npm --prefix frontend run build
Set-Location backend
.\gradlew.bat test
```

테스트는 모의 Ollama 응답을 사용한 분류 및 답변 생성 흐름, 새 정책 버전의 적용과 재시작 후 복원, 이전 정책 및 출고 전 상태를 기준으로 한 취소 차단, 중복 반품 처리 방지를 확인합니다.
#   a i - p r o j e c t  
 
