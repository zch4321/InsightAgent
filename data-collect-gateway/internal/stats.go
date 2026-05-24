package internal

import (
	"sync/atomic"
	"time"
)

type Stats struct {
	startedAt              time.Time
	received               atomic.Int64
	accepted               atomic.Int64
	bindErrors             atomic.Int64
	validationErrors       atomic.Int64
	queueFull              atomic.Int64
	kafkaBatchAttempts     atomic.Int64
	kafkaBatchSuccesses    atomic.Int64
	kafkaBatchFailures     atomic.Int64
	kafkaMessagesAttempted atomic.Int64
	kafkaMessagesSucceeded atomic.Int64
	kafkaMessagesFailed    atomic.Int64
}

type StatsSnapshot struct {
	UptimeSeconds          int64   `json:"uptimeSeconds"`
	QueueLength            int     `json:"queueLength"`
	QueueCapacity          int     `json:"queueCapacity"`
	QueueUsageRatio        float64 `json:"queueUsageRatio"`
	Received               int64   `json:"received"`
	Accepted               int64   `json:"accepted"`
	BindErrors             int64   `json:"bindErrors"`
	ValidationErrors       int64   `json:"validationErrors"`
	QueueFull              int64   `json:"queueFull"`
	KafkaBatchAttempts     int64   `json:"kafkaBatchAttempts"`
	KafkaBatchSuccesses    int64   `json:"kafkaBatchSuccesses"`
	KafkaBatchFailures     int64   `json:"kafkaBatchFailures"`
	KafkaMessagesAttempted int64   `json:"kafkaMessagesAttempted"`
	KafkaMessagesSucceeded int64   `json:"kafkaMessagesSucceeded"`
	KafkaMessagesFailed    int64   `json:"kafkaMessagesFailed"`
	InFlight               int64   `json:"inFlight"`
}

func NewStats() *Stats {
	return &Stats{startedAt: time.Now()}
}

func (s *Stats) RecordReceived() {
	s.received.Add(1)
}

func (s *Stats) RecordAccepted() {
	s.accepted.Add(1)
}

func (s *Stats) RecordBindError() {
	s.bindErrors.Add(1)
}

func (s *Stats) RecordValidationError() {
	s.validationErrors.Add(1)
}

func (s *Stats) RecordQueueFull() {
	s.queueFull.Add(1)
}

func (s *Stats) RecordKafkaBatchAttempt(batchSize int) {
	s.kafkaBatchAttempts.Add(1)
	s.kafkaMessagesAttempted.Add(int64(batchSize))
}

func (s *Stats) RecordKafkaBatchSuccess(batchSize int) {
	s.kafkaBatchSuccesses.Add(1)
	s.kafkaMessagesSucceeded.Add(int64(batchSize))
}

func (s *Stats) RecordKafkaBatchFailure(batchSize int) {
	s.kafkaBatchFailures.Add(1)
	s.kafkaMessagesFailed.Add(int64(batchSize))
}

func (s *Stats) Snapshot(queueLength, queueCapacity int) StatsSnapshot {
	queueUsageRatio := 0.0
	if queueCapacity > 0 {
		queueUsageRatio = float64(queueLength) / float64(queueCapacity)
	}

	received := s.received.Load()
	accepted := s.accepted.Load()

	return StatsSnapshot{
		UptimeSeconds:          int64(time.Since(s.startedAt).Seconds()),
		QueueLength:            queueLength,
		QueueCapacity:          queueCapacity,
		QueueUsageRatio:        queueUsageRatio,
		Received:               received,
		Accepted:               accepted,
		BindErrors:             s.bindErrors.Load(),
		ValidationErrors:       s.validationErrors.Load(),
		QueueFull:              s.queueFull.Load(),
		KafkaBatchAttempts:     s.kafkaBatchAttempts.Load(),
		KafkaBatchSuccesses:    s.kafkaBatchSuccesses.Load(),
		KafkaBatchFailures:     s.kafkaBatchFailures.Load(),
		KafkaMessagesAttempted: s.kafkaMessagesAttempted.Load(),
		KafkaMessagesSucceeded: s.kafkaMessagesSucceeded.Load(),
		KafkaMessagesFailed:    s.kafkaMessagesFailed.Load(),
		InFlight:               accepted - s.kafkaMessagesSucceeded.Load() - s.kafkaMessagesFailed.Load(),
	}
}
