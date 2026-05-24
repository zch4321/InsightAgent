package internal

import (
	"fmt"
	"os"
	"strconv"
	"strings"
	"time"
)

type Config struct {
	GinMode         string
	EnableAccessLog bool
	HTTPAddr        string
	KafkaBrokers    []string
	KafkaTopic      string
	BatchSize       int
	BatchTimeout    time.Duration
	QueueSize       int
	SendTimeout     time.Duration
	ShutdownTimeout time.Duration
}

func LoadConfig() (Config, error) {
	cfg := Config{
		GinMode:         getEnv("GIN_MODE", "release"),
		EnableAccessLog: getEnvBool("ENABLE_ACCESS_LOG", false),
		HTTPAddr:        getEnv("HTTP_ADDR", ":8080"),
		KafkaBrokers:    splitAndTrim(getEnv("KAFKA_BROKERS", "localhost:9092")),
		KafkaTopic:      getEnv("KAFKA_TOPIC", "data-collect-events"),
		BatchSize:       getEnvInt("BATCH_SIZE", 1000),
		BatchTimeout:    getEnvDuration("BATCH_TIMEOUT", 200*time.Millisecond),
		QueueSize:       getEnvInt("QUEUE_SIZE", 100000),
		SendTimeout:     getEnvDuration("KAFKA_SEND_TIMEOUT", 10*time.Second),
		ShutdownTimeout: getEnvDuration("SHUTDOWN_TIMEOUT", 10*time.Second),
	}

	if len(cfg.KafkaBrokers) == 0 {
		return Config{}, fmt.Errorf("KAFKA_BROKERS is required")
	}
	if cfg.GinMode != "debug" && cfg.GinMode != "release" && cfg.GinMode != "test" {
		return Config{}, fmt.Errorf("GIN_MODE must be one of debug, release, test")
	}
	if cfg.KafkaTopic == "" {
		return Config{}, fmt.Errorf("KAFKA_TOPIC is required")
	}
	if cfg.BatchSize <= 0 {
		return Config{}, fmt.Errorf("BATCH_SIZE must be greater than 0")
	}
	if cfg.BatchTimeout <= 0 {
		return Config{}, fmt.Errorf("BATCH_TIMEOUT must be greater than 0")
	}
	if cfg.QueueSize <= 0 {
		return Config{}, fmt.Errorf("QUEUE_SIZE must be greater than 0")
	}
	if cfg.SendTimeout <= 0 {
		return Config{}, fmt.Errorf("KAFKA_SEND_TIMEOUT must be greater than 0")
	}
	if cfg.ShutdownTimeout <= 0 {
		return Config{}, fmt.Errorf("SHUTDOWN_TIMEOUT must be greater than 0")
	}

	return cfg, nil
}

func getEnv(key, fallback string) string {
	if value := strings.TrimSpace(os.Getenv(key)); value != "" {
		return value
	}
	return fallback
}

func getEnvInt(key string, fallback int) int {
	value := strings.TrimSpace(os.Getenv(key))
	if value == "" {
		return fallback
	}
	parsed, err := strconv.Atoi(value)
	if err != nil {
		return fallback
	}
	return parsed
}

func getEnvDuration(key string, fallback time.Duration) time.Duration {
	value := strings.TrimSpace(os.Getenv(key))
	if value == "" {
		return fallback
	}
	parsed, err := time.ParseDuration(value)
	if err != nil {
		return fallback
	}
	return parsed
}

func getEnvBool(key string, fallback bool) bool {
	value := strings.TrimSpace(os.Getenv(key))
	if value == "" {
		return fallback
	}
	parsed, err := strconv.ParseBool(value)
	if err != nil {
		return fallback
	}
	return parsed
}

func splitAndTrim(value string) []string {
	parts := strings.Split(value, ",")
	items := make([]string, 0, len(parts))
	for _, part := range parts {
		item := strings.TrimSpace(part)
		if item != "" {
			items = append(items, item)
		}
	}
	return items
}
