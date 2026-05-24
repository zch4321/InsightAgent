package internal

import (
	"context"
	"errors"
	"sync"
	"testing"
	"time"
)

type fakeProducer struct {
	mu      sync.Mutex
	batches [][]*Message
	calls   chan int
	err     error
}

func newFakeProducer() *fakeProducer {
	return &fakeProducer{
		calls: make(chan int, 10),
	}
}

func (p *fakeProducer) SendBatch(_ context.Context, messages []*Message) error {
	batch := append([]*Message(nil), messages...)

	p.mu.Lock()
	p.batches = append(p.batches, batch)
	p.mu.Unlock()

	p.calls <- len(batch)
	return p.err
}

func (p *fakeProducer) Close() error {
	return nil
}

func TestBatchProcessorFlushesWhenBatchSizeReached(t *testing.T) {
	queue := make(chan *Message, 3)
	producer := newFakeProducer()
	stats := NewStats()
	processor := NewBatchProcessor(queue, producer, stats, 3, time.Hour, time.Second)

	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	go func() {
		defer close(done)
		processor.Run(ctx)
	}()

	queue <- &Message{UserId: "u1", Event: "click", Timestamp: 1}
	queue <- &Message{UserId: "u2", Event: "click", Timestamp: 2}
	queue <- &Message{UserId: "u3", Event: "click", Timestamp: 3}

	select {
	case count := <-producer.calls:
		if count != 3 {
			t.Fatalf("expected batch size 3, got %d", count)
		}
	case <-time.After(time.Second):
		t.Fatal("timed out waiting for batch flush")
	}

	snapshot := stats.Snapshot(len(queue), cap(queue))
	if snapshot.KafkaBatchSuccesses != 1 || snapshot.KafkaMessagesSucceeded != 3 {
		t.Fatalf("unexpected stats after successful flush: %+v", snapshot)
	}

	cancel()
	<-done
}

func TestBatchProcessorFlushesWhenTimeoutReached(t *testing.T) {
	queue := make(chan *Message, 2)
	producer := newFakeProducer()
	processor := NewBatchProcessor(queue, producer, nil, 100, 20*time.Millisecond, time.Second)

	done := make(chan struct{})
	go func() {
		defer close(done)
		processor.Run(context.Background())
	}()

	queue <- &Message{UserId: "u1", Event: "click", Timestamp: 1}
	queue <- &Message{UserId: "u2", Event: "click", Timestamp: 2}

	select {
	case count := <-producer.calls:
		if count != 2 {
			t.Fatalf("expected batch size 2, got %d", count)
		}
	case <-time.After(time.Second):
		t.Fatal("timed out waiting for batch flush")
	}

	close(queue)
	<-done
}

func TestBatchProcessorRecordsKafkaFailureStats(t *testing.T) {
	queue := make(chan *Message, 1)
	producer := newFakeProducer()
	producer.err = errors.New("send failed")
	stats := NewStats()
	processor := NewBatchProcessor(queue, producer, stats, 1, time.Hour, time.Second)

	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	go func() {
		defer close(done)
		processor.Run(ctx)
	}()

	queue <- &Message{UserId: "u1", Event: "click", Timestamp: 1}

	select {
	case <-producer.calls:
	case <-time.After(time.Second):
		t.Fatal("timed out waiting for failed batch flush")
	}

	snapshot := stats.Snapshot(len(queue), cap(queue))
	if snapshot.KafkaBatchAttempts != 1 || snapshot.KafkaBatchFailures != 1 || snapshot.KafkaMessagesFailed != 1 {
		t.Fatalf("unexpected stats after failed flush: %+v", snapshot)
	}

	cancel()
	<-done
}
