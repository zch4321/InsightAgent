package internal

import (
	"context"
	"log/slog"
	"time"
)

type BatchProcessor struct {
	queue        <-chan *Message
	producer     Producer
	stats        *Stats
	batchSize    int
	batchTimeout time.Duration
	sendTimeout  time.Duration
}

func NewBatchProcessor(queue <-chan *Message, producer Producer, stats *Stats, batchSize int, batchTimeout, sendTimeout time.Duration) *BatchProcessor {
	return &BatchProcessor{
		queue:        queue,
		producer:     producer,
		stats:        stats,
		batchSize:    batchSize,
		batchTimeout: batchTimeout,
		sendTimeout:  sendTimeout,
	}
}

func (p *BatchProcessor) Run(ctx context.Context) {
	ticker := time.NewTicker(p.batchTimeout)
	defer ticker.Stop()

	batch := make([]*Message, 0, p.batchSize)
	flush := func() {
		if len(batch) == 0 {
			return
		}
		if p.stats != nil {
			p.stats.RecordKafkaBatchAttempt(len(batch))
		}

		sendCtx, cancel := context.WithTimeout(context.Background(), p.sendTimeout)
		defer cancel()

		if err := p.producer.SendBatch(sendCtx, batch); err != nil {
			if p.stats != nil {
				p.stats.RecordKafkaBatchFailure(len(batch))
			}
			slog.Error("Kafka batch send failed", "error", err, "count", len(batch))
		} else if p.stats != nil {
			p.stats.RecordKafkaBatchSuccess(len(batch))
		}
		batch = batch[:0]
	}

	for {
		select {
		case <-ctx.Done():
			flush()
			return
		case message, ok := <-p.queue:
			if !ok {
				flush()
				return
			}
			batch = append(batch, message)
			if len(batch) >= p.batchSize {
				flush()
			}
		case <-ticker.C:
			flush()
		}
	}
}
