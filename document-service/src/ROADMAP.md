# AWS Cloud Document Platform — Project Roadmap

This roadmap tracks implementation milestones, verified tests and planned AWS learning topics. It is the central progress checklist for the project. Keep technical explanations and examples in separate topic documents as the platform grows.

**Status:** `[x]` implemented or verified within the indicated scope; `[ ]` pending. See the [README](../README.md) for setup, API usage and current architecture.

**Current milestone:** S3 presigned URLs (next). Document and key validation is implemented and its unit tests passed. Full build, manual HTTP verification and publication of the validation commit remain to be confirmed.

---

## 1. Project Foundation

- [x] Java 21
- [x] Spring Boot 4.2.0
- [x] Maven
- [x] Git repository
- [x] Document Service
- [x] Spring MVC REST API
- [x] Actuator health endpoints
- [x] Initial green test baseline
- [x] Root README and roadmap drafts

---

## 2. Hexagonal Architecture

- [x] Application layer independent of AWS and Spring
- [x] Inbound use case ports
- [x] Outbound `DocumentStoragePort`
- [x] `DocumentService`
- [x] REST inbound adapter
- [x] S3 outbound adapter
- [x] Explicit Spring bean wiring
- [x] Framework-independent document models
- [ ] Dedicated architecture tests

---

## 3. Local AWS Infrastructure

- [x] LocalStack
- [x] Docker Compose
- [x] Local Spring profile
- [x] AWS SDK for Java v2
- [x] AWS configuration properties
- [x] S3 client configuration and endpoint override
- [x] Environment secret protection and `.env.example`
- [x] S3 bucket creation and CLI exercises
- [x] Idempotent bucket provisioning script
- [x] Pinned LocalStack image
- [x] Testcontainers and reusable LocalStack test support

---

## 4. Amazon S3 — Document Operations

### Upload — PutObject

- [x] Multipart HTTP upload
- [x] UUID-based object keys
- [x] Content type and content length
- [x] InputStream-based upload
- [x] Unit and integration tests
- [x] Manual Postman verification

### Download — GetObject

- [x] ResponseInputStream and metadata mapping
- [x] HTTP streaming with StreamingResponseBody
- [x] Content-Type, Content-Length and Content-Disposition
- [x] AutoCloseable resource ownership
- [x] AtomicBoolean and idempotent close
- [x] Concurrent close tests
- [x] CallableProcessingInterceptor and request-scoped registration
- [x] MockMvc asynchronous request tests
- [x] LocalStack integration tests
- [x] Manual Postman verification
- [ ] Real servlet timeout, executor rejection and disconnect tests
- [ ] Interrupted transfer cleanup and abort semantics

### Metadata — HeadObject

- [x] DocumentMetadata record
- [x] Metadata retrieval without downloading content
- [x] REST JSON endpoint
- [x] Unit, HTTP and LocalStack integration tests
- [x] Manual Postman verification

### Deletion — DeleteObject

- [x] REST DELETE endpoint and HTTP 204
- [x] Idempotent deletion in an unversioned bucket
- [x] Unit, HTTP and LocalStack integration tests
- [x] Manual Postman verification

---

## 5. Exception Handling

- [x] DocumentNotFoundException
- [x] InvalidDocumentException
- [x] DocumentStorageException
- [x] DocumentStorageUnavailableException
- [x] S3ExceptionTranslator
- [x] Service error codes and connectivity classification
- [x] Parameterized translator tests
- [x] Generic executeS3Operation helper
- [x] Updated adapter unit and integration tests
- [x] GlobalExceptionHandler / RestControllerAdvice
- [x] ProblemDetail (RFC 9457)
- [x] MockMvc tests for HTTP 400, 404, 500 and 503
- [ ] Confirm full build and publish exception-handling commit
- [ ] Verify HTTP error responses manually
- [ ] Refine missing-bucket versus missing-object classification
- [ ] Handle failures after streaming response commitment

---

## 6. Document Validation

- [x] Implement DocumentValidator
- [x] Validate filename, including path separators and control characters
- [x] Validate non-null content stream and positive size
- [x] Validate object key structure and UUID
- [ ] Define content type normalization policy
- [ ] Configure upload size limits
- [x] Integrate validation before storage calls
- [x] Parameterized DocumentValidator unit tests (90 cases)
- [x] DocumentService unit tests (15 cases, including six validation scenarios)
- [ ] HTTP validation tests with real service validation
- [x] Confirm invalid requests never invoke storage
- [ ] Confirm full build, manual API verification and commit

---

## 7. Amazon S3 — Advanced Features (Next Milestone)

