# API Policy

> Purpose: Canonical policy for Moyeo API success responses, error responses,
> and Swagger/OpenAPI documentation.

## Successful API Responses

API-001: Successful APIs return response DTOs directly without a common success
wrapper.

- Keep `/health`, Actuator, and Swagger/OpenAPI responses in their native
  formats.

## Request Trace ID

API-002: The server generates a new trace ID for every HTTP request and returns
it in the `X-Trace-Id` response header.

- The same value is written to application and exception logs for that request.
- Clients may provide the header when reporting an issue, but the server does
  not trust or reuse a client-supplied trace ID.
- The error response body remains unchanged; use the response header to
  correlate it with logs.

## API Errors

ERR-001: API errors follow RFC 9457 Problem Details and expose a stable `code`
without leaking internal exception information.

- Express API errors with the `application/problem+json` media type.
- Add a stable `code` property for client-side branching.
- Add an `errors` property only for validation details.
- Do not expose rejected values, exception types, stack traces, or internal
  exception messages.
- Define domain error codes only after the related domain policy is documented.
- Current common error handling is temporary until domain-specific errors are
  defined.
- Malformed multipart bodies return `400 COMMON_MALFORMED_REQUEST`. Upload
  size limit violations return `413 COMMON_PAYLOAD_TOO_LARGE`. Unexpected
  server-side multipart I/O failures return `500 COMMON_INTERNAL_SERVER_ERROR`.

## Swagger/OpenAPI Documentation

- Swagger/OpenAPI의 operation summary, description, DTO 필드 설명, 응답 설명,
  예시 객체 이름과 설명은 사용자가 명시적으로 다른 언어를 요청하지 않는 한
  한글로 작성한다.
- Use Swagger/OpenAPI as the primary API contract reference.
- 새로 추가하거나 변경한 API에는 프론트엔드 연동에 필요한 인증, 입력 필드와
  제한, 요청·응답 미디어 타입, 성공·실패 상태 코드와 주요 응답 헤더를 명시한다.
- 본문을 주고받는 JSON 계약에는 복사해 쓸 수 있는 대표 예시를 제공한다.
  오류에는 실제 `application/problem+json` 구조와 오류 코드를 보여주고, 같은
  HTTP 상태에서 프론트가 구분해야 하는 오류는 이름이 붙은 예시로 각각 제공한다.
  바이너리와 본문 없는 응답은 해당 형식을 명시한다.
- 구현 후 생성된 `/v3/api-docs`에서 변경된 요청·응답과 예시가 실제 계약과
  일치하는지 확인한다.
- When adding or changing APIs, keep Swagger easy to read for frontend
  collaboration.
- Swagger/OpenAPI의 summary, description, DTO 필드 설명, 응답 설명, 예시는 사용자가
  별도로 요청하지 않는 한 한글로 작성한다.
- Add operation summaries, descriptions, DTO field descriptions, and example
  values when they help API consumers.
- For enum or code-like fields, document the allowed values and their meanings.
- For mode-dependent fields, document when each field is required, nullable,
  ignored, or returned as an empty list.
- For complex request flows, provide Swagger examples that frontend developers
  can copy and adjust.

### Enum and mode-dependent request examples

When a request has multiple valid enum-driven flows, provide one named Swagger
example for each supported flow. Keep the JSON itself executable: do not insert
`//` or block comments into the example body.

Describe only the information a client needs to send a valid request. Use
Markdown headings and bullets when the explanation is long enough to benefit
from them:

- All allowed values of the flow-selecting enum, and which value the example
  represents.
- Fields required by that flow.
- Fields that must be omitted or are not used by that flow.
- Allowed values and conditional requirements of related enums.
- Avoid server-internal derivation details unless they directly change what the
  client sends or receives.

Example names should use the actual enum value, such as `SCHEDULE_ONLY`, or an
unambiguous combination such as `SCHEDULE_AND_PLACE_DATE_ONLY`, so a consumer
can select a valid flow without translating a display label.
- Until authentication/authorization is hardened or replaced by a different
  framework-level approach, controller parameters that inject the current user
  through `@CurrentMember AuthenticatedMember` must be hidden from Swagger with
  `@Parameter(hidden = true)`.
- For APIs that require the current user, show the Bearer token requirement in
  Swagger instead of exposing the internal current-user parameter.
- For member APIs that require completed nickname onboarding, add the shared
  `403 ONBOARDING_REQUIRED` response and example to Swagger/OpenAPI. APIs that
  intentionally allow pending users, such as current-user lookup and nickname
  onboarding, do not expose that response.
- If the current-user injection structure changes later and Swagger no longer
  exposes these internal parameters, this temporary documentation rule and
  related annotations may be removed.
- Keep Notion focused on product flow, policies, decisions, and links to Swagger
  rather than duplicating every request/response shape.
