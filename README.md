# AWS Cloud Document Platform

A Java backend project designed to explore AWS services through the development of a cloud-native document management platform. The project evolves incrementally from object storage to metadata persistence, event-driven processing and deployment on AWS.

The focus is on AWS integration from a backend developer's perspective, with hexagonal architecture, resource-safe streaming, explicit error handling and automated testing.

## 🎯 Project Goal

Develop practical AWS integration skills through a Java backend platform with explicit application contracts, reproducible infrastructure and automated testing. The focus is backend development rather than infrastructure administration.

## 📌 Project Status

**Current milestone:** S3 document management and centralized exception handling implemented and tested locally. Document validation is the next development milestone. The exception-handling commit has not yet been confirmed.

See [ROADMAP.md](docs/ROADMAP.md) for planned capabilities and technical debt.

## ✅ Implemented Features

- Upload documents to S3 using `PutObject`.
- Download documents using `GetObject` and HTTP streaming, without buffering the entire document in application memory.
- Retrieve object metadata using `HeadObject`, without transferring the object body.
- Delete documents using `DeleteObject`, with idempotent semantics for the current unversioned bucket.
- Generate unique object keys using `documents/{UUID}/{filename}`.
- Return download headers including `Content-Type`, `Content-Length` and `Content-Disposition`.
- Manage stream ownership and cleanup with `AutoCloseable`, try-with-resources, an atomic close guard and a request-scoped asynchronous processing interceptor.
- Translate SDK exceptions into application-level exceptions using a centralized translator and a generic execution helper.
- Map application exceptions to HTTP errors using `@RestControllerAdvice` and `ProblemDetail` (RFC 9457).
- Provision a local S3 bucket automatically using an idempotent LocalStack initialization script.
- Test application logic, HTTP endpoints, exception translation and storage integration using JUnit, Mockito, MockMvc and Testcontainers.

## 🚀 Tech Stack

| Technology | Purpose |
| --- | --- |
| Java 21 | Backend implementation |
| Spring Boot 4.2.0 | Application framework |
| Spring MVC | REST endpoints and asynchronous HTTP streaming |
| Spring Boot Actuator | Health endpoints |
| AWS SDK for Java v2 | AWS service integration |
| Amazon S3 | Object storage |
| LocalStack | Local AWS service emulation |
| Docker Compose | Local infrastructure |
| Maven | Build and dependency management |
| JUnit 5 / Mockito | Unit testing |
| MockMvc | HTTP contract testing |
| Testcontainers | Isolated integration tests with LocalStack |

## 🏗️ Architecture Overview

The document service follows hexagonal architecture (ports and adapters). Application use cases depend on storage abstractions rather than AWS-specific implementations. Spring configuration connects the application layer to infrastructure.

```mermaid
flowchart TD
    Client[HTTP client] --> Controller[DocumentController]
    Controller --> Upload[UploadDocumentUseCase]
    Controller --> Download[DownloadDocumentUseCase]
    Controller --> Metadata[GetDocumentMetadataUseCase]
    Controller --> Delete[DeleteDocumentUseCase]
    Upload --> Service[DocumentService]
    Download --> Service
    Metadata --> Service
    Delete --> Service
    Service --> Port[DocumentStoragePort]
    Adapter[S3StorageAdapter] -. implements .-> Port
    Port --> Adapter
    Adapter --> SDK[AWS SDK v2 - S3Client]
    SDK --> S3[(S3 / LocalStack)]
    Adapter --> Translator[S3ExceptionTranslator]
    Translator --> Exceptions[Application exceptions]
    Exceptions --> Handler[GlobalExceptionHandler]
    Handler --> Problem[HTTP ProblemDetail]
```

### Application structure