- [ ] Presigned upload and download URLs
- [ ] Expiration and authorization rules
- [ ] Multipart upload for large objects
- [ ] Abort and cleanup of incomplete multipart uploads
- [ ] Versioning and delete markers
- [ ] Server-side encryption
- [ ] Lifecycle policies
- [ ] Unit and integration tests for implemented capabilities

Advanced S3 topics are targeted learning exercises rather than prerequisites for DynamoDB.

---

## 8. DynamoDB and document metadata

**Status: planned.**

- [ ] Enable DynamoDB in local infrastructure and provision tables automatically.
- [ ] Configure the AWS SDK DynamoDB client; evaluate the Enhanced Client.
- [ ] Define access patterns before choosing partition keys, sort keys and indexes.
- [ ] Introduce a document metadata repository port and DynamoDB adapter.
- [ ] Implement PutItem, GetItem, UpdateItem and DeleteItem.
- [ ] Implement Query, pagination and relevant global secondary indexes; understand when Scan is appropriate.
- [ ] Model document processing states and conditional writes.
- [ ] Explore eventual versus strongly consistent reads and index limitations.
- [ ] Address partial failures between S3 and DynamoDB using explicit recovery and reconciliation rules.
- [ ] Add unit and LocalStack integration tests.

**Acceptance criteria:** documents can be queried by supported access patterns; metadata is stored independently of S3; concurrent state changes are safe; partial failures are visible and recoverable.

---

## 9. SQS and SNS: event-driven processing

**Status: planned.**

- [ ] Configure S3 Event Notifications to an SQS Standard queue.
- [ ] Provision queues and dead-letter queues with reproducible infrastructure.
- [ ] Implement a document event consumer using the AWS SDK or an appropriate Spring integration.
- [ ] Understand long polling, receipt handles, visibility timeout, deletion and redelivery.
- [ ] Handle duplicate and out-of-order events with idempotent processing and conditional state updates.
- [ ] Define retries, dead-letter queue redrive and operational recovery.
- [ ] Explore SNS fan-out when multiple consumers need the same event.
- [ ] Compare Standard and FIFO queues; use a compatible routing mechanism if FIFO is required (S3 notifications do not directly target FIFO queues).
- [ ] Test successful processing, duplicate delivery, retry and dead-letter scenarios.

**Acceptance criteria:** uploads trigger asynchronous processing without coupling the upload request to the processing duration; failures are recoverable; duplicate messages do not cause duplicate business effects.

---

## 10. AWS Lambda

**Status: planned.**

- [ ] Create a Java Lambda document processor with an explicit input/output contract.
- [ ] Connect SQS through an event source mapping.
- [ ] Read documents from S3 and persist processing results or states in DynamoDB.
- [ ] Implement partial batch failure handling and idempotency.
- [ ] Explore memory, execution timeout, cold starts and concurrency.
- [ ] Define a local testing strategy and verify supported emulation capabilities.
- [ ] Add integration and failure-path tests.

**Acceptance criteria:** queued documents are processed asynchronously, status changes are observable, and individual message failures can be retried without repeating successful work unnecessarily.

---

## 11. Security and AWS identity

**Status: planned; minimum security controls are required before any public deployment.**

- [ ] IAM roles, policies and least-privilege permissions for S3, DynamoDB, SQS and Lambda.
- [ ] Use the AWS SDK default credentials provider chain outside the local profile; avoid static production credentials.
- [ ] Explore STS temporary credentials and workload identities.
- [ ] Enforce private S3 access and suitable bucket policies.
- [ ] Add application authentication and per-document authorization; evaluate Cognito if needed.
- [ ] Scope presigned URLs to authorized operations and short lifetimes.
- [ ] Evaluate SSE-S3 and SSE-KMS, key policies and encryption requirements.
- [ ] Use Secrets Manager only for application secrets that actually require it.
- [ ] Review logs and error responses for sensitive data exposure.

**Acceptance criteria:** only authorized principals can access documents and AWS resources; secrets are not committed; permissions and encryption are documented and testable.

---

## 12. Observability and resilience

**Status: planned.**

- [ ] Structured logs, request correlation and trace identifiers.
- [ ] CloudWatch logs, metrics, alarms and dashboards.
- [ ] Spring Boot Actuator and meaningful dependency readiness checks.
- [ ] OpenTelemetry tracing across HTTP, storage and asynchronous processing.
- [ ] Configure SDK connection, API call and attempt timeouts.
- [ ] Review SDK retry behavior and avoid redundant retry layers.
- [ ] Configure a bounded Spring MVC async executor and suitable streaming timeouts.
- [ ] Test dependency outages, retries, timeouts, partial failures and recovery.
- [ ] Document operational troubleshooting and dead-letter queue recovery.

