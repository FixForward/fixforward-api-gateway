# FixForward API Gateway

Customer-facing HTTP entry point for FixForward. The Gateway routes customer requests to the owning microservices and preserves the original request path, query string, body and Bearer token.

## Customer API routes

| Public path | Downstream service |
|---|---|
| /api/v1/identity/** | Identity Service |
| /oauth2/** | Identity Service JWKS/OAuth2 endpoints |
| /api/products/** | Product Service |
| /api/v1/documents/** | Document Service |
| /api/v1/repair-requests/** | Repair Request Service |
| /api/v1/quotations/** | Quotation Service |
| /api/v1/lifecycle-assessments/** | Lifecycle Service |

AI Service internal endpoints are deliberately not exposed as public Gateway routes. Quotation Service and Lifecycle Service remain responsible for authorizing customer access before calling internal AI endpoints.

## Authentication and ownership

The Gateway forwards the caller's Authorization: Bearer header unchanged. It does not mint, rewrite or trust customer identity claims. Each downstream service must independently validate the Identity-issued JWT signature, issuer, audience and expiry, derive the owner from the signed userId claim, and enforce its own resource ownership.

The Gateway is a routing boundary, not a replacement for service-level authorization.

## CORS

Browser CORS is restricted to FRONTEND_ALLOWED_ORIGINS, defaulting to http://localhost:5173. Allowed methods are GET, POST, PUT, PATCH, DELETE and OPTIONS. Allowed request headers include Authorization and Content-Type. Credentials/cookies are not enabled.

## Local configuration

The Gateway listens on port 8086 by default. Downstream destinations are configurable:

| Environment variable | Default |
|---|---|
| GATEWAY_PORT | 8086 |
| IDENTITY_SERVICE_URL | http://localhost:8080 |
| PRODUCT_SERVICE_URL | http://localhost:8082 |
| DOCUMENT_SERVICE_URL | http://localhost:8089 |
| REPAIR_REQUEST_SERVICE_URL | http://localhost:8081 |
| QUOTATION_SERVICE_URL | http://localhost:8085 |
| LIFECYCLE_SERVICE_URL | http://localhost:8087 |
| FRONTEND_ALLOWED_ORIGINS | http://localhost:5173 |

Set these URLs to the actual reachable service addresses for your local or shared test environment. In Docker, use service DNS names and container ports rather than host-loopback addresses.

## Run and verify

    mvn --batch-mode --no-transfer-progress verify

Build the local image:

    docker build -t fixforward-api-gateway:local .

The integration tests start a local stub downstream server and verify that Gateway routing preserves the original path, query string, request body and customer Bearer token. They also verify that internal AI paths are not publicly routed.

This repository contains application routing and CI only. It does not publish images or perform deployment/hosting.