```text
aws-cloud-document-platform/
├── document-service/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/rubenmarin/documentservice/
│       │   │   ├── application/
│       │   │   │   ├── exception/
│       │   │   │   ├── model/
│       │   │   │   ├── port/in/
│       │   │   │   ├── port/out/
│       │   │   │   └── service/
│       │   │   └── infrastructure/
│       │   │       ├── adapter/in/
│       │   │       │   ├── exception/
│       │   │       │   └── interceptor/
│       │   │       ├── adapter/out/
│       │   │       │   └── exception/
│       │   │       └── config/
│       │   └── resources/
│       └── test/
├── infrastructure/localstack/init/init-s3.sh
├── docker-compose.yml
├── .env.example
├── docs/
│   └── ROADMAP.md
└── README.md
```

### Streaming downloads

```mermaid
sequenceDiagram
    participant C as HTTP client
    participant MVC as Spring MVC
    participant S as DocumentService
    participant A as S3StorageAdapter
    participant B as S3
    C->>MVC: GET /api/v1/documents?key=...
    MVC->>S: download(key)
    S->>A: download(key)
    A->>B: GetObject
    B-->>A: ResponseInputStream + metadata
    A-->>MVC: DocumentContent via application port
    MVC-->>C: HTTP headers
    loop StreamingResponseBody
        B-->>MVC: Streamed bytes via SDK
        MVC-->>C: Streamed bytes
    end
    MVC->>MVC: Close DocumentContent
    Note over MVC: Async completion interceptor provides additional cleanup
```

`DocumentContent` owns the input stream. Its atomic close guard ensures only one close attempt even when multiple cleanup paths execute. The HTTP output stream remains under Spring's control. Errors after the response has been committed cannot reliably be converted into a new JSON error response.

## 🛠️ Getting Started

### Prerequisites

- Java 21
- Maven
- Docker with Docker Compose
- LocalStack authentication token, as required by the configured LocalStack distribution

### 1. Clone the repository

```bash
git clone https://github.com/rmarintech/aws-cloud-document-platform.git
cd aws-cloud-document-platform
```

### 2. Configure LocalStack

Copy `.env.example` to `.env` and set `LOCALSTACK_AUTH_TOKEN` to your own token. Never commit the `.env` file or real AWS credentials.

The local configuration uses the following values:

| Setting | Local value |
| --- | --- |
| Endpoint | `http://localhost:4566` |
| Region | `us-east-1` |
| Bucket | `document-platform` |
| Access key / secret key | `test` / `test` (local placeholders only) |
| Path-style access | Enabled |
| Spring profile | `local` |

### 3. Start local infrastructure

```bash
docker compose up -d
docker compose ps
docker compose exec localstack awslocal s3 ls
```

The initialization script creates `document-platform` automatically if it does not exist. The current local setup is intended for development; do not rely on it for durable storage after container recreation.

### 4. Start the application

```bash
mvn -f document-service/pom.xml spring-boot:run
```

Default API address: `http://localhost:8080`.

```bash
curl http://localhost:8080/actuator/health
```

## 🔌 REST API

| Method | Endpoint | Success response |
| --- | --- | --- |
| POST | `/api/v1/documents` | `201 Created` with object key |
| GET | `/api/v1/documents?key=...` | `200 OK` with streamed document |
| GET | `/api/v1/documents/metadata?key=...` | `200 OK` with JSON metadata |
| DELETE | `/api/v1/documents?key=...` | `204 No Content` |

The examples below use `curl` syntax (on Windows PowerShell, use `curl.exe`). Replace the example key with the key returned by the upload endpoint. Do not append a trailing slash to the base endpoint.

### Upload

```bash
curl -X POST http://localhost:8080/api/v1/documents -F "file=@Invoice.pdf"
```

Example response:

```text
documents/4392e30a-c42d-45bd-b0af-692a753a11cc/Invoice.pdf
```

### Download

```bash
curl --get http://localhost:8080/api/v1/documents --data-urlencode "key=documents/4392e30a-c42d-45bd-b0af-692a753a11cc/Invoice.pdf" --output Invoice-downloaded.pdf
```

