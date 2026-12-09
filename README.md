# -fixforward-api-gateway
Central API Gateway for routing, authentication, authorization and request filtering across FixForward microservices.

## Lifecycle Service route

The gateway forwards `/api/v1/lifecycle-assessments` and its subpaths to Lifecycle Service. The customer `Authorization` header is passed through so Lifecycle Service can validate the signed customer token and enforce ownership.

Configure `LIFECYCLE_SERVICE_URI` for the deployment network (for example, `http://localhost:8087` for local development or the Lifecycle Service's internal DNS name in a container or cluster). The route does not replace Lifecycle Service authentication.
