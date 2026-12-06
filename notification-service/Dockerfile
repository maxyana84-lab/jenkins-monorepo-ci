# syntax=docker/dockerfile:1.7
# ---- build stage: compile a static binary ----
FROM golang:1.24-alpine AS build
WORKDIR /src
COPY go.mod ./
COPY *.go ./
RUN CGO_ENABLED=0 GOOS=linux go build -trimpath -ldflags="-s -w" -o /out/notification-service .

# ---- runtime stage: distroless, non-root, no shell ----
FROM gcr.io/distroless/static-debian12:nonroot
COPY --from=build /out/notification-service /notification-service
EXPOSE 8080
USER nonroot:nonroot
ENTRYPOINT ["/notification-service"]