### Retrieve metadata

```bash
curl --get http://localhost:8080/api/v1/documents/metadata --data-urlencode "key=documents/4392e30a-c42d-45bd-b0af-692a753a11cc/Invoice.pdf"
```

Example response:

```json
{
  "key": "documents/4392e30a-c42d-45bd-b0af-692a753a11cc/Invoice.pdf",
  "contentType": "application/pdf",
  "contentLength": 15354,
  "lastModified": "2026-11-30T19:21:24Z",
  "eTag": "\"0512ce48b61af77058ac849c75808c7b\""
}
```

An ETag is an entity tag, not a guaranteed MD5 checksum or version identifier. S3 may return it with surrounding quotation marks.

### Delete

```bash
curl -X DELETE "http://localhost:8080/api/v1/documents?key=documents/4392e30a-c42d-45bd-b0af-692a753a11cc/Invoice.pdf" -i
```

Repeated deletion of the same key succeeds in the current unversioned bucket. Versioned buckets require different deletion semantics.

## ⚠️ Exception Handling

| Application exception | HTTP status |
| --- | --- |
| `InvalidDocumentException` | 400 Bad Request |
| `DocumentNotFoundException` | 404 Not Found |
| `DocumentStorageException` | 500 Internal Server Error |
| `DocumentStorageUnavailableException` | 503 Service Unavailable |

Example error response (`application/problem+json`):

```json
{
  "type": "about:blank",
  "title": "Document not found",
  "status": 404,
  "detail": "Document not found: documents/123/invoice.pdf"
}
```

The translator preserves the original exception as its cause. Internal storage errors expose generic descriptions to API consumers rather than AWS credentials, connection details or stack traces. The 400 mapping is implemented, but document and key validation rules are still planned.

Generic S3 read-operation 404 errors are interpreted as missing documents under the assumption that the bucket exists. An explicit `NoSuchBucketException` is classified as a storage error. This assumption must be reinforced by infrastructure readiness checks. A 403 must not automatically be interpreted as a missing object.

## 🧪 Testing

Run the complete Maven build with Docker available and the local authentication token configured:

```bash
mvn -f document-service/pom.xml clean verify
```

Run selected tests:

```bash
mvn -f document-service/pom.xml -Dtest=S3ExceptionTranslatorTest test
mvn -f document-service/pom.xml -Dtest=DocumentControllerTest test
mvn -f document-service/pom.xml -Dtest=S3StorageAdapterIntegrationTest test
```

| Test suite | Scope |
| --- | --- |
| `DocumentServiceTest` | Application use cases and storage delegation |
| `DocumentContentTest` | Stream closure, idempotency and concurrent cleanup |
| `DocumentStreamingInterceptorTest` | Async completion cleanup |
| `DocumentControllerTest` | REST contracts, headers, streaming and metadata |
| `GlobalExceptionHandlerTest` | HTTP error mappings and ProblemDetail |
| `S3ExceptionTranslatorTest` | AWS error classification and cause preservation |
| `S3StorageAdapterTest` | SDK requests, responses and exception translation |
| `S3StorageAdapterIntegrationTest` | Real SDK operations against isolated LocalStack |
| `TestEnvironmentTest` | Test environment configuration resolution |

The S3 CRUD flows were also manually exercised through Postman. The latest exception-handling tests have been reported passing; manual verification of the new error responses remains outstanding.

## 📚 Documentation and Limitations

This is a learning and portfolio project, not a production-ready document platform. Authentication, per-document authorization, strict input validation, upload limits, production AWS credentials, full async failure coverage and actual AWS deployment are not yet implemented. Do not expose the current API publicly or use it for sensitive documents.

Future milestones include presigned URLs, DynamoDB, SQS, SNS, Lambda, IAM, observability and cloud deployment. See the [roadmap](docs/ROADMAP.md).
