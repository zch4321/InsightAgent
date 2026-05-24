FROM golang:1.25-alpine AS builder

WORKDIR /src

COPY go.mod go.sum ./
RUN go mod download

COPY . .

RUN CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -ldflags="-s -w" -o /out/data-collect-gateway ./cmd

FROM alpine:3.20

RUN addgroup -S app && adduser -S -G app app \
	&& apk add --no-cache ca-certificates tzdata

WORKDIR /app

COPY --from=builder /out/data-collect-gateway /app/data-collect-gateway

USER app

EXPOSE 8080

ENTRYPOINT ["/app/data-collect-gateway"]
