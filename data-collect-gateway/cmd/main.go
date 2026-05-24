package main

import (
	"context"
	"errors"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"

	"DataCollectGatewayGo/internal"

	"github.com/gin-gonic/gin"
)

func main() {
	internal.InitLogger()

	cfg, err := internal.LoadConfig()
	if err != nil {
		slog.Error("Failed to load config", "error", err)
		os.Exit(1)
	}

	gin.SetMode(cfg.GinMode)

	queue := make(chan *internal.Message, cfg.QueueSize)
	stats := internal.NewStats()
	producer := internal.NewKafkaProducer(cfg.KafkaBrokers, cfg.KafkaTopic)
	defer func() {
		if err := producer.Close(); err != nil {
			slog.Error("Failed to close Kafka producer", "error", err)
		}
	}()

	processor := internal.NewBatchProcessor(queue, producer, stats, cfg.BatchSize, cfg.BatchTimeout, cfg.SendTimeout)
	processorDone := make(chan struct{})
	go func() {
		defer close(processorDone)
		processor.Run(context.Background())
	}()

	router := gin.New()
	router.Use(gin.Recovery())
	if cfg.EnableAccessLog {
		router.Use(gin.Logger())
	}

	gateway := internal.NewDataCollectGateway(queue, stats)
	router.GET("/health", gateway.Health)
	router.GET("/stats", gateway.StatsHandler)
	router.POST("/collect", gateway.Collect)
	router.POST("/report", gateway.Collect)

	server := &http.Server{
		Addr:    cfg.HTTPAddr,
		Handler: router,
	}

	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()

	serverErr := make(chan error, 1)
	go func() {
		slog.Info("Data collect gateway started", "addr", cfg.HTTPAddr, "brokers", cfg.KafkaBrokers, "topic", cfg.KafkaTopic, "ginMode", cfg.GinMode, "accessLog", cfg.EnableAccessLog)
		if err := server.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			serverErr <- err
			return
		}
		serverErr <- nil
	}()

	select {
	case <-ctx.Done():
		slog.Info("Shutdown signal received")
	case err := <-serverErr:
		if err != nil {
			slog.Error("HTTP server failed", "error", err)
			stop()
		}
	}

	shutdownCtx, cancel := context.WithTimeout(context.Background(), cfg.ShutdownTimeout)
	defer cancel()
	if err := server.Shutdown(shutdownCtx); err != nil {
		slog.Error("HTTP server shutdown failed", "error", err)
	}

	close(queue)
	select {
	case <-processorDone:
	case <-time.After(cfg.ShutdownTimeout):
		slog.Error("Batch processor shutdown timed out")
	}

}
