# Render deployment configuration

## Required database setting

Set **MONGO_URI** in the Render web service's Environment settings to the connection URI for the managed MongoDB deployment. Include the intended database name in the URI, for example:

```text
mongodb+srv://<database-user>:<URL-encoded-password>@<cluster-host>/livestock?retryWrites=true&w=majority
```

Use the actual host and credentials from the MongoDB provider. Do not commit the URI, put it in a client-side setting, or paste it into issue comments or deployment logs.

The application intentionally has no container-local MongoDB fallback. If MONGO_URI is absent, Spring fails configuration rather than starting a web service that cannot persist data. A URI pointing to `localhost:27017` is not valid for the hosted Render service unless MongoDB is deliberately running in the same container (it is not part of this deployment).

After saving the variable, redeploy the Render service and set its **Health Check Path** to `/actuator/health` in Render. This endpoint includes the MongoDB health contributor, so Render can distinguish a reachable database from a process that merely opened an HTTP port. Confirm the logs no longer mention `localhost:27017`, that MongoDB index initialization completes, and that `/actuator/health` returns HTTP 200. The health response intentionally hides component details; confirm MongoDB connectivity from the startup logs and a database-backed application workflow as well.

## Other runtime settings

- `PORT`: supplied by Render; the application binds to it automatically.
- `GOOGLE_CLIENT_ID`: required for Google sign-in. The browser API configuration endpoint returns 503 when it is missing.
- `ADMIN_EMAILS`: comma-separated administrator email addresses.
- `CORS_ALLOWED_ORIGINS`: comma-separated trusted browser origins; set this to the production web origin(s).
- `SESSION_COOKIE_SECURE`: leave `true` for HTTPS production.
- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`: optional SMTP configuration. Email is best-effort and is disabled when the configured SMTP server cannot be reached. SMTP availability is independent of database health and Google sign-in.

## Log interpretation

- Repeated connection attempts to `localhost:27017` indicate the service is not receiving the managed MongoDB URI.
- SMTP connection timeouts mean notification email delivery is unavailable; they should not be mistaken for MongoDB or web-server startup failures.
- Google token validation timeouts mean the server could not reach Google's token validation endpoint for that request. Retry after checking outbound HTTPS connectivity; do not weaken token signature/audience/issuer validation to work around a network timeout.
- A missing `favicon.ico` is a static asset warning and does not explain database or authentication failures.