**Acceptance criteria:** operators can correlate failures across services, detect outages and diagnose processing bottlenecks; retries and resource limits are explicitly defined.

---

## 13. Real AWS deployment

**Status: planned; no real AWS deployment has been completed.**

- [ ] Establish a dedicated AWS learning environment and cost budget alerts before provisioning resources.
- [ ] Define infrastructure as code using Terraform or AWS CDK; choose one primary tool.
- [ ] Create production-style Spring configuration with AWS-managed credentials.
- [ ] Package the service into a container image and publish to Amazon ECR.
- [ ] Deploy the document service on ECS Fargate.
- [ ] Evaluate API Gateway and a suitable load-balancing/private integration configuration.
- [ ] Use presigned S3 URLs for large transfers where gateway limits make proxying unsuitable.
- [ ] Provision DynamoDB, queues, Lambda, IAM roles and observability resources.
- [ ] Implement GitHub Actions CI/CD with short-lived AWS credentials via OIDC.
- [ ] Run deployment smoke tests and document teardown procedures and costs.

**Acceptance criteria:** infrastructure is reproducible; deployment uses no long-lived AWS credentials in CI; endpoints and asynchronous processing work in a controlled AWS environment; resources can be removed safely to limit costs.

---

## 14. Proposed Target Architecture

```mermaid
flowchart TD
    Client[API consumers] --> Gateway[API Gateway / suitable ingress]
    Gateway --> Service[Document Service - ECS Fargate]
    Client -. Authorized presigned transfer .-> S3[(Amazon S3)]
    Service --> S3
    Service --> Dynamo[(Amazon DynamoDB)]
    S3 --> Queue[Amazon SQS Standard]
    Queue --> Lambda[AWS Lambda - Document Processor]
    Queue --> DLQ[Dead-letter queue]
    Lambda --> S3
    Lambda --> Dynamo
    Lambda -. Optional processing events .-> SNS[Amazon SNS]
    Service -. Telemetry .-> CW[CloudWatch / OpenTelemetry]
    Lambda -. Telemetry .-> CW
    Security[IAM / KMS / application authorization] -. Security controls .-> Service
    Security -. Security controls .-> Lambda
```

This is a design proposal. Network topology, gateway integration, event schemas, metadata access patterns and security policies will be specified as their milestones are implemented.

---

## 15. Technical Debt and Known Limitations

| Priority | Item | Follow-up |
| --- | --- | --- |
| High | No application authentication or per-document authorization | Required before exposing the API publicly |
| Medium | HTTP validation coverage and manual verification pending | Complete validation milestone checks |
| High | Streaming failure after HTTP response commitment | Define logging, cleanup and client-visible failure semantics; a new ProblemDetail response may be impossible |
| High | Async cleanup not fully exercised under timeout, executor rejection or client disconnect | Test with a real servlet environment and a bounded executor |
| High | Stream close may drain remaining bytes depending on SDK HTTP transport | Evaluate cancellation/abort semantics for interrupted downloads |
| Medium | Generic HeadObject 404 cannot distinguish missing bucket from missing object | Add readiness checks and explicitly document the bucket-existence assumption |
| Medium | SDK retry and timeout settings not yet hardened | Phase 6 |
| Medium | LocalStack emulation differs from real AWS | Verify critical behavior in a controlled AWS environment |
| Medium | Upload/download size limits and large file handling | Phase 1, presigned URLs and multipart upload |
| Medium | Existing error mapping uses heuristic connectivity classification | Refine using observed errors and tests |
| Medium | Missing manual validation of new HTTP ProblemDetail responses | Complete before closing exception-handling milestone |

---

## 16. Optional Extensions

These are not required to complete the core platform:

- Amazon EKS: Kubernetes-based deployment as an alternative to ECS.
- Amazon MSK: compare managed Kafka with SQS/SNS-based messaging.
- EventBridge: event routing and integration with additional consumers.
- Document extraction, indexing or OCR workflows.

---

## 17. Development Workflow

1. Define the learning objective and application contract.
2. Implement the smallest coherent change with clear port/adapter boundaries.
3. Add unit tests and integration tests where external behavior matters.
4. Verify the complete build and relevant manual API scenarios.
5. Review the staged diff, commit and push.
6. Update this roadmap after each milestone; update the [root README](../README.md) only when major capabilities or the technology stack change.

The priority after completing essential S3 validation is to progress toward DynamoDB, SQS and Lambda. Avoid spending excessive time on optional S3 refinements at the expense of learning how AWS services work together.
