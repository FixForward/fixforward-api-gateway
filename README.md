# -fixforward-api-gateway
Central API Gateway for routing, authentication, authorization and request filtering across FixForward microservices.

## Lifecycle Service route

The gateway forwards `/api/v1/lifecycle-assessments` and its subpaths to Lifecycle Service. The customer `Authorization` header is passed through so Lifecycle Service can validate the signed customer token and enforce ownership.

Configure `LIFECYCLE_SERVICE_URI` for the deployment network (for example, `http://localhost:8087` for local development or the Lifecycle Service's internal DNS name in a container or cluster). The route does not replace Lifecycle Service authentication.

## Notification Service route

The gateway forwards `/api/v1/notifications` and its subpaths to Notification Service. Set `NOTIFICATION_SERVICE_URI` to the Notification Service URL visible from the gateway's deployment network. The customer `Authorization` header is passed through; Notification Service validates the token and enforces recipient ownership.
